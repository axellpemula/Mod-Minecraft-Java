package com.axell.voidclient.client.autopilot;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/**
 * Read-only view of the world used by the Auto Pilot planner and executor. Answers the
 * questions "can I walk here", "can I stand on this", "is it safe to dig this" and
 * "how long does it take to break this with my best tool".
 */
final class WorldModel {
	static final double INF = Double.POSITIVE_INFINITY;
	/** Blocks that would take longer than this (in ticks) are treated as walls. */
	static final int MAX_BREAK_TICKS = 220;

	final ClientLevel world;
	final LocalPlayer player;
	private final BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
	private final Map<BlockState, Integer> breakCache = new HashMap<>();

	WorldModel(ClientLevel world, LocalPlayer player) {
		this.world = world;
		this.player = player;
	}

	BlockState state(int x, int y, int z) {
		return world.getBlockState(m.set(x, y, z));
	}

	BlockState state(BlockPos p) {
		return world.getBlockState(p);
	}

	boolean inWorld(int y) {
		return y > world.getMinY() && y < world.getMaxY();
	}

	// ---------------------------------------------------------------- hazards

	static boolean isLavaLike(BlockState s) {
		if (s.is(Blocks.LAVA) || s.is(Blocks.FIRE) || s.is(Blocks.SOUL_FIRE)
				|| s.is(Blocks.MAGMA_BLOCK) || s.is(Blocks.CAMPFIRE) || s.is(Blocks.SOUL_CAMPFIRE)) {
			return true;
		}
		return s.getFluidState().is(FluidTags.LAVA);
	}

	static boolean isHurtful(BlockState s) {
		return isLavaLike(s) || s.is(Blocks.CACTUS) || s.is(Blocks.SWEET_BERRY_BUSH)
				|| s.is(Blocks.POWDER_SNOW) || s.is(Blocks.WITHER_ROSE) || s.is(Blocks.POINTED_DRIPSTONE);
	}

	boolean isLava(int x, int y, int z) {
		return isLavaLike(state(x, y, z));
	}

	boolean isWater(int x, int y, int z) {
		return state(x, y, z).getFluidState().is(FluidTags.WATER);
	}

	boolean isFluid(BlockState s) {
		return !s.getFluidState().isEmpty();
	}

	// ---------------------------------------------------------------- movement

	/** Air-like: the player's body can occupy this cell without digging. */
	boolean isPassable(int x, int y, int z) {
		BlockState s = state(x, y, z);
		if (s.isAir()) return true;
		if (isHurtful(s) || s.is(Blocks.COBWEB)) return false;
		FluidState f = s.getFluidState();
		if (!f.isEmpty()) {
			return f.is(FluidTags.WATER); // swimmable, but costed by the planner
		}
		return s.getCollisionShape(world, m.set(x, y, z)).isEmpty();
	}

	/** A floor the player can safely stand on. */
	boolean isStandable(int x, int y, int z) {
		BlockState s = state(x, y, z);
		if (s.isAir() || isHurtful(s)) return false;
		if (!s.getFluidState().isEmpty()) return false;
		m.set(x, y, z);
		if (s.isFaceSturdy(world, m, Direction.UP)) return true;
		// slabs, stairs, paths, farmland, chests... anything with a decent collision top
		return !s.getCollisionShape(world, m).isEmpty() && s.getCollisionShape(world, m).max(Direction.Axis.Y) >= 0.5;
	}

	/** Air / plants / lava where a placed block would become a new floor (water is swum instead). */
	boolean isBridgeable(int x, int y, int z) {
		BlockState s = state(x, y, z);
		if (s.isAir()) return true;
		FluidState f = s.getFluidState();
		if (f.is(FluidTags.WATER)) return false;
		return s.canBeReplaced() && (f.isEmpty() || f.is(FluidTags.LAVA));
	}

	boolean isFallingBlock(int x, int y, int z) {
		return state(x, y, z).getBlock() instanceof FallingBlock;
	}

	// ---------------------------------------------------------------- digging

	/** Whether the AI is allowed to break this block at all (ignoring neighbour danger). */
	boolean isBreakable(int x, int y, int z) {
		BlockState s = state(x, y, z);
		if (s.isAir() || isFluid(s)) return false;
		m.set(x, y, z);
		float hardness = s.getDestroySpeed(world, m);
		if (hardness < 0.0F) return false;            // bedrock, barriers, portals...
		if (s.hasBlockEntity()) return false;          // never grief chests, spawners, furnaces
		if (isLavaLike(s)) return false;
		return breakTicks(x, y, z) <= MAX_BREAK_TICKS;
	}

	/**
	 * Digging this cell would expose lava or let a liquid flood the tunnel.
	 * Checks all six neighbours (the block above matters most, e.g. a lava lake ceiling).
	 */
	boolean isDangerousToBreak(int x, int y, int z) {
		for (Direction d : Direction.values()) {
			BlockState n = state(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ());
			if (isLavaLike(n)) return true;
			FluidState f = n.getFluidState();
			if (!f.isEmpty() && d != Direction.DOWN) {
				return true; // water would flow in and wash the bot around
			}
		}
		return false;
	}

	/**
	 * Planner cost (ticks) to make the cell walkable. 0 if already clear, INF if impossible / unsafe.
	 */
	double clearCost(int x, int y, int z) {
		if (isPassable(x, y, z)) {
			return isWater(x, y, z) ? 12.0 : 0.0;
		}
		if (!isBreakable(x, y, z) || isDangerousToBreak(x, y, z)) {
			return INF;
		}
		double c = breakTicks(x, y, z) + 6.0; // + aim / tool swap / break cooldown
		if (isFallingBlock(x, y + 1, z)) {
			c += 40.0; // gravel / sand column will keep falling in
		}
		return c;
	}

	/** Estimated ticks to break with the best tool currently in the inventory. */
	int breakTicks(int x, int y, int z) {
		BlockState s = state(x, y, z);
		Integer cached = breakCache.get(s);
		if (cached != null) return cached;
		m.set(x, y, z);
		float hardness = s.getDestroySpeed(world, m);
		int ticks;
		if (hardness < 0) {
			ticks = Integer.MAX_VALUE / 4;
		} else if (hardness == 0) {
			ticks = 1;
		} else {
			float best = 1.0F;
			boolean harvest = !s.requiresCorrectToolForDrops();
			for (int i = 0; i < 36; i++) {
				ItemStack st = player.getInventory().getItem(i);
				if (st.isEmpty() || InventoryBrain.isNearlyBroken(st)) continue;
				float speed = st.getDestroySpeed(s);
				boolean suitable = st.isCorrectToolForDrops(s);
				if (s.requiresCorrectToolForDrops() && !suitable) continue;
				if (speed > best || (suitable && !harvest)) {
					best = Math.max(best, speed);
					harvest = harvest || suitable;
				}
			}
			float delta = best / hardness / (harvest ? 30.0F : 100.0F);
			ticks = (int) Math.ceil(1.0F / Math.max(delta, 1.0E-4F));
		}
		breakCache.put(s, ticks);
		return ticks;
	}

	void invalidateToolCache() {
		breakCache.clear();
	}

	/** Lava (or a drop into the void) within one block of a cell the bot will stand in. */
	boolean nearLava(int x, int y, int z) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				for (int dy = -1; dy <= 1; dy++) {
					if (isLava(x + dx, y + dy, z + dz)) return true;
				}
			}
		}
		return false;
	}
}
