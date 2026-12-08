/* Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later. */
package com.axell.voidclient.client.autopilot;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * The math behind Auto Pilot combat. Everything is measured in blocks and game ticks.
 *
 * <ul>
 *   <li><b>α-β tracker</b> ({@link Track}): every mob's position is filtered into a smooth position + velocity
 *       estimate (Benedict–Bordner gains, β = α²/(2−α)). One noisy tick (knockback, a step up) does not throw the
 *       estimate off, and a real change of direction is picked up within a few ticks.</li>
 *   <li><b>Lead aiming</b>: the crosshair is aimed at where the mob <i>will</i> be when the camera gets there,
 *       {@code p + v·τ} relative to our own motion, instead of where it was a tick ago.</li>
 *   <li><b>Angular rate feed-forward</b>: the yaw/pitch speed needed to keep a moving point centred is the time
 *       derivative of atan2, ω = (r × v)/|r|². The camera adds it to its error correction, so it tracks a strafing
 *       mob without lagging behind it.</li>
 *   <li><b>Time to contact</b>: the smallest t ≥ 0 with |r + v·t| = R (a quadratic), used to time the approach so
 *       the swing is fully charged at the moment the mob enters reach.</li>
 *   <li><b>Spacing (PD)</b>: the gap to a melee mob is held at a set point that depends on the attack charge:
 *       just outside the mob's reach while recharging, inside ours when the swing is ready.</li>
 *   <li><b>Target order (Smith's rule)</b>: with several mobs, kill first the one with the highest
 *       threat ÷ (time to reach + time to kill); this minimises the total damage taken over the fight.</li>
 *   <li><b>Creeper blast</b>: vanilla explosion damage as a function of distance, plus the fuse time left, to
 *       decide between running, shielding and fighting.</li>
 *   <li><b>Arrow ballistics</b>: arrows are simulated tick by tick (drag 0.99, gravity 0.05) against our moving
 *       hitbox, so only arrows that really hit are dodged.</li>
 * </ul>
 */
final class CombatMath {
	/** Vanilla: a mob's attack box is its hitbox grown by √2.04 − 0.6 horizontally (Mob#getAttackBoundingBox). */
	static final double MOB_ATTACK_REACH = Math.sqrt(2.04) - 0.6;
	/** Creeper fuse in ticks (Creeper#maxSwell) and explosion power. */
	static final double CREEPER_FUSE = 30.0;
	static final double CREEPER_POWER = 3.0;

	private CombatMath() {
	}

	// ------------------------------------------------------------------ α-β tracker

	/** Position + velocity estimate of one entity. */
	static final class Track {
		private static final double ALPHA = 0.55;
		private static final double BETA = ALPHA * ALPHA / (2.0 - ALPHA); // Benedict–Bordner: critically damped

		double x, y, z;
		double vx, vy, vz;
		long lastTick;
		int samples;

		void update(double mx, double my, double mz, long tick) {
			if (samples == 0 || tick - lastTick > 10) {
				x = mx;
				y = my;
				z = mz;
				vx = vy = vz = 0.0;
				samples = 1;
				lastTick = tick;
				return;
			}
			double dt = Math.max(1, tick - lastTick);
			if (dt <= 0) return;
			// predict
			double px = x + vx * dt, py = y + vy * dt, pz = z + vz * dt;
			// residual
			double rx = mx - px, ry = my - py, rz = mz - pz;
			// teleport / respawn: restart instead of dragging the estimate across the world
			if (rx * rx + ry * ry + rz * rz > 16.0) {
				samples = 0;
				update(mx, my, mz, tick);
				return;
			}
			x = px + ALPHA * rx;
			y = py + ALPHA * ry;
			z = pz + ALPHA * rz;
			vx += BETA / dt * rx;
			vy += BETA / dt * ry;
			vz += BETA / dt * rz;
			// mobs walk at most ~0.5 b/t, a knockback can reach ~1: anything beyond is a glitch
			double sp = Math.sqrt(vx * vx + vz * vz);
			if (sp > 1.2) {
				vx *= 1.2 / sp;
				vz *= 1.2 / sp;
			}
			vy = Math.max(-3.0, Math.min(3.0, vy));
			samples++;
			lastTick = tick;
		}

		Vec3 velocity() {
			return new Vec3(vx, vy, vz);
		}

		/** Estimated position {@code t} ticks from now (constant velocity, no vertical drift on the ground). */
		Vec3 predict(double t, boolean onGround) {
			return new Vec3(x + vx * t, y + (onGround ? 0.0 : vy * t), z + vz * t);
		}
	}

	/** Trackers of every entity the bot looked at recently. */
	static final class Tracker {
		private final Map<UUID, Track> tracks = new HashMap<>();
		private long tick;

		void beginTick() {
			tick++;
			if ((tick & 63) == 0) {
				Iterator<Track> it = tracks.values().iterator();
				while (it.hasNext()) if (tick - it.next().lastTick > 100) it.remove();
			}
		}

		Track observe(Entity e) {
			Track t = tracks.computeIfAbsent(e.getUUID(), k -> new Track());
			if (t.lastTick != tick || t.samples == 0) t.update(e.getX(), e.getY(), e.getZ(), tick);
			return t;
		}

		void clear() {
			tracks.clear();
		}
	}

	// ------------------------------------------------------------------ aiming

	/**
	 * Where to aim at a mob: its chest {@code lead} ticks ahead, relative to our own motion (the camera
	 * moves with us, so only the relative velocity matters).
	 */
	static Vec3 leadPoint(Track t, double chestHeight, boolean targetOnGround, Vec3 selfVel, double lead) {
		Vec3 p = t.predict(lead, targetOnGround);
		return new Vec3(p.x - selfVel.x * lead, p.y + chestHeight, p.z - selfVel.z * lead);
	}

	/**
	 * Angular velocity (degrees per tick) of the direction from {@code eye} to a point moving with relative velocity
	 * {@code v}: the time derivative of yaw = atan2(dz, dx) and pitch = −atan2(dy, h).
	 *
	 * @return {yawRate, pitchRate}
	 */
	static float[] angularRate(Vec3 eye, Vec3 point, Vec3 v) {
		double dx = point.x - eye.x, dy = point.y - eye.y, dz = point.z - eye.z;
		double h2 = dx * dx + dz * dz;
		if (h2 < 0.25) return new float[]{0.0F, 0.0F}; // right above / below us: yaw is undefined
		double h = Math.sqrt(h2);
		double yawRate = (dx * v.z - dz * v.x) / h2;                 // dθ/dt, θ = atan2(dz, dx)
		double hDot = (dx * v.x + dz * v.z) / h;
		double pitchRate = -(h * v.y - dy * hDot) / (h2 + dy * dy);   // dφ/dt, φ = −atan2(dy, h)
		return new float[]{(float) Math.toDegrees(yawRate), (float) Math.toDegrees(pitchRate)};
	}

	// ------------------------------------------------------------------ contact timing

	/**
	 * Smallest t ≥ 0 at which |r + v·t| = R (horizontal plane): 0 when already inside, +∞ when the distance never
	 * shrinks to R. Solves (v·v)t² + 2(r·v)t + (r·r − R²) = 0.
	 */
	static double timeToContact(double rx, double rz, double vx, double vz, double radius) {
		double c = rx * rx + rz * rz - radius * radius;
		if (c <= 0.0) return 0.0;
		double a = vx * vx + vz * vz;
		double b = 2.0 * (rx * vx + rz * vz);
		if (a < 1.0E-9 || b >= 0.0) return Double.POSITIVE_INFINITY; // not closing in
		double disc = b * b - 4.0 * a * c;
		if (disc < 0.0) return Double.POSITIVE_INFINITY;              // passes by outside the radius
		return (-b - Math.sqrt(disc)) / (2.0 * a);
	}

	/** Horizontal gap between two hitboxes whose centres are {@code centreDist} apart. */
	static double boxGap(double centreDist, double widthA, double widthB) {
		return centreDist - (widthA + widthB) * 0.5;
	}

	/** Ticks until the attack is charged to {@code wanted} (vanilla charges linearly over {@code delay} ticks). */
	static double ticksUntilCharged(float charge, float wanted, float delay) {
		if (charge >= wanted) return 0.0;
		return (wanted - charge) * Math.max(1.0F, delay);
	}

	// ------------------------------------------------------------------ spacing controller

	/** Proportional-derivative spacing controller with a dead band (no forward/back jitter at the set point). */
	static final class Spacing {
		private static final double KP = 1.0;
		private static final double KD = 4.0;   // gap rate is in blocks/tick: ×4 ≈ a 4-tick look-ahead
		private static final double DEAD = 0.12;
		private int lastSign;

		/**
		 * @param gap     current gap (blocks)
		 * @param gapRate d(gap)/dt (blocks/tick, negative = closing in)
		 * @param want    set point (blocks)
		 * @return −1 move away, 0 hold, +1 move toward
		 */
		int command(double gap, double gapRate, double want) {
			double u = KP * (gap - want) + KD * gapRate;
			// hysteresis: leaving the current command needs a clear margin
			double dead = lastSign == 0 ? DEAD : DEAD * 0.5;
			int sign = u > dead ? 1 : (u < -dead ? -1 : 0);
			lastSign = sign;
			return sign;
		}

		void reset() {
			lastSign = 0;
		}
	}

	// ------------------------------------------------------------------ threat model

	/**
	 * Smith's rule priority (higher = kill first): threat per tick ÷ (ticks to reach it + ticks to kill it).
	 *
	 * @param threatDps   damage per second the mob deals to us while alive (already distance weighted)
	 * @param mobHp       its health
	 * @param ourDps      our damage per second
	 * @param reachTicks  ticks until we can hit it
	 */
	static double killPriority(double threatDps, double mobHp, double ourDps, double reachTicks) {
		double killTicks = mobHp / Math.max(0.5, ourDps) * 20.0;
		return threatDps / Math.max(1.0, reachTicks + killTicks);
	}

	/** Distance weight of a threat: full inside ~3 blocks, falling off with the square of the extra distance. */
	static double proximityWeight(double dist, double fullUntil) {
		double over = Math.max(0.0, dist - fullUntil) / 3.0;
		return 1.0 / (1.0 + over * over);
	}

	// ------------------------------------------------------------------ creeper

	/** Ticks until a swelling creeper explodes. */
	static double fuseLeft(float swell) {
		return Math.max(0.0, (1.0 - swell) * CREEPER_FUSE);
	}

	/**
	 * Vanilla explosion damage to a fully exposed player at distance {@code d} from the blast (before armour,
	 * normal difficulty): i = 1 − d/(2P), damage = (i² + i)/2 · 7 · 2P + 1.
	 */
	static double blastDamage(double d, double power) {
		double r = 2.0 * power;
		if (d >= r) return 0.0;
		double i = 1.0 - d / r;
		return (i * i + i) * 0.5 * 7.0 * r + 1.0;
	}

	/** Armour reduction (vanilla, toughness 0): damage · (1 − clamp(armor − damage/2, armor/5, 20)/25). */
	static double afterArmor(double damage, double armor) {
		double eff = Math.max(armor / 5.0, Math.min(20.0, armor - damage / 2.0));
		return damage * (1.0 - eff / 25.0);
	}

	// ------------------------------------------------------------------ arrows

	/**
	 * Simulates an arrow (drag 0.99, gravity 0.05 per tick) against our hitbox moving with {@code selfVel}.
	 *
	 * @return ticks until it hits us, or −1 if it misses within {@code horizon} ticks; {@code out[0..1]} receives
	 *         the horizontal offset of our centre from the arrow at the moment of closest approach
	 */
	static int arrowImpact(Vec3 pos, Vec3 vel, Vec3 selfFeet, Vec3 selfVel, double halfWidth, double height,
			int horizon, double[] out) {
		double ax = pos.x, ay = pos.y, az = pos.z;
		double vx = vel.x, vy = vel.y, vz = vel.z;
		double margin = 0.25; // a little extra: our velocity estimate isn't perfect
		for (int t = 1; t <= horizon; t++) {
			double nx = ax + vx, ny = ay + vy, nz = az + vz;
			double cx = selfFeet.x + selfVel.x * t, cz = selfFeet.z + selfVel.z * t, cy = selfFeet.y;
			if (segmentHitsBox(ax, ay, az, nx, ny, nz, cx - halfWidth - margin, cy - 0.1, cz - halfWidth - margin,
					cx + halfWidth + margin, cy + height + 0.1, cz + halfWidth + margin)) {
				if (out != null) {
					out[0] = cx - (ax + nx) * 0.5;
					out[1] = cz - (az + nz) * 0.5;
				}
				return t;
			}
			ax = nx;
			ay = ny;
			az = nz;
			vx *= 0.99;
			vy = vy * 0.99 - 0.05;
			vz *= 0.99;
			if (ay < selfFeet.y - 6.0) break;
		}
		return -1;
	}

	/** Slab test: does the segment a→b cross the box? */
	static boolean segmentHitsBox(double ax, double ay, double az, double bx, double by, double bz,
			double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		double t0 = 0.0, t1 = 1.0;
		double[] o = {ax, ay, az}, d = {bx - ax, by - ay, bz - az};
		double[] lo = {minX, minY, minZ}, hi = {maxX, maxY, maxZ};
		for (int i = 0; i < 3; i++) {
			if (Math.abs(d[i]) < 1.0E-12) {
				if (o[i] < lo[i] || o[i] > hi[i]) return false;
				continue;
			}
			double inv = 1.0 / d[i];
			double ta = (lo[i] - o[i]) * inv, tb = (hi[i] - o[i]) * inv;
			if (ta > tb) {
				double tmp = ta;
				ta = tb;
				tb = tmp;
			}
			t0 = Math.max(t0, ta);
			t1 = Math.min(t1, tb);
			if (t0 > t1) return false;
		}
		return true;
	}

	// ------------------------------------------------------------------ self test (CI)

	/** Checks the formulas against known values; returns a description of the first failure or null. */
	static String selfTest() {
		// time to contact: 10 blocks away, closing at 0.5 b/t, radius 3 → 14 ticks
		double t = timeToContact(10, 0, -0.5, 0, 3);
		if (Math.abs(t - 14.0) > 1.0E-6) return "timeToContact " + t;
		if (timeToContact(10, 0, 0.5, 0, 3) != Double.POSITIVE_INFINITY) return "timeToContact moving away";
		if (timeToContact(2, 0, 0, 0, 3) != 0.0) return "timeToContact inside";
		// passing by 5 blocks to the side never comes within 3
		if (timeToContact(10, 5, -0.5, 0, 3) != Double.POSITIVE_INFINITY) return "timeToContact miss";
		// angular rate: point 4 blocks ahead (+z) moving sideways (+x) at 0.4 b/t → yaw rate −0.1 rad/t
		float[] w = angularRate(Vec3.ZERO, new Vec3(0, 0, 4), new Vec3(0.4, 0, 0));
		if (Math.abs(w[0] - Math.toDegrees(-0.1)) > 1.0E-3 || Math.abs(w[1]) > 1.0E-6) return "angularRate " + w[0] + "," + w[1];
		// blast: centre of a power-3 blast = 43, edge = 0
		if (Math.abs(blastDamage(0, 3) - 43.0) > 1.0E-6 || blastDamage(6, 3) != 0.0) return "blastDamage";
		// tracker converges to a constant velocity
		Track tr = new Track();
		for (int i = 0; i < 40; i++) tr.update(i * 0.25, 0, 0, i);
		if (Math.abs(tr.vx - 0.25) > 0.01) return "tracker vx " + tr.vx;
		// arrow fired straight at a standing target 10 blocks away hits it, one fired 3 blocks to the side doesn't
		if (arrowImpact(new Vec3(0, 1.5, -10), new Vec3(0, 0.1, 1.6), Vec3.ZERO, Vec3.ZERO, 0.3, 1.8, 20, null) < 0) return "arrow hit";
		if (arrowImpact(new Vec3(3, 1.5, -10), new Vec3(0, 0.1, 1.6), Vec3.ZERO, Vec3.ZERO, 0.3, 1.8, 20, null) >= 0) return "arrow miss";
		// spacing: far → toward, too close → away, at the set point → hold
		Spacing s = new Spacing();
		if (s.command(3.0, 0, 1.5) != 1 || s.command(0.5, 0, 1.5) != -1) return "spacing";
		s.reset();
		if (s.command(1.52, 0, 1.5) != 0) return "spacing dead band";
		return null;
	}
}
