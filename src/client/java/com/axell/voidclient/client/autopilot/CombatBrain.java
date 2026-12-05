package com.axell.voidclient.client.autopilot;

import java.util.ArrayList;
import java.util.List;

import com.axell.voidclient.client.render.ShadowSoldierVisuals;
import com.axell.voidclient.compat.McCompat;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.AbstractPiglinEntity;
import net.minecraft.entity.mob.AbstractSkeletonEntity;
import net.minecraft.entity.mob.BlazeEntity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.mob.WitchEntity;
import net.minecraft.entity.mob.WitherSkeletonEntity;
import net.minecraft.entity.mob.ZombifiedPiglinEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/**
 * Melee combat &amp; survival brain.
 *
 * <ul>
 *   <li><b>Hit &amp; run (tarik ulur)</b>: approach, strike only at full attack cooldown,
 *       then back off while the cooldown recharges so mobs rarely land a hit.</li>
 *   <li><b>Shield</b> (off hand): raised in front of a hissing creeper (blocks the whole blast),
 *       while a skeleton draws its bow, and between swings against melee mobs. It is lowered one
 *       tick before every swing, exactly like a player has to.</li>
 *   <li><b>Creepers</b>: sprint-hit for knockback, then back off to a safe distance. A hissing
 *       creeper is answered with the shield, or by running — preferably around a corner, which
 *       breaks its line of sight and defuses it. Without a shield at low HP creepers are kept
 *       at arm's length instead of fought.</li>
 *   <li><b>Archers</b>: strafe sideways while they aim (skeletons don't lead their shots), sprint
 *       in while they reload, side-step arrows that are already flying at us, and take cover when
 *       the archer can't be reached.</li>
 *   <li><b>Crowds</b>: with 2+ mobs close by the bot keeps retreating away from the weighted
 *       centre of the group and only strikes whoever steps into reach.</li>
 *   <li><b>Flee</b>: below the HP threshold (or when fighting is disabled) it runs along the
 *       safest open direction away from danger, preferring spots out of sight of archers and
 *       creepers, never into lava or off cliffs.</li>
 *   <li><b>Build to survive</b>: seals a tunnel behind itself, shields itself from a hissing
 *       creeper it can't outrun, or pillars up and waits to heal when cornered by melee mobs.</li>
 * </ul>
 * Every hit is a real left click and the shield is the real right click.
 */
final class CombatBrain {
	enum Mode { NONE, FIGHT, FLEE }

	private static final double SCAN_RADIUS = 18.0;

	private Mode mode = Mode.NONE;
	private LivingEntity target;
	private int retreatTicks;
	private int alertTicks;
	private int calmTicks;
	private int fleeTicks;
	private int strafeTimer;
	private int strafeDir = 1;
	private boolean critJump;
	private double nearestDist = Double.MAX_VALUE;
	private String status = "";
	private int targetLock;
	private double fleeDirX, fleeDirZ;
	private int fleeDirAge;
	private int fleeRun;
	private int rethink;
	private int stuckTicks;
	private boolean perched;
	private int perchTicks;
	private int buildCooldown;

	// shield / archers / arrows
	private boolean shieldWanted;
	private boolean lastDrawing;
	private int dodgeTicks;
	private double dodgeX, dodgeZ;
	private LivingEntity trackTarget;
	private double approachBest;
	private int approachTicks;
	private int coverTicks;
	private LivingEntity coverFrom;
	private MinecraftClient mc;
	/** Auto Critical is on: every hit crits anyway, no need to jump for it. */
	boolean autoCrit;

	Mode mode() {
		return mode;
	}

	String status() {
		return status;
	}

	/** True when the bot wants the real right-click held this tick (shield raised). */
	boolean wantsShield() {
		return shieldWanted;
	}

	void reset() {
		mode = Mode.NONE;
		target = null;
		retreatTicks = 0;
		alertTicks = 0;
		calmTicks = 0;
		fleeTicks = 0;
		critJump = false;
		nearestDist = Double.MAX_VALUE;
		targetLock = 0;
		fleeDirAge = 0;
		rethink = 0;
		stuckTicks = 0;
		perched = false;
		perchTicks = 0;
		buildCooldown = 0;
		shieldWanted = false;
		lastDrawing = false;
		dodgeTicks = 0;
		trackTarget = null;
		approachTicks = 0;
		coverTicks = 0;
		coverFrom = null;
	}

	/** No hostile mob close enough to interrupt eating / inventory work. */
	boolean isSafe(double radius) {
		return nearestDist > radius;
	}

	// ------------------------------------------------------------------ threat detection

	static boolean isThreat(LivingEntity e, ClientPlayerEntity p) {
		if (e == null || e == p || !e.isAlive() || !(e instanceof Monster)) return false;
		if (ShadowSoldierVisuals.resolveShadowGrade(e) > 0) return false; // our own Shadow Army
		if (e instanceof EndermanEntity ender && !ender.isAngry()) return false;
		if ((e instanceof ZombifiedPiglinEntity || e instanceof AbstractPiglinEntity)
				&& !(e instanceof MobEntity mob && mob.isAttacking())) return false;
		return true;
	}

	static boolean isRanged(LivingEntity e) {
		if (e instanceof WitherSkeletonEntity) return false; // sword, not bow
		return e instanceof AbstractSkeletonEntity || e instanceof PillagerEntity
				|| e instanceof BlazeEntity || e instanceof WitchEntity;
	}

	/** A creeper whose fuse is burning. */
	static boolean isHissing(LivingEntity e) {
		return e instanceof CreeperEntity c && (c.getFuseSpeed() > 0 || c.getLerpedFuseTime(0.0F) > 0.15F);
	}

	private List<LivingEntity> scan(MinecraftClient client, ClientPlayerEntity p) {
		Box box = p.getBoundingBox().expand(SCAN_RADIUS, 8.0, SCAN_RADIUS);
		List<LivingEntity> out = new ArrayList<>();
		for (LivingEntity e : client.world.getEntitiesByClass(LivingEntity.class, box, e -> isThreat(e, p))) {
			double d = p.distanceTo(e);
			if (d < 2.5 || p.canSee(e)) { // walled-off mobs stop counting
				out.add(e);
			}
		}
		return out;
	}

	/** Nearest archer that has its bow drawn and sees us. */
	private static LivingEntity drawingArcher(List<LivingEntity> list, ClientPlayerEntity p) {
		LivingEntity best = null;
		double bd = Double.MAX_VALUE;
		for (LivingEntity e : list) {
			if (!isRanged(e) || !e.isUsingItem() || !p.canSee(e)) continue;
			double d = p.distanceTo(e);
			if (d < bd) {
				bd = d;
				best = e;
			}
		}
		return best;
	}

	private static LivingEntity nearestHissing(List<LivingEntity> list, ClientPlayerEntity p) {
		LivingEntity best = null;
		double bd = Double.MAX_VALUE;
		for (LivingEntity e : list) {
			if (!isHissing(e)) continue;
			double d = p.distanceTo(e);
			if (d < bd) {
				bd = d;
				best = e;
			}
		}
		return best;
	}

	private static boolean creeperWithin(List<LivingEntity> list, ClientPlayerEntity p, double r) {
		for (LivingEntity e : list) if (e instanceof CreeperEntity && p.distanceTo(e) < r) return true;
		return false;
	}

	private static boolean meleeWithin(List<LivingEntity> list, ClientPlayerEntity p, double r) {
		for (LivingEntity e : list) if (!isRanged(e) && !(e instanceof CreeperEntity) && p.distanceTo(e) < r) return true;
		return false;
	}

	/** Archers (that see us) and creepers: the mobs worth hiding from. */
	private static List<LivingEntity> hideTargets(List<LivingEntity> list, ClientPlayerEntity p) {
		List<LivingEntity> out = new ArrayList<>();
		for (LivingEntity e : list) {
			if (out.size() >= 3) break;
			if (e instanceof CreeperEntity && p.distanceTo(e) < 9.0) out.add(e);
			else if (isRanged(e) && p.canSee(e)) out.add(e);
		}
		return out;
	}

	private static Vec3d chest(LivingEntity e) {
		return new Vec3d(e.getX(), e.getY() + e.getHeight() * 0.6, e.getZ());
	}

	// ------------------------------------------------------------------ shield

	/** Shield in the off hand and not disabled by an axe hit. */
	static boolean shieldReady(ClientPlayerEntity p) {
		ItemStack off = p.getOffHandStack();
		return off.isOf(Items.SHIELD) && !p.getItemCooldownManager().isCoolingDown(off);
	}

	/**
	 * Holding right click really raises the shield: the main hand has nothing of its own to do
	 * (no block to place, food to eat, bow to draw) and the crosshair isn't on a door / chest /
	 * log that the click would open or strip.
	 */
	private static boolean shieldUsable(MinecraftClient client, ClientPlayerEntity p) {
		if (!shieldReady(p)) return false;
		if (p.isUsingItem() && !p.getActiveItem().isOf(Items.SHIELD)) return false;
		ItemStack main = p.getMainHandStack();
		boolean tool = main.isIn(ItemTags.AXES) || main.isIn(ItemTags.SHOVELS) || main.isIn(ItemTags.HOES);
		if (!main.isEmpty() && !main.isIn(ItemTags.SWORDS) && !main.isIn(ItemTags.PICKAXES) && !tool) return false;
		BlockHitResult b = Hands.blockUnderCrosshair(p);
		if (b != null) {
			BlockState st = client.world.getBlockState(b.getBlockPos());
			if (BlockSkills.isInteractive(st)) return false;
			if (tool && (st.isIn(BlockTags.LOGS) || st.isIn(BlockTags.DIRT) || st.isIn(BlockTags.CAMPFIRES)
					|| Registries.BLOCK.getId(st.getBlock()).getPath().contains("copper"))) return false;
		}
		return true;
	}

	/** Puts a weapon / pickaxe in the main hand so a right click goes to the shield. */
	private static void prepShieldHand(MinecraftClient client, ClientPlayerEntity p) {
		if (!shieldReady(p)) return;
		ItemStack main = p.getMainHandStack();
		if (main.isEmpty() || main.isIn(ItemTags.SWORDS) || main.isIn(ItemTags.PICKAXES)) return;
		PlayerInventory inv = p.getInventory();
		int idx = InventoryBrain.bestWeapon(inv);
		if (idx < 0) {
			for (int i = 0; i < 9 && idx < 0; i++) {
				if (inv.getStack(i).isIn(ItemTags.PICKAXES)) idx = i;
			}
		}
		if (idx >= 0 && idx != McCompat.selectedSlot(inv)) {
			InventoryBrain.selectSlot(client, idx, InventoryBrain.spareHotbarSlot(inv, -1));
		}
	}

	/** Shield up toward {@code from}. */
	private void block(Motor motor, ClientPlayerEntity p, LivingEntity from) {
		shieldWanted = true;
		motor.lookAt(p, chest(from), 26.0F);
	}

	// ------------------------------------------------------------------ arrows

	/** Looks for an arrow that will pass through us within ~0.7 s and plans a side-step. */
	private void detectArrow(MinecraftClient client, ClientPlayerEntity p, WorldModel w) {
		if (dodgeTicks > 0) {
			dodgeTicks--;
			return;
		}
		Box area = p.getBoundingBox().expand(24.0, 10.0, 24.0);
		double px = p.getX(), py = p.getY(), pz = p.getZ();
		double bestT = Double.MAX_VALUE;
		Vec3d bestV = null;
		double offX = 0, offZ = 0;
		for (PersistentProjectileEntity a : client.world.getEntitiesByClass(PersistentProjectileEntity.class, area,
				a -> a.getOwner() != p)) {
			Vec3d v = a.getVelocity();
			double vh2 = v.x * v.x + v.z * v.z;
			if (vh2 < 0.04) continue; // stuck in a wall / lying around
			double rx = px - a.getX(), rz = pz - a.getZ();
			double t = (rx * v.x + rz * v.z) / vh2;
			if (t < 0.0 || t > 14.0) continue;
			double cx = rx - v.x * t, cz = rz - v.z * t;
			if (cx * cx + cz * cz > 0.85 * 0.85) continue;
			double ay = a.getY() + v.y * t - 0.025 * t * t;
			if (ay < py - 0.4 || ay > py + 2.3) continue;
			if (t < bestT) {
				bestT = t;
				bestV = v;
				offX = cx;
				offZ = cz;
			}
		}
		if (bestV == null) return;
		if (p.isBlocking() && facing(p, -bestV.x, -bestV.z, 75.0)) return; // the shield takes it
		double l = Math.sqrt(bestV.x * bestV.x + bestV.z * bestV.z);
		double sx = -bestV.z / l, sz = bestV.x / l;
		// step to the side we are already off the arrow's line; if dead centre, to the open side
		double side = offX * sx + offZ * sz;
		if (Math.abs(side) < 0.08) {
			int y = MathHelper.floor(py + 0.2);
			boolean leftOk = stepSafe(w, MathHelper.floor(px + sx), y, MathHelper.floor(pz + sz))
					&& w.isPassable(MathHelper.floor(px + sx), y, MathHelper.floor(pz + sz));
			side = leftOk ? 1.0 : -1.0;
		}
		double sign = Math.signum(side);
		dodgeX = sx * sign;
		dodgeZ = sz * sign;
		dodgeTicks = (int) Math.ceil(bestT) + 3;
	}

	private static boolean facing(ClientPlayerEntity p, double dx, double dz, double maxDeg) {
		float want = Motor.yawTo(dx, dz);
		return Math.abs(MathHelper.wrapDegrees(want - p.getYaw())) <= maxDeg;
	}

	/** Overrides this tick's footwork with the side-step (camera untouched). */
	private boolean applyDodge(WorldModel w, Motor motor, ClientPlayerEntity p) {
		if (dodgeTicks <= 0 || shieldWanted) return false;
		motor.forward = motor.back = motor.left = motor.right = false;
		motor.sprint = false;
		safeMove(w, motor, p, dodgeX, dodgeZ);
		return true;
	}

	// ------------------------------------------------------------------ main tick

	/**
	 * @return true when combat (fight or flee) controls the player this tick.
	 */
	boolean tick(MinecraftClient client, WorldModel w, Motor motor, BlockSkills blocks, boolean fightEnabled, int fleeHp) {
		ClientPlayerEntity p = client.player;
		mc = client;
		shieldWanted = false;
		List<LivingEntity> threats = scan(client, p);
		nearestDist = Double.MAX_VALUE;
		for (LivingEntity e : threats) nearestDist = Math.min(nearestDist, p.distanceTo(e));

		if (p.hurtTime > 0) alertTicks = 80;
		else if (alertTicks > 0) alertTicks--;
		if (fleeDirAge > 0) fleeDirAge--;
		if (buildCooldown > 0) buildCooldown--;
		if (coverTicks > 0) coverTicks--;
		detectArrow(client, p, w);

		LivingEntity hiss = nearestHissing(threats, p);

		// --- a build started earlier (pillar / barrier) is finished first
		if (blocks.pillarForCombat()) {
			if (hiss != null && p.distanceTo(hiss) < 7.0) {
				blocks.cancelPillar(); // a pillar is no place to meet a creeper blast
			} else {
				int r = blocks.tickPillar(client, w, p, motor);
				status = blocks.status();
				if (r == BlockSkills.DONE) {
					perched = true;
					perchTicks = 0;
				} else if (r == BlockSkills.FAIL) {
					buildCooldown = 200;
				}
				return true;
			}
		}
		if (blocks.busyBuilding()) {
			int r = blocks.tickBarrier(client, p, motor);
			status = blocks.status();
			if (r == BlockSkills.RUN) return true;
			buildCooldown = r == BlockSkills.DONE ? 160 : 100;
		}
		if (perched && tickPerch(client, motor, p, threats, fleeHp)) return true;

		double engage = alertTicks > 0 ? 16.0 : 9.0;
		List<LivingEntity> relevant = new ArrayList<>();
		for (LivingEntity e : threats) {
			double d = p.distanceTo(e);
			boolean aiming = isRanged(e) && e.isUsingItem() && d <= 16.0;
			if (d <= engage || (isHissing(e) && d < 8.0) || aiming) relevant.add(e);
		}

		float hp = p.getHealth();
		if (relevant.isEmpty()) {
			if (mode == Mode.FLEE && calmTicks < 30 && !threats.isEmpty()) {
				calmTicks++;
				flee(w, motor, p, threats);
				applyDodge(w, motor, p);
				status = "Fleeing";
				return true;
			}
			if (dodgeTicks > 0) { // an arrow from someone we can't see
				applyDodge(w, motor, p);
				status = "Dodging arrow";
				return true;
			}
			mode = Mode.NONE;
			target = null;
			calmTicks = 0;
			fleeTicks = 0;
			stuckTicks = 0;
			return false;
		}
		calmTicks = 0;
		prepShieldHand(client, p);

		boolean canBuild = buildCooldown == 0 && !p.getAbilities().creativeMode && p.isOnGround()
				&& !p.isTouchingWater() && BlockSkills.countBlocks(p.getInventory()) >= 2;
		boolean shieldOk = shieldUsable(client, p);

		// --- a creeper's fuse is burning: shield up, or get out of the blast / out of its sight
		if (hiss != null && relevant.contains(hiss)) {
			double hd = p.distanceTo(hiss);
			double ax = p.getX() - hiss.getX(), az = p.getZ() - hiss.getZ();
			target = hiss;
			if (shieldOk && (hd < 5.0 || stuckTicks > 2)) {
				block(motor, p, hiss);
				safeMove(w, motor, p, ax, az); // edge away behind the shield
				mode = Mode.FIGHT;
				status = "Creeper! Shield up";
				return true;
			}
			if (canBuild && stuckTicks > 3 && hd < 4.5) {
				List<BlockPos> cells = BlockSkills.barrierToward(w, p, -ax, -az, true);
				if (!cells.isEmpty() && !cellsOccupied(client, cells)) {
					blocks.queueBarrier(cells);
					blocks.tickBarrier(client, p, motor);
					status = "Creeper! Blocking";
					return true;
				}
			}
			mode = Mode.FIGHT;
			runAway(w, motor, p, ax, az, true, List.of(hiss));
			status = "Creeper! Running";
			return true;
		}

		// --- an archer we couldn't reach: get out of its sight for a while
		if (coverTicks > 0 && coverFrom != null && coverFrom.isAlive() && relevant.contains(coverFrom)
				&& !meleeWithin(relevant, p, 4.0)) {
			mode = Mode.FLEE;
			if (shieldOk && coverFrom.isUsingItem()) {
				block(motor, p, coverFrom);
				safeMove(w, motor, p, p.getX() - coverFrom.getX(), p.getZ() - coverFrom.getZ());
			} else {
				runAway(w, motor, p, p.getX() - coverFrom.getX(), p.getZ() - coverFrom.getZ(), sprintOk(p), List.of(coverFrom));
				applyDodge(w, motor, p);
			}
			status = "Taking cover";
			return true;
		}

		boolean lowHp = hp <= fleeHp;
		boolean recovered = hp >= Math.min(p.getMaxHealth(), fleeHp + 6);
		if (mode == Mode.FLEE && !recovered) lowHp = true;

		boolean cornered = mode == Mode.FLEE && fleeTicks > 160 && nearestDist < 2.5;
		LivingEntity archer = drawingArcher(relevant, p);
		// a pillar only helps against melee mobs: creepers blow it up, archers shoot us on top
		boolean pillarSafe = !creeperWithin(relevant, p, 8.0) && (shieldOk || archer == null);
		// cornered at low HP: tower up out of melee reach and wait to heal
		if (lowHp && canBuild && pillarSafe && (cornered || (stuckTicks > 10 && nearestDist < 3.0))) {
			blocks.startPillar(2, true);
			blocks.tickPillar(client, w, p, motor);
			status = blocks.status();
			mode = Mode.FLEE;
			return true;
		}
		if ((lowHp || !fightEnabled) && !cornered) {
			if (mode != Mode.FLEE) fleeTicks = 0;
			mode = Mode.FLEE;
			fleeTicks++;
			// an archer is aiming and nothing is in our face: back off behind the shield
			if (archer != null && shieldOk && !meleeWithin(relevant, p, 4.0) && !creeperWithin(relevant, p, 5.0)) {
				target = archer;
				block(motor, p, archer);
				safeMove(w, motor, p, p.getX() - archer.getX(), p.getZ() - archer.getZ());
				status = "Fleeing · shield up";
				return true;
			}
			// running down a tunnel? wall it off behind us
			if (canBuild && trySeal(client, w, motor, blocks, p, relevant)) {
				status = blocks.status();
				return true;
			}
			flee(w, motor, p, relevant);
			applyDodge(w, motor, p);
			status = lowHp ? "Fleeing · low HP" : "Avoiding mobs";
			return true;
		}

		mode = Mode.FIGHT;
		fight(client, w, motor, blocks, p, relevant, canBuild, shieldOk, archer);
		return true;
	}

	private static boolean sprintOk(ClientPlayerEntity p) {
		return p.getHungerManager().getFoodLevel() > 6;
	}

	/** Block the 1-wide tunnel between us and the mobs chasing us (feet + head block). */
	private boolean trySeal(MinecraftClient client, WorldModel w, Motor motor, BlockSkills blocks, ClientPlayerEntity p,
			List<LivingEntity> relevant) {
		LivingEntity near = null;
		double nd = Double.MAX_VALUE;
		for (LivingEntity e : relevant) {
			double d = p.distanceTo(e);
			if (d < nd) {
				nd = d;
				near = e;
			}
		}
		if (near == null || nd < 3.0 || nd > 7.0) return false;
		double tx = near.getX() - p.getX(), tz = near.getZ() - p.getZ();
		double tl = Math.sqrt(tx * tx + tz * tz);
		if (tl < 1.0E-3) return false;
		for (LivingEntity e : relevant) { // everyone must be on that side of us
			double ex = e.getX() - p.getX(), ez = e.getZ() - p.getZ();
			double el = Math.sqrt(ex * ex + ez * ez);
			if (el > 1.0E-3 && (ex * tx + ez * tz) / (el * tl) < 0.55) return false;
		}
		List<BlockPos> cells = BlockSkills.barrierToward(w, p, tx, tz, false);
		if (cells.isEmpty() || cellsOccupied(client, cells)) return false;
		blocks.queueBarrier(cells);
		blocks.tickBarrier(client, p, motor);
		return true;
	}

	private static boolean cellsOccupied(MinecraftClient client, List<BlockPos> cells) {
		for (BlockPos c : cells) {
			if (!client.world.getOtherEntities(null, new Box(c), e -> e instanceof LivingEntity).isEmpty()) return true;
		}
		return false;
	}

	/** Standing on our pillar: don't move, hit whatever reaches up, come down once healed. */
	private boolean tickPerch(MinecraftClient client, Motor motor, ClientPlayerEntity p, List<LivingEntity> threats, int fleeHp) {
		perchTicks++;
		boolean shieldOk = shieldUsable(client, p);
		LivingEntity archer = drawingArcher(threats, p);
		// a creeper at the foot of the pillar blows it (and us) up; without a shield an archer
		// just shoots us off — get down and deal with it on the ground
		if (creeperWithin(threats, p, 6.0) || (archer != null && !shieldOk)) {
			perched = false;
			return false;
		}
		boolean recovered = p.getHealth() >= Math.min(p.getMaxHealth(), fleeHp + 6);
		LivingEntity near = null;
		double nd = Double.MAX_VALUE;
		for (LivingEntity e : threats) {
			double d = p.distanceTo(e);
			if (d < nd) {
				nd = d;
				near = e;
			}
		}
		if (perchTicks > 900 || (recovered && perchTicks > 40) || (nd > 7.0 && perchTicks > 60) || p.isTouchingWater()) {
			perched = false;
			return false;
		}
		status = "On a pillar · healing";
		double reach = Math.max(2.5, p.getEntityInteractionRange() - 0.25);
		boolean swing = near != null && eyeToBox(p, near.getBoundingBox()) <= reach && p.getAttackCooldownProgress(0.5F) >= 0.92F;
		if (archer != null && !swing) {
			block(motor, p, archer);
			status = "On a pillar · blocking";
			return true;
		}
		if (near != null) {
			target = near;
			motor.lookAt(p, new Vec3d(near.getX(), near.getY() + near.getHeight() * 0.7, near.getZ()), 22.0F);
			if (swing) strike(client, p);
		}
		return true;
	}

	// ------------------------------------------------------------------ fight

	private void fight(MinecraftClient client, WorldModel w, Motor motor, BlockSkills blocks, ClientPlayerEntity p,
			List<LivingEntity> relevant, boolean canBuild, boolean shieldOk, LivingEntity archer) {
		// target choice: creeper > closest — but stay on the current target for a while so
		// the camera doesn't flick back and forth between two mobs
		LivingEntity best = null;
		double bestScore = Double.MAX_VALUE;
		for (LivingEntity e : relevant) {
			double d = p.distanceTo(e);
			double score = d;
			if (e instanceof CreeperEntity) score -= 2.0;
			if (e == target) score -= 2.5;
			if (score < bestScore) {
				bestScore = score;
				best = e;
			}
		}
		boolean keep = target != null && target.isAlive() && relevant.contains(target) && targetLock < 30;
		if (keep && best != target) {
			best = target;
		}
		if (best != target) targetLock = 0;
		else targetLock++;
		if (targetLock >= 30 && best == target) targetLock = 0; // re-evaluate periodically
		target = best;
		if (target == null) return;

		int weapon = InventoryBrain.bestWeapon(p.getInventory());
		if (weapon >= 0 && weapon != McCompat.selectedSlot(p.getInventory())) {
			InventoryBrain.selectSlot(client, weapon, InventoryBrain.spareHotbarSlot(p.getInventory(), -1));
		}

		Vec3d aimPoint = chest(target);
		motor.lookAt(p, aimPoint, 24.0F);

		double dist = p.distanceTo(target);
		double reach = Math.max(2.5, p.getEntityInteractionRange() - 0.25);
		double eyeDist = eyeToBox(p, target.getBoundingBox());
		float cooldown = p.getAttackCooldownProgress(0.5F);
		boolean ready = cooldown >= 0.9F;
		int crowd = 0;
		for (LivingEntity e : relevant) if (p.distanceTo(e) < 6.0) crowd++;

		// away vector (from weighted crowd centre)
		double ax = 0, az = 0;
		for (LivingEntity e : relevant) {
			double d = Math.max(0.6, p.distanceTo(e));
			ax += (p.getX() - e.getX()) / (d * d);
			az += (p.getZ() - e.getZ()) / (d * d);
		}
		double toTx = target.getX() - p.getX(), toTz = target.getZ() - p.getZ();

		// aim first, click only when the crosshair is really on the mob
		boolean canHit = eyeDist <= reach && Hands.lookingAt(p, target);

		if (target instanceof CreeperEntity) {
			fightCreeper(client, w, motor, blocks, p, dist, canHit, ready, shieldOk, canBuild, toTx, toTz);
			applyDodge(w, motor, p);
			return;
		}

		boolean ranged = isRanged(target);
		boolean drawing = ranged && target.isUsingItem();
		boolean justShot = lastDrawing && !drawing;
		lastDrawing = drawing;

		// --- crit jump: jump at full cooldown and strike while falling
		if (critJump) {
			if (!p.isOnGround() && p.getVelocity().y < -0.05 && canHit && cooldown >= 0.9F) {
				strike(client, p);
				retreatTicks = crowd >= 2 ? 14 : 8;
				critJump = false;
			} else if (p.isOnGround() && p.getVelocity().y <= 0.0) {
				critJump = false;
			}
			safeMove(w, motor, p, toTx, toTz);
			status = "Fighting " + target.getName().getString();
			return;
		}

		// what the shield should face while we wait for the next swing
		LivingEntity blockFrom = null;
		if (shieldOk && !(canHit && cooldown >= 0.92F)) {
			if (!ranged && dist < 3.6 && crowd <= 2) blockFrom = target;                      // between swings
			else if (archer != null && p.distanceTo(archer) > 3.0 && !meleeWithin(relevant, p, 4.0)) blockFrom = archer;
			else if (crowd >= 2 && stuckTicks > 5) blockFrom = target;                         // pinned down
		}

		if (canHit && cooldown >= 0.92F) {
			// (the shield drops this tick; strike() waits until it is really down)
			boolean crit = crowd <= 1 && p.isOnGround() && !p.isTouchingWater() && eyeDist < reach - 0.4
					&& target.getHealth() > 3.0F && !p.isUsingItem() && !autoCrit;
			if (crit) {
				motor.jump = true;
				critJump = true;
			} else if (strike(client, p)) {
				retreatTicks = ranged ? 0 : (crowd >= 2 ? 14 : 8); // archers: stay in their face
			}
		} else if (blockFrom != null) {
			block(motor, p, blockFrom);
			retreatTicks = 0;
			if (blockFrom == target && dist > reach - 0.3) {
				safeMove(w, motor, p, toTx, toTz); // keep closing in (slowly) behind the shield
			} else if (crowd >= 2) {
				safeMove(w, motor, p, ax, az);
			}
			status = blockFrom == archer ? "Blocking arrows" : "Shield up · " + target.getName().getString();
			trackApproach(p, ranged, dist, relevant);
			return;
		} else if (retreatTicks > 0) {
			retreatTicks--;
			// back off away from the crowd while the cooldown recharges
			double rx = crowd >= 2 ? ax : -toTx;
			double rz = crowd >= 2 ? az : -toTz;
			if (crowd >= 2) {
				// circle-strafe a little so the group can't surround us
				double px = -rz * 0.6 * strafeDir, pz = rx * 0.6 * strafeDir;
				rx += px;
				rz += pz;
			}
			safeMove(w, motor, p, rx, rz);
		} else if (dist > reach - 0.3) {
			if (ranged) {
				// skeletons aim where we are, not where we will be: keep sliding sideways while
				// the bow is drawn and only switch sides right after it shoots; sprint straight in
				// while it reloads
				if (justShot) strafeDir = -strafeDir;
				double side = drawing && dist > 3.5 ? 0.9 : (dist > 7.0 ? 0.3 : 0.0);
				double mx = toTx - toTz * side * strafeDir;
				double mz = toTz + toTx * side * strafeDir;
				safeMove(w, motor, p, mx, mz);
				motor.sprint = dist > 3.0 && sprintOk(p);
			} else if (cooldown >= 0.7F || dist > 5.0) {
				// only close in when the swing will be ready on arrival (timed approach)
				safeMove(w, motor, p, toTx, toTz);
				motor.sprint = dist > 4.5 && sprintOk(p);
			}
		} else if (crowd >= 2) {
			safeMove(w, motor, p, ax, az);
		}
		if (!ranged && ++strafeTimer > 40) {
			strafeTimer = 0;
			strafeDir = -strafeDir;
		}
		trackApproach(p, ranged, dist, relevant);
		applyDodge(w, motor, p);
		status = (crowd >= 2 ? "Kiting " + crowd + " mobs" : "Fighting " + target.getName().getString());
	}

	/** Archer not getting closer for 5 s (on a ledge, across a ravine...)? Take cover instead. */
	private void trackApproach(ClientPlayerEntity p, boolean ranged, double dist, List<LivingEntity> relevant) {
		if (!ranged) {
			trackTarget = null;
			return;
		}
		if (target != trackTarget) {
			trackTarget = target;
			approachBest = dist;
			approachTicks = 0;
			return;
		}
		if (dist < approachBest - 0.75) {
			approachBest = dist;
			approachTicks = 0;
		} else if (++approachTicks > 100 && !meleeWithin(relevant, p, 4.0)) {
			coverFrom = target;
			coverTicks = 120;
			approachTicks = 0;
			approachBest = dist;
		}
	}

	private void fightCreeper(MinecraftClient client, WorldModel w, Motor motor, BlockSkills blocks, ClientPlayerEntity p,
			double dist, boolean canHit, boolean ready, boolean shieldOk, boolean canBuild, double toTx, double toTz) {
		// without a shield a creeper blast at low HP is a death sentence: keep it at arm's length
		boolean careful = !shieldOk && p.getHealth() + p.getArmor() * 0.6F < 15.0F;
		if (careful) {
			if (canBuild && trySeal(client, w, motor, blocks, p, List.of(target))) {
				status = blocks.status();
				return;
			}
			if (dist < 5.0) runAway(w, motor, p, -toTx, -toTz, sprintOk(p), List.of(target));
			else if (dist < 7.0) safeMove(w, motor, p, -toTx, -toTz);
			status = "Creeper · keeping away";
			return;
		}
		if (canHit && ready) {
			// keep running into it while clicking: a sprint hit knocks it back much further
			safeMove(w, motor, p, toTx, toTz);
			motor.sprint = sprintOk(p);
			if (strike(client, p)) retreatTicks = 24;
		} else if (retreatTicks > 0 || (dist < 3.8 && !ready)) {
			// back off to a safe distance before the next poke
			retreatTicks = dist >= 5.0 ? 0 : Math.max(0, retreatTicks - 1);
			safeMove(w, motor, p, -toTx, -toTz);
		} else if (ready) {
			safeMove(w, motor, p, toTx, toTz);
			motor.sprint = sprintOk(p);
		} else if (dist < 5.0) {
			safeMove(w, motor, p, -toTx, -toTz);
		}
		status = "Fighting Creeper";
	}

	/** One real left click — only when the crosshair is on the target and the shield is down. */
	private boolean strike(MinecraftClient client, ClientPlayerEntity p) {
		if (target == null || !target.isAlive() || !Hands.lookingAt(p, target)) return false;
		if (p.isUsingItem()) return false; // vanilla ignores clicks while the shield is up
		Hands.tapAttack(client);
		return true;
	}

	LivingEntity target() {
		return target;
	}

	// ------------------------------------------------------------------ flee

	private void flee(WorldModel w, Motor motor, ClientPlayerEntity p, List<LivingEntity> threats) {
		double ax = 0, az = 0;
		for (LivingEntity e : threats) {
			double d = Math.max(0.6, p.distanceTo(e));
			ax += (p.getX() - e.getX()) / (d * d);
			az += (p.getZ() - e.getZ()) / (d * d);
		}
		runAway(w, motor, p, ax, az, sprintOk(p), hideTargets(threats, p));
	}

	/**
	 * Picks the safest open direction roughly away from (ax, az) and sprints along it. Each of 16
	 * directions is walked ahead up to 5 blocks; a spot out of sight of {@code hideFrom} (around
	 * a corner) scores high — a creeper that loses sight of us defuses, an archer can't shoot.
	 */
	private void runAway(WorldModel w, Motor motor, ClientPlayerEntity p, double ax, double az, boolean sprint,
			List<LivingEntity> hideFrom) {
		double len = Math.sqrt(ax * ax + az * az);
		if (len < 1.0E-4) {
			double yaw = Math.toRadians(p.getYaw());
			ax = Math.sin(yaw);
			az = -Math.cos(yaw);
			len = 1.0;
		}
		ax /= len;
		az /= len;
		if (--rethink <= 0 || fleeDirAge <= 0) {
			rethink = 4;
			boolean hasPrev = fleeDirAge > 0;
			double bestScore = -Double.MAX_VALUE;
			double bx = ax, bz = az;
			int bestRun = 0;
			for (int i = 0; i < 16; i++) {
				double ang = i * (Math.PI * 2.0 / 16.0);
				double dx = Math.cos(ang), dz = Math.sin(ang);
				int[] probe = probeRun(w, p, dx, dz, hideFrom);
				if (probe[0] < 0) continue; // lava / cliff
				double away = dx * ax + dz * az;
				double score = away + Math.min(probe[0], 4) * 0.3;
				if (probe[0] == 0) score -= 1.5;
				if (probe[1] > 0) score += 2.2 - probe[1] * 0.3;
				if (!hideFrom.isEmpty() && away < -0.3) score -= 1.0; // never run back past the danger
				// hysteresis: prefer to keep running the way we already run (no camera whiplash)
				if (hasPrev) score += (dx * fleeDirX + dz * fleeDirZ) * 0.6;
				if (score > bestScore) {
					bestScore = score;
					bx = dx;
					bz = dz;
					bestRun = probe[0];
				}
			}
			fleeDirX = bx;
			fleeDirZ = bz;
			fleeRun = bestRun;
		}
		fleeDirAge = 25;
		boolean blocked = p.horizontalCollision && p.getVelocity().horizontalLengthSquared() < 0.002;
		if (fleeRun <= 0 || blocked) stuckTicks++;
		else stuckTicks = 0;
		motor.look(Motor.yawTo(fleeDirX, fleeDirZ), 5.0F, 22.0F);
		if (motor.yawError(p) < 50.0F) {
			motor.forward = true;
			motor.sprint = sprint;
		} else {
			safeMove(w, motor, p, fleeDirX, fleeDirZ);
		}
		if (p.horizontalCollision && p.isOnGround()) motor.jump = true;
		if (p.isTouchingWater()) motor.jump = true;
	}

	/**
	 * Walks a direction ahead: {run length 0..5 (-1 = deadly first step), first step that is out
	 * of sight of every mob in hideFrom (0 = none)}.
	 */
	private int[] probeRun(WorldModel w, ClientPlayerEntity p, double dx, double dz, List<LivingEntity> hideFrom) {
		int y = MathHelper.floor(p.getY() + 0.2);
		int run = 0, hideAt = 0;
		for (int k = 1; k <= 5; k++) {
			int x = MathHelper.floor(p.getX() + dx * k);
			int z = MathHelper.floor(p.getZ() + dz * k);
			if (!stepSafe(w, x, y, z)) {
				if (k == 1) return new int[]{-1, 0};
				break;
			}
			if (w.isPassable(x, y, z) && w.isPassable(x, y + 1, z)) {
				int ny = y;
				while (ny > y - 3 && w.isPassable(x, ny - 1, z) && !w.isWater(x, ny - 1, z)) ny--;
				y = ny;
			} else if (w.isStandable(x, y, z) && w.isPassable(x, y + 1, z) && w.isPassable(x, y + 2, z)) {
				y = y + 1; // one-block step up
			} else {
				break;
			}
			run = k;
			if (hideAt == 0 && !hideFrom.isEmpty() && hiddenFrom(hideFrom, new Vec3d(x + 0.5, y + 1.5, z + 0.5))) {
				hideAt = k;
			}
		}
		return new int[]{run, hideAt};
	}

	/** No line of sight from any of these mobs' eyes to the spot (head height). */
	private boolean hiddenFrom(List<LivingEntity> from, Vec3d spot) {
		if (mc == null || mc.world == null) return false;
		for (LivingEntity e : from) {
			HitResult h = mc.world.raycast(new RaycastContext(e.getEyePos(), spot, RaycastContext.ShapeType.COLLIDER,
					RaycastContext.FluidHandling.NONE, e));
			if (h.getType() == HitResult.Type.MISS) return false;
		}
		return true;
	}

	/** Never walk into lava/fire or off a drop deeper than 3 blocks. */
	static boolean stepSafe(WorldModel w, int x, int y, int z) {
		if (w.isLava(x, y, z) || w.isLava(x, y + 1, z)) return false;
		for (int d = 1; d <= 4; d++) {
			if (w.isLava(x, y - d, z)) return false;
			if (w.isStandable(x, y - d, z) || w.isWater(x, y - d, z)) return true;
			if (!w.isPassable(x, y - d, z)) return true;
		}
		return false;
	}

	/** moveWorld with a cliff/lava guard; tries sidestepping if the direct way is unsafe. */
	static void safeMove(WorldModel w, Motor motor, ClientPlayerEntity p, double vx, double vz) {
		double len = Math.sqrt(vx * vx + vz * vz);
		if (len < 1.0E-4) return;
		vx /= len;
		vz /= len;
		int y = MathHelper.floor(p.getY() + 0.2);
		double[][] tries = {{vx, vz}, {vx - vz * 0.8, vz + vx * 0.8}, {vx + vz * 0.8, vz - vx * 0.8}, {-vz, vx}, {vz, -vx}};
		for (double[] t : tries) {
			int x = MathHelper.floor(p.getX() + t[0] * 0.9);
			int z = MathHelper.floor(p.getZ() + t[1] * 0.9);
			if (stepSafe(w, x, y, z)) {
				motor.moveWorld(p, t[0], t[1]);
				if (p.horizontalCollision && p.isOnGround()) motor.jump = true;
				return;
			}
		}
	}

	static double eyeToBox(ClientPlayerEntity p, Box b) {
		Vec3d e = p.getEyePos();
		double cx = MathHelper.clamp(e.x, b.minX, b.maxX);
		double cy = MathHelper.clamp(e.y, b.minY, b.maxY);
		double cz = MathHelper.clamp(e.z, b.minZ, b.maxZ);
		double dx = e.x - cx, dy = e.y - cy, dz = e.z - cz;
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}
}
