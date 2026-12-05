package com.axell.voidclient.client.autopilot;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Set;

import com.axell.voidclient.compat.McCompat;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.FluidFillable;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.fluid.FluidState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

/**
 * Building smarts, always on (no extra toggle). Everything is done with the real use key while
 * the crosshair is on a block face, exactly like a player right-clicking:
 *
 * <ul>
 *   <li><b>Bridging</b>: sneaks to the edge and places junk blocks over gaps / lava on the route.</li>
 *   <li><b>Pillar up</b>: when cornered at low HP it jumps and places blocks under itself.</li>
 *   <li><b>Barriers</b>: seals a tunnel behind itself, or shields itself from a hissing creeper.</li>
 *   <li><b>MLG water bucket</b>: on a dangerous fall it flicks down and places water just before
 *       landing, then scoops the water back up.</li>
 * </ul>
 *
 * Only junk blocks are used (cobblestone, dirt, netherrack, deepslate...), never the cobblestone
 * that Auto Craft keeps for tools / furnaces.
 */
final class BlockSkills {
	static final int RUN = 0, DONE = 1, FAIL = -1;

	static final Set<Item> PLACEABLE = Set.of(
			Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, Items.DIRT, Items.COARSE_DIRT, Items.NETHERRACK,
			Items.STONE, Items.ANDESITE, Items.DIORITE, Items.GRANITE, Items.TUFF, Items.DEEPSLATE,
			Items.BLACKSTONE, Items.CALCITE, Items.SMOOTH_BASALT, Items.END_STONE);

	/** Blocks that open a menu / do something on right click — never place against them. */
	private static final Set<Block> INTERACTIVE = Set.of(
			Blocks.CRAFTING_TABLE, Blocks.SMITHING_TABLE, Blocks.CARTOGRAPHY_TABLE, Blocks.FLETCHING_TABLE,
			Blocks.LOOM, Blocks.NOTE_BLOCK, Blocks.TNT, Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE);

	/** Cobblestone below this count stays reserved for Auto Craft. */
	private static final int KEEP_RESERVED = 12;

	record Placement(BlockPos support, Direction face, Vec3d hit) {
	}

	private String status = "";

	// placing
	private BlockPos placeCell;
	private int placeTicks;
	private int placeWait;
	private boolean lastHadSpot;

	// barrier queue
	private final ArrayDeque<BlockPos> queue = new ArrayDeque<>();

	// pillar
	private int pillarGoal;
	private int pillarDone;
	private int pillarTicks;
	private boolean pillarCombat;
	private BlockPos pillarCell;

	// MLG
	private boolean mlgArmed;
	private BlockPos mlgWater;
	private int mlgTicks;
	private int mlgWait;

	String status() {
		return status;
	}

	void reset() {
		placeCell = null;
		placeTicks = 0;
		placeWait = 0;
		queue.clear();
		pillarGoal = 0;
		pillarCell = null;
		mlgArmed = false;
		mlgWater = null;
	}

	// =================================================================== inventory

	static boolean isPlaceable(ItemStack st) {
		return !st.isEmpty() && PLACEABLE.contains(st.getItem()) && !st.contains(DataComponentTypes.CUSTOM_NAME);
	}

	private static boolean craftOn() {
		return com.axell.voidclient.client.ClientStateSnapshot.INSTANCE.apCraft;
	}

	/** Best stack to build with (hotbar first, never eating into Auto Craft's reserve). */
	static int blockSlot(PlayerInventory inv) {
		boolean craft = craftOn();
		int best = -1, bestScore = -1;
		for (int i = 0; i < 36; i++) {
			ItemStack st = inv.getStack(i);
			if (!isPlaceable(st)) continue;
			boolean reserved = Workshop.isReserved(inv, i, craft);
			if (reserved && st.getCount() <= KEEP_RESERVED) continue;
			int score = (i < 9 ? 1000 : 0) + (reserved ? 0 : 500) + st.getCount();
			if (score > bestScore) {
				bestScore = score;
				best = i;
			}
		}
		return best;
	}

	static int countBlocks(PlayerInventory inv) {
		boolean craft = craftOn();
		int n = 0;
		for (int i = 0; i < 36; i++) {
			ItemStack st = inv.getStack(i);
			if (!isPlaceable(st)) continue;
			n += Workshop.isReserved(inv, i, craft) ? Math.max(0, st.getCount() - KEEP_RESERVED) : st.getCount();
		}
		return n;
	}

	/** The largest non-reserved building stack is never thrown away as trash. */
	static boolean isBuildReserve(PlayerInventory inv, int idx) {
		boolean craft = craftOn();
		int best = -1, bestCount = 0;
		for (int i = 0; i < 36; i++) {
			ItemStack st = inv.getStack(i);
			if (isPlaceable(st) && !Workshop.isReserved(inv, i, craft) && st.getCount() > bestCount) {
				bestCount = st.getCount();
				best = i;
			}
		}
		return idx == best;
	}

	private static int find(PlayerInventory inv, Item item) {
		int sel = McCompat.selectedSlot(inv);
		if (inv.getStack(sel).isOf(item)) return sel;
		for (int i = 0; i < 36; i++) {
			if (inv.getStack(i).isOf(item)) return i;
		}
		return -1;
	}

	// =================================================================== placement core

	static boolean isInteractive(BlockState s) {
		return s.hasBlockEntity() || INTERACTIVE.contains(s.getBlock());
	}

	/** A visible, reachable block face that a block can be placed against so it lands in {@code cell}. */
	static Placement findPlacement(ClientWorld world, ClientPlayerEntity p, BlockPos cell) {
		Vec3d eye = p.getEyePos();
		double reach = p.getBlockInteractionRange() - 0.25;
		Placement best = null;
		double bestD = Double.MAX_VALUE;
		for (Direction d : Direction.values()) {
			BlockPos sup = cell.offset(d);
			Direction face = d.getOpposite();
			BlockState s = world.getBlockState(sup);
			if (s.isAir() || s.isReplaceable() || !s.getFluidState().isEmpty()) continue;
			if (!s.isSideSolidFullSquare(world, sup, face) || isInteractive(s)) continue;
			Vec3d n = new Vec3d(face.getOffsetX(), face.getOffsetY(), face.getOffsetZ());
			Vec3d center = Vec3d.ofCenter(sup).add(n.multiply(0.5));
			for (Vec3d pt : facePoints(center, face)) {
				double dist = eye.squaredDistanceTo(pt);
				if (dist > reach * reach) continue;
				double rank = face == Direction.UP ? dist * 0.5 : dist; // top faces are the natural choice
				if (rank >= bestD) continue;
				Vec3d dir = pt.subtract(eye).normalize();
				if (dir.dotProduct(n) > -0.08) continue; // face must point at us
				BlockHitResult r = world.raycast(new RaycastContext(eye, pt.add(dir.multiply(0.06)),
						RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, p));
				if (r.getType() == HitResult.Type.BLOCK && r.getBlockPos().equals(sup) && r.getSide() == face) {
					bestD = rank;
					best = new Placement(sup, face, pt);
					break;
				}
			}
		}
		return best;
	}

	private static Vec3d[] facePoints(Vec3d c, Direction face) {
		double o = 0.3;
		return switch (face.getAxis()) {
			case X -> new Vec3d[]{c, c.add(0, o, 0), c.add(0, -o, 0), c.add(0, 0, o), c.add(0, 0, -o)};
			case Y -> new Vec3d[]{c, c.add(o, 0, 0), c.add(-o, 0, 0), c.add(0, 0, o), c.add(0, 0, -o)};
			case Z -> new Vec3d[]{c, c.add(o, 0, 0), c.add(-o, 0, 0), c.add(0, o, 0), c.add(0, -o, 0)};
		};
	}

	/** True when the last {@link #place} call found a face to click on. */
	boolean hadSpot() {
		return lastHadSpot;
	}

	/**
	 * Places one junk block into {@code cell}: hold a block, aim at a face next to the cell,
	 * right-click once the crosshair is on it. Call every tick until it returns DONE / FAIL.
	 */
	int place(MinecraftClient c, ClientPlayerEntity p, Motor m, BlockPos cell, float speed, int maxTicks) {
		lastHadSpot = false;
		BlockState at = c.world.getBlockState(cell);
		if (!at.isReplaceable()) {
			placeCell = null;
			return DONE;
		}
		if (!cell.equals(placeCell)) {
			placeCell = cell;
			placeTicks = 0;
			placeWait = 0;
		}
		if (++placeTicks > maxTicks) {
			placeCell = null;
			return FAIL;
		}
		PlayerInventory inv = p.getInventory();
		if (!isPlaceable(p.getMainHandStack())) {
			int slot = blockSlot(inv);
			if (slot < 0) {
				placeCell = null;
				return FAIL;
			}
			InventoryBrain.selectSlot(c, slot, InventoryBrain.spareHotbarSlot(inv, -1));
		}
		Placement pl = findPlacement(c.world, p, cell);
		if (pl == null) return RUN;
		lastHadSpot = true;
		m.lookAt(p, pl.hit(), speed);
		if (placeWait > 0) {
			placeWait--;
			return RUN;
		}
		if (p.getBoundingBox().intersects(new Box(cell))) return RUN; // still standing in it
		if (isPlaceable(p.getMainHandStack()) && m.aimError(p) < 5.0F && Hands.lookingAt(p, pl.support(), pl.face())) {
			Hands.tapUse(c);
			placeWait = 4; // vanilla right-click cooldown
		}
		return RUN;
	}

	// =================================================================== barriers

	boolean busyBuilding() {
		return !queue.isEmpty();
	}

	void queueBarrier(List<BlockPos> cells) {
		queue.clear();
		queue.addAll(cells);
	}

	/** Places the queued barrier blocks one by one. */
	int tickBarrier(MinecraftClient c, ClientPlayerEntity p, Motor m) {
		while (!queue.isEmpty()) {
			int r = place(c, p, m, queue.peek(), 22.0F, 28);
			if (r == RUN) {
				status = "Blocking the way";
				return RUN;
			}
			if (r == FAIL) {
				queue.clear();
				return FAIL;
			}
			queue.poll();
		}
		return DONE;
	}

	/**
	 * Cells that would wall off the side facing a threat: the block in front at feet and head
	 * height. Only returns them when it really helps (a 1-wide tunnel, or {@code anyShape}).
	 */
	static List<BlockPos> barrierToward(WorldModel w, ClientPlayerEntity p, double tx, double tz, boolean anyShape) {
		Direction dir = Direction.getFacing(tx, 0.0, tz);
		if (dir.getAxis() == Direction.Axis.Y) return List.of();
		BlockPos f = p.getBlockPos();
		BlockPos a = f.offset(dir);
		BlockPos au = a.up();
		if (!w.isPassable(a.getX(), a.getY(), a.getZ()) && !w.isPassable(au.getX(), au.getY(), au.getZ())) return List.of();
		if (!anyShape) {
			Direction side = dir.rotateYClockwise();
			BlockPos l = a.offset(side), r = a.offset(side.getOpposite());
			boolean tunnel = !w.isPassable(l.getX(), l.getY(), l.getZ()) && !w.isPassable(r.getX(), r.getY(), r.getZ())
					&& !w.isPassable(l.getX(), l.getY() + 1, l.getZ()) && !w.isPassable(r.getX(), r.getY() + 1, r.getZ());
			if (!tunnel) return List.of();
		}
		return List.of(a, au);
	}

	// =================================================================== pillar

	/** @param combat true for the "cornered" escape (combat brain), false for climbing on the route */
	void startPillar(int blocks, boolean combat) {
		pillarCombat = combat;
		pillarGoal = blocks;
		pillarDone = 0;
		pillarTicks = 0;
		pillarCell = null;
	}

	boolean pillaring() {
		return pillarGoal > 0;
	}

	boolean pillarForCombat() {
		return pillarGoal > 0 && pillarCombat;
	}

	void cancelPillar() {
		endPillar(FAIL);
	}

	/** Jump-place under its own feet ("towering up") until {@code pillarGoal} blocks are down. */
	int tickPillar(MinecraftClient c, WorldModel w, ClientPlayerEntity p, Motor m) {
		status = pillarCombat ? "Pillaring up" : "Climbing up (block)";
		if (++pillarTicks > 240) return endPillar(pillarDone > 0 ? DONE : FAIL);
		if (pillarCell != null) {
			int r = place(c, p, m, pillarCell, 26.0F, 40);
			if (r == DONE) {
				pillarDone++;
				pillarCell = null;
			} else if (r == FAIL) {
				return endPillar(pillarDone > 0 ? DONE : FAIL);
			}
		}
		if (pillarDone >= pillarGoal && pillarCell == null) return endPillar(DONE);
		if (pillarCell == null) {
			m.look(p.getYaw(), 90.0F, 26.0F);
			if (!p.isOnGround()) return RUN;
			BlockPos f = p.getBlockPos();
			if (!w.isPassable(f.getX(), f.getY() + 2, f.getZ())) return endPillar(pillarDone > 0 ? DONE : FAIL); // ceiling
			if (!isPlaceable(p.getMainHandStack())) {
				int slot = blockSlot(p.getInventory());
				if (slot < 0) return endPillar(pillarDone > 0 ? DONE : FAIL);
				InventoryBrain.selectSlot(c, slot, InventoryBrain.spareHotbarSlot(p.getInventory(), -1));
				return RUN;
			}
			if (p.getPitch() > 80.0F) {
				m.jump = true;
				pillarCell = f;
			}
		}
		return RUN;
	}

	private int endPillar(int result) {
		pillarGoal = 0;
		pillarCell = null;
		placeCell = null;
		return result;
	}

	// =================================================================== MLG water bucket

	/** @return true while the water-bucket save controls the player. */
	boolean tickMlg(MinecraftClient c, ClientPlayerEntity p, Motor m) {
		if (mlgWater != null) return tickScoop(c, p, m);
		ClientWorld world = c.world;
		if (p.getAbilities().flying || p.getAbilities().creativeMode || p.isGliding() || p.hasVehicle()
				|| p.isTouchingWater() || p.isClimbing() || p.isOnGround() || p.isInLava()
				|| p.hasStatusEffect(StatusEffects.SLOW_FALLING) || world.getRegistryKey() == World.NETHER) {
			mlgArmed = false;
			return false;
		}
		double vy = p.getVelocity().y;
		if (vy > -0.2 && !mlgArmed) return false;

		// what are we going to land on?
		int x = MathHelper.floor(p.getX()), z = MathHelper.floor(p.getZ());
		int fy = MathHelper.floor(p.getY());
		BlockPos.Mutable mp = new BlockPos.Mutable();
		BlockPos ground = null;
		for (int y = fy; y > fy - 80 && y > world.getBottomY(); y--) {
			mp.set(x, y, z);
			BlockState s = world.getBlockState(mp);
			FluidState f = s.getFluidState();
			if (f.isIn(FluidTags.WATER)) {
				mlgArmed = false;
				return false; // landing in water anyway
			}
			if (!f.isEmpty()) break; // lava: a bucket of water on top won't help
			if (!s.getCollisionShape(world, mp).isEmpty()) {
				ground = mp.toImmutable();
				break;
			}
		}
		if (ground == null) {
			if (mlgArmed) m.lookUrgent(p.getYaw(), 90.0F);
			return mlgArmed;
		}
		BlockState gs = world.getBlockState(ground);
		if (gs.isOf(Blocks.SLIME_BLOCK) || gs.isOf(Blocks.HAY_BLOCK) || gs.isOf(Blocks.COBWEB) || gs.isOf(Blocks.POWDER_SNOW)) {
			mlgArmed = false;
			return false;
		}
		double top = ground.getY() + gs.getCollisionShape(world, ground).getMax(Direction.Axis.Y);
		double h = p.getY() - top;
		double fall = p.fallDistance + h;
		double dmg = fall - 3.0;
		if (!mlgArmed && !(dmg >= 4.0 || (dmg >= 1.0 && dmg >= p.getHealth() - 2.0))) return false;

		PlayerInventory inv = p.getInventory();
		int bucket = find(inv, Items.WATER_BUCKET);
		if (bucket < 0) {
			mlgArmed = false;
			return false;
		}
		mlgArmed = true;
		status = "MLG water bucket!";
		if (!p.getMainHandStack().isOf(Items.WATER_BUCKET)) {
			InventoryBrain.selectSlot(c, bucket, InventoryBrain.spareHotbarSlot(inv, -1));
		}
		m.lookUrgent(p.getYaw(), 90.0F);
		double feetReach = p.getBlockInteractionRange() - 0.3 - p.getStandingEyeHeight();
		if (h <= feetReach && p.getPitch() > 78.0F && Hands.lookingAt(p, ground, Direction.UP)) {
			Hands.tapUse(c);
			mlgWater = gs.getBlock() instanceof FluidFillable ? ground : ground.up();
			mlgTicks = 0;
			mlgWait = 0;
			mlgArmed = false;
		}
		return true;
	}

	/** After landing in our water: scoop it back up with the now empty bucket. */
	private boolean tickScoop(MinecraftClient c, ClientPlayerEntity p, Motor m) {
		mlgTicks++;
		FluidState f = c.world.getFluidState(mlgWater);
		boolean source = f.isIn(FluidTags.WATER) && f.isStill();
		if (mlgTicks > 80 || (mlgTicks > 6 && !source)
				|| p.getEyePos().squaredDistanceTo(Vec3d.ofCenter(mlgWater)) > 16.0) {
			mlgWater = null;
			return false;
		}
		status = "MLG water bucket ✓";
		Vec3d aim = new Vec3d(mlgWater.getX() + 0.5, mlgWater.getY() + 0.2, mlgWater.getZ() + 0.5);
		if (!source || !(p.isOnGround() || p.isTouchingWater()) || mlgTicks < 6) {
			m.lookAt(p, aim, 20.0F);
			return true;
		}
		PlayerInventory inv = p.getInventory();
		int bucket = find(inv, Items.BUCKET);
		if (bucket < 0) {
			mlgWater = null;
			return false;
		}
		if (!p.getMainHandStack().isOf(Items.BUCKET)) {
			InventoryBrain.selectSlot(c, bucket, InventoryBrain.spareHotbarSlot(inv, -1));
		}
		m.lookAt(p, aim, 20.0F);
		status = "Picking the water back up";
		if (mlgWait > 0) {
			mlgWait--;
		} else if (p.getMainHandStack().isOf(Items.BUCKET) && m.aimError(p) < 6.0F) {
			Hands.tapUse(c);
			mlgWait = 6;
		}
		return true;
	}
}
