package com.axell.voidclient.client.autopilot;

import java.util.ArrayList;
import java.util.List;

import com.axell.voidclient.client.render.ShadowSoldierVisuals;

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
import net.minecraft.entity.mob.ZombifiedPiglinEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Melee combat & survival brain.
 *
 * <ul>
 *   <li><b>Hit &amp; run (tarik ulur)</b>: approach, strike only at full attack cooldown,
 *       then back off while the cooldown recharges so mobs rarely land a hit.</li>
 *   <li><b>Crowds</b>: with 2+ mobs close by the bot keeps retreating away from the weighted
 *       centre of the group and only strikes whoever steps into reach.</li>
 *   <li><b>Creepers</b>: poke and retreat; if a creeper starts hissing the bot sprints away
 *       until it is out of blast range.</li>
 *   <li><b>Ranged mobs</b>: zig-zag approach to dodge arrows.</li>
 *   <li><b>Flee</b>: below the HP threshold (or when fighting is disabled) it runs along the
 *       safest open direction away from danger, never into lava or off cliffs. The chosen
 *       direction is kept (hysteresis) so the camera doesn't whip around.</li>
 *   <li><b>Build to survive</b>: seals a tunnel behind itself, shields itself from a hissing
 *       creeper it can't outrun, or pillars up and waits to heal when cornered.</li>
 * </ul>
 * Every hit is a real left click, made only when the crosshair is actually on the mob.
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
	private int stuckTicks;
	private boolean perched;
	private int perchTicks;
	private int buildCooldown;

	Mode mode() {
		return mode;
	}

	String status() {
		return status;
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
		stuckTicks = 0;
		perched = false;
		perchTicks = 0;
		buildCooldown = 0;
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

	// ------------------------------------------------------------------ main tick

	/**
	 * @return true when combat (fight or flee) controls the player this tick.
	 */
	boolean tick(MinecraftClient client, WorldModel w, Motor motor, BlockSkills blocks, boolean fightEnabled, int fleeHp) {
		ClientPlayerEntity p = client.player;
		List<LivingEntity> threats = scan(client, p);
		nearestDist = Double.MAX_VALUE;
		for (LivingEntity e : threats) nearestDist = Math.min(nearestDist, p.distanceTo(e));

		if (p.hurtTime > 0) alertTicks = 80;
		else if (alertTicks > 0) alertTicks--;
		if (fleeDirAge > 0) fleeDirAge--;
		if (buildCooldown > 0) buildCooldown--;

		// --- a build started earlier (pillar / barrier) is finished first
		if (blocks.pillarForCombat()) {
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
			boolean hissing = e instanceof CreeperEntity c && c.getFuseSpeed() > 0;
			if (d <= engage || (hissing && d < 8.0)) relevant.add(e);
		}

		float hp = p.getHealth();
		if (relevant.isEmpty()) {
			if (mode == Mode.FLEE && calmTicks < 30 && !threats.isEmpty()) {
				calmTicks++;
				flee(w, motor, p, threats);
				status = "Fleeing";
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

		boolean lowHp = hp <= fleeHp;
		boolean recovered = hp >= Math.min(p.getMaxHealth(), fleeHp + 6);
		if (mode == Mode.FLEE && !recovered) lowHp = true;

		boolean cornered = mode == Mode.FLEE && fleeTicks > 160 && nearestDist < 2.5;
		boolean canBuild = buildCooldown == 0 && !p.getAbilities().creativeMode && p.isOnGround()
				&& !p.isTouchingWater() && BlockSkills.countBlocks(p.getInventory()) >= 2;
		// cornered at low HP: tower up out of melee reach and wait to heal
		if (lowHp && canBuild && (cornered || (stuckTicks > 10 && nearestDist < 3.0))) {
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
			// running down a tunnel? wall it off behind us
			if (canBuild && trySeal(client, w, motor, blocks, p, relevant)) {
				status = blocks.status();
				return true;
			}
			flee(w, motor, p, relevant);
			status = lowHp ? "Fleeing · low HP" : "Avoiding mobs";
			return true;
		}

		mode = Mode.FIGHT;
		fight(client, w, motor, blocks, p, relevant, canBuild);
		return true;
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
		if (near != null) {
			target = near;
			motor.lookAt(p, new Vec3d(near.getX(), near.getY() + near.getHeight() * 0.7, near.getZ()), 22.0F);
			double reach = Math.max(2.5, p.getEntityInteractionRange() - 0.25);
			if (eyeToBox(p, near.getBoundingBox()) <= reach && p.getAttackCooldownProgress(0.5F) >= 0.92F) {
				strike(client, p);
			}
		}
		return true;
	}

	// ------------------------------------------------------------------ fight

	private void fight(MinecraftClient client, WorldModel w, Motor motor, BlockSkills blocks, ClientPlayerEntity p,
			List<LivingEntity> relevant, boolean canBuild) {
		// target choice: hissing creeper > closest — but stay on the current target for a while so
		// the camera doesn't flick back and forth between two mobs
		LivingEntity best = null;
		double bestScore = Double.MAX_VALUE;
		for (LivingEntity e : relevant) {
			double d = p.distanceTo(e);
			double score = d;
			if (e instanceof CreeperEntity c) score -= c.getFuseSpeed() > 0 ? 6.0 : 2.0;
			if (e == target) score -= 2.5;
			if (score < bestScore) {
				bestScore = score;
				best = e;
			}
		}
		boolean keep = target != null && target.isAlive() && relevant.contains(target) && targetLock < 30
				&& !(best instanceof CreeperEntity bc && bc.getFuseSpeed() > 0);
		if (keep && best != target) {
			best = target;
		}
		if (best != target) targetLock = 0;
		else targetLock++;
		if (targetLock >= 30 && best == target) targetLock = 0; // re-evaluate periodically
		target = best;
		if (target == null) return;

		int weapon = InventoryBrain.bestWeapon(p.getInventory());
		if (weapon >= 0 && weapon != p.getInventory().getSelectedSlot()) {
			InventoryBrain.selectSlot(client, weapon, InventoryBrain.spareHotbarSlot(p.getInventory(), -1));
		}

		Vec3d aimPoint = new Vec3d(target.getX(), target.getY() + target.getHeight() * 0.6, target.getZ());
		motor.lookAt(p, aimPoint, 24.0F);

		double dist = p.distanceTo(target);
		double reach = Math.max(2.5, p.getEntityInteractionRange() - 0.25);
		double eyeDist = eyeToBox(p, target.getBoundingBox());
		float cooldown = p.getAttackCooldownProgress(0.5F);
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

		if (target instanceof CreeperEntity creeper) {
			boolean hissing = creeper.getFuseSpeed() > 0 || creeper.getLerpedFuseTime(0.0F) > 0.15F;
			if (hissing) {
				// can't outrun it (stuck / dead end)? put blocks between us and the blast
				if (canBuild && stuckTicks > 3 && dist < 4.5) {
					List<BlockPos> cells = BlockSkills.barrierToward(w, p, toTx, toTz, true);
					if (!cells.isEmpty() && !cellsOccupied(client, cells)) {
						blocks.queueBarrier(cells);
						blocks.tickBarrier(client, p, motor);
						status = "Creeper! Blocking";
						return;
					}
				}
				status = "Creeper! Running";
				runAway(w, motor, p, ax, az, true);
				return;
			}
			if (canHit && cooldown >= 0.9F) {
				strike(client, p);
				retreatTicks = 14;
			} else if (retreatTicks > 0 || dist < 3.2 && cooldown < 0.9F) {
				retreatTicks = Math.max(0, retreatTicks - 1);
				safeMove(w, motor, p, -toTx, -toTz);
			} else if (cooldown >= 0.75F) {
				safeMove(w, motor, p, toTx, toTz);
			}
			status = "Fighting Creeper";
			return;
		}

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

		if (canHit && cooldown >= 0.92F) {
			boolean crit = crowd <= 1 && p.isOnGround() && !p.isTouchingWater() && eyeDist < reach - 0.4
					&& target.getHealth() > 3.0F;
			if (crit) {
				motor.jump = true;
				critJump = true;
			} else {
				strike(client, p);
				retreatTicks = crowd >= 2 ? 14 : 8;
			}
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
			double mx = toTx, mz = toTz;
			boolean ranged = target instanceof AbstractSkeletonEntity || target instanceof PillagerEntity
					|| target instanceof BlazeEntity || target instanceof WitchEntity;
			if (ranged && dist > 4.0) {
				if (++strafeTimer > 12) {
					strafeTimer = 0;
					strafeDir = -strafeDir;
				}
				mx = toTx - toTz * 0.9 * strafeDir;
				mz = toTz + toTx * 0.9 * strafeDir;
			}
			// only close in when the swing will be ready on arrival (timed approach)
			if (cooldown >= 0.7F || dist > 5.0) {
				safeMove(w, motor, p, mx, mz);
				motor.sprint = dist > 4.5 && p.getHungerManager().getFoodLevel() > 6;
			}
		} else if (crowd >= 2) {
			safeMove(w, motor, p, ax, az);
		}
		if (++strafeTimer > 40) {
			strafeTimer = 0;
			strafeDir = -strafeDir;
		}
		status = (crowd >= 2 ? "Kiting " + crowd + " mobs" : "Fighting " + target.getName().getString());
	}

	/** One real left click — only when the crosshair is on the target (vanilla does the hit + swing). */
	private boolean strike(MinecraftClient client, ClientPlayerEntity p) {
		if (target == null || !target.isAlive() || !Hands.lookingAt(p, target)) return false;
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
		runAway(w, motor, p, ax, az, p.getHungerManager().getFoodLevel() > 6);
	}

	/** Picks the safest open direction roughly away from (ax, az) and sprints along it. */
	private void runAway(WorldModel w, Motor motor, ClientPlayerEntity p, double ax, double az, boolean sprint) {
		double len = Math.sqrt(ax * ax + az * az);
		if (len < 1.0E-4) {
			double yaw = Math.toRadians(p.getYaw());
			ax = Math.sin(yaw);
			az = -Math.cos(yaw);
			len = 1.0;
		}
		ax /= len;
		az /= len;
		boolean hasPrev = fleeDirAge > 0;
		double bestScore = -Double.MAX_VALUE;
		double bx = ax, bz = az;
		int bestOpen = -1;
		for (int i = 0; i < 16; i++) {
			double ang = i * (Math.PI * 2.0 / 16.0);
			double dx = Math.cos(ang), dz = Math.sin(ang);
			double score = dx * ax + dz * az;
			int open = openness(w, p, dx, dz);
			if (open < 0) continue; // lava / cliff
			score += open * 0.35;
			// hysteresis: prefer to keep running the way we already run (no camera whiplash)
			if (hasPrev) score += (dx * fleeDirX + dz * fleeDirZ) * 0.65;
			if (score > bestScore) {
				bestScore = score;
				bx = dx;
				bz = dz;
				bestOpen = open;
			}
		}
		fleeDirX = bx;
		fleeDirZ = bz;
		fleeDirAge = 25;
		if (bestOpen <= 0) stuckTicks++;
		else stuckTicks = 0;
		motor.look(Motor.yawTo(bx, bz), 5.0F, 22.0F);
		if (motor.yawError(p) < 50.0F) {
			motor.forward = true;
			motor.sprint = sprint;
		} else {
			safeMove(w, motor, p, bx, bz);
		}
		if (p.horizontalCollision && p.isOnGround()) motor.jump = true;
		if (p.isTouchingWater()) motor.jump = true;
	}

	/** -1 = deadly, 0 = blocked, 1..2 = open blocks ahead. */
	private static int openness(WorldModel w, ClientPlayerEntity p, double dx, double dz) {
		int score = 0;
		for (int k = 1; k <= 2; k++) {
			int x = MathHelper.floor(p.getX() + dx * k);
			int z = MathHelper.floor(p.getZ() + dz * k);
			int y = MathHelper.floor(p.getY() + 0.2);
			if (!stepSafe(w, x, y, z)) return k == 1 ? -1 : score;
			boolean body = w.isPassable(x, y, z) && w.isPassable(x, y + 1, z);
			boolean jumpUp = !body && w.isStandable(x, y, z) && w.isPassable(x, y + 1, z) && w.isPassable(x, y + 2, z);
			if (!body && !jumpUp) return score;
			score++;
		}
		return score;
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
