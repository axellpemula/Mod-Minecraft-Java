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
import net.minecraft.util.Hand;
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
 *       safest open direction away from danger, never into lava or off cliffs.</li>
 * </ul>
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
			if (d < 5.0 || p.canSee(e)) {
				out.add(e);
			}
		}
		return out;
	}

	// ------------------------------------------------------------------ main tick

	/**
	 * @return true when combat (fight or flee) controls the player this tick.
	 */
	boolean tick(MinecraftClient client, WorldModel w, Motor motor, boolean fightEnabled, int fleeHp) {
		ClientPlayerEntity p = client.player;
		List<LivingEntity> threats = scan(client, p);
		nearestDist = Double.MAX_VALUE;
		for (LivingEntity e : threats) nearestDist = Math.min(nearestDist, p.distanceTo(e));

		if (p.hurtTime > 0) alertTicks = 80;
		else if (alertTicks > 0) alertTicks--;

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
			return false;
		}
		calmTicks = 0;

		boolean lowHp = hp <= fleeHp;
		boolean recovered = hp >= Math.min(p.getMaxHealth(), fleeHp + 6);
		if (mode == Mode.FLEE && !recovered) lowHp = true;

		boolean cornered = mode == Mode.FLEE && fleeTicks > 160 && nearestDist < 2.5;
		if ((lowHp || !fightEnabled) && !cornered) {
			if (mode != Mode.FLEE) fleeTicks = 0;
			mode = Mode.FLEE;
			fleeTicks++;
			flee(w, motor, p, relevant);
			status = lowHp ? "Fleeing · low HP" : "Avoiding mobs";
			return true;
		}

		mode = Mode.FIGHT;
		fight(client, w, motor, p, relevant);
		return true;
	}

	// ------------------------------------------------------------------ fight

	private void fight(MinecraftClient client, WorldModel w, Motor motor, ClientPlayerEntity p, List<LivingEntity> relevant) {
		// target choice: hissing creeper > closest
		LivingEntity best = null;
		double bestScore = Double.MAX_VALUE;
		for (LivingEntity e : relevant) {
			double d = p.distanceTo(e);
			double score = d;
			if (e instanceof CreeperEntity) score -= 2.0;
			if (e == target) score -= 1.0; // stick to the current target
			if (score < bestScore) {
				bestScore = score;
				best = e;
			}
		}
		target = best;
		if (target == null) return;

		int weapon = InventoryBrain.bestWeapon(p.getInventory());
		if (weapon >= 0 && weapon != p.getInventory().getSelectedSlot()) {
			InventoryBrain.selectSlot(client, weapon, InventoryBrain.spareHotbarSlot(p.getInventory(), -1));
		}

		Vec3d aimPoint = new Vec3d(target.getX(), target.getY() + target.getHeight() * 0.6, target.getZ());
		motor.lookAt(p, aimPoint, 38.0F);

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

		boolean aimed = motor.aimError(p) < 30.0F;
		boolean canHit = eyeDist <= reach && aimed;

		if (target instanceof CreeperEntity creeper) {
			boolean hissing = creeper.getFuseSpeed() > 0 || creeper.getLerpedFuseTime(0.0F) > 0.15F;
			if (hissing) {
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

	private void strike(MinecraftClient client, ClientPlayerEntity p) {
		if (client.interactionManager == null || target == null || !target.isAlive()) return;
		client.interactionManager.attackEntity(p, target);
		p.swingHand(Hand.MAIN_HAND);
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
		double bestScore = -Double.MAX_VALUE;
		double bx = ax, bz = az;
		for (int i = 0; i < 16; i++) {
			double ang = i * (Math.PI * 2.0 / 16.0);
			double dx = Math.cos(ang), dz = Math.sin(ang);
			double score = dx * ax + dz * az;
			int open = openness(w, p, dx, dz);
			if (open < 0) continue; // lava / cliff
			score += open * 0.35;
			if (score > bestScore) {
				bestScore = score;
				bx = dx;
				bz = dz;
			}
		}
		motor.look(Motor.yawTo(bx, bz), 5.0F, 30.0F);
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
