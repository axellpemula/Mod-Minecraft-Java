package com.axell.voidclient.client.autopilot;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * The bot's "hands and eyes": movement keys it wants pressed this tick and a human-like mouse.
 *
 * <p>The camera behaves like a hand on a mouse: it accelerates into a turn, has a top speed,
 * brakes smoothly before the target (no overshoot) and simply rests when it is close enough
 * (no constant micro-jitter). Vanilla interpolates the rotation between ticks, so this looks
 * smooth at any frame rate.
 */
final class Motor {
	boolean forward, back, left, right, jump, sneak, sprint;

	private float targetYaw;
	private float targetPitch;
	private boolean hasAim;
	private float speedHint = 14.0F;
	private boolean urgent;
	private float yawVel, pitchVel;
	/** Angular velocity of the aim point itself (deg/tick): the camera moves with it, feedback only fixes the error. */
	private float ffYaw, ffPitch;
	/** Angular acceleration (deg/tick²) per axis for the jerk-limited profile, and whether that profile is used. */
	private float yawAcc, pitchAcc;
	private boolean smooth;

	void clearKeys() {
		forward = back = left = right = jump = sneak = sprint = false;
	}

	void resetAim() {
		hasAim = false;
		yawVel = 0.0F;
		pitchVel = 0.0F;
		yawAcc = 0.0F;
		pitchAcc = 0.0F;
	}

	Input toPlayerInput() {
		return new Input(forward, back, left, right, jump, sneak, sprint);
	}

	Vec2 movementVector() {
		float f = (forward ? 1.0F : 0.0F) - (back ? 1.0F : 0.0F);
		float s = (left ? 1.0F : 0.0F) - (right ? 1.0F : 0.0F);
		Vec2 v = new Vec2(s, f);
		return v.lengthSquared() > 0.0F ? v.normalized() : Vec2.ZERO;
	}

	// ------------------------------------------------------------------ aiming

	static float yawTo(double dx, double dz) {
		return (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
	}

	static float pitchTo(double dx, double dy, double dz) {
		double h = Math.sqrt(dx * dx + dz * dz);
		return (float) -(Mth.atan2(dy, h) * (180.0 / Math.PI));
	}

	/**
	 * Look at a point. When the point is (almost) straight above/below us the yaw is meaningless
	 * and would spin wildly, so the current heading is kept and only the pitch changes.
	 */
	void lookAt(LocalPlayer p, Vec3 point, float speed) {
		Vec3 eye = p.getEyePosition();
		double dx = point.x - eye.x, dy = point.y - eye.y, dz = point.z - eye.z;
		double h = Math.sqrt(dx * dx + dz * dz);
		float yaw = h < 0.45 ? (hasAim ? targetYaw : p.getYRot()) : yawTo(dx, dz);
		look(yaw, pitchTo(dx, dy, dz), speed);
	}

	void look(float yaw, float pitch, float speed) {
		this.ffYaw = 0.0F;
		this.ffPitch = 0.0F;
		this.targetYaw = yaw;
		this.targetPitch = Mth.clamp(pitch, -90.0F, 90.0F);
		this.speedHint = speed;
		this.urgent = false;
		this.hasAim = true;
		this.smooth = true;
	}

	/**
	 * Look at a point that moves: {@code yawRate}/{@code pitchRate} (deg/tick) is how fast the direction to it
	 * turns (see {@link CombatMath#angularRate}). Feed-forward + feedback: the camera turns at the point's own
	 * rate and the eased controller only removes the remaining error, so a strafing mob stays under the crosshair
	 * instead of always being a few degrees behind.
	 */
	void lookAtTracking(LocalPlayer p, Vec3 point, float yawRate, float pitchRate, float speed) {
		lookAt(p, point, speed);
		this.smooth = false; // tracking a mob: responsiveness first
		this.ffYaw = Mth.clamp(yawRate, -25.0F, 25.0F);
		this.ffPitch = Mth.clamp(pitchRate, -15.0F, 15.0F);
	}

	/** Emergency flick (MLG water bucket): fast, but still eased. */
	void lookUrgent(float yaw, float pitch) {
		look(yaw, pitch, 60.0F);
		this.urgent = true;
		this.smooth = false;
	}

	/** Remaining angle (degrees) between where we look and where we want to look. */
	float aimError(LocalPlayer p) {
		if (!hasAim) return 0.0F;
		float dy = Math.abs(Mth.wrapDegrees(targetYaw - p.getYRot()));
		float dp = Math.abs(targetPitch - p.getXRot());
		return Math.max(dy, dp);
	}

	float yawError(LocalPlayer p) {
		if (!hasAim) return 0.0F;
		return Math.abs(Mth.wrapDegrees(targetYaw - p.getYRot()));
	}

	/** One tick of mouse movement toward the target. */
	void applyRotation(LocalPlayer p) {
		if (!hasAim) {
			yawVel *= 0.5F;
			pitchVel *= 0.5F;
			return;
		}
		// speed hint 4..30 from callers → top speed 2..9 deg/tick (40..180°/s), like a calm hand
		float cap = urgent ? 32.0F : Mth.clamp(speedHint * 0.4F, 2.0F, 9.0F);
		float accel = urgent ? 9.0F : Math.max(0.9F, cap * 0.24F);

		float errY = Mth.wrapDegrees(targetYaw - p.getYRot());
		float errP = targetPitch - p.getXRot();
		if (smooth) {
			float[] y = smoothAxis(errY, yawVel, yawAcc, cap, accel);
			float[] q = smoothAxis(errP, pitchVel, pitchAcc, cap * 0.75F, accel * 0.8F);
			yawVel = y[0];
			yawAcc = y[1];
			pitchVel = q[0];
			pitchAcc = q[1];
		} else {
			yawAcc = 0.0F;
			pitchAcc = 0.0F;
			yawVel = axis(errY, yawVel, cap, accel, ffYaw);
			pitchVel = axis(errP, pitchVel, cap * 0.75F, accel * 0.8F, ffPitch);
		}
		if (yawVel == 0.0F && pitchVel == 0.0F) return;

		float ny = p.getYRot() + yawVel;
		float np = Mth.clamp(p.getXRot() + pitchVel, -90.0F, 90.0F);
		p.setYRot(ny);
		p.setXRot(np);
		p.setYHeadRot(ny);
	}

	/**
	 * Velocity for one axis: accelerate, cruise, brake just in time (v² = 2·a·d), rest when close. {@code ff} is
	 * the target's own angular velocity; the profile runs in the target's frame (relative velocity) and ff is added
	 * back, so tracking a moving target has no steady-state lag and still never overshoots it.
	 */
	private static float axis(float err, float vel, float cap, float accel, float ff) {
		float abs = Math.abs(err);
		if (abs < 0.6F && Math.abs(vel - ff) < 1.2F && Math.abs(ff) < 0.3F) {
			return 0.0F; // close enough — a resting hand doesn't wobble
		}
		float rel = vel - ff;
		float desired = abs < 0.6F ? 0.0F : Math.signum(err) * Math.min(cap, (float) Math.sqrt(2.0F * accel * abs));
		boolean braking = Math.abs(desired) < Math.abs(rel) || Math.signum(desired) != Math.signum(rel);
		float maxDv = braking ? accel * 1.6F : accel;
		rel += Mth.clamp(desired - rel, -maxDv, maxDv);
		if (Math.signum(rel) == Math.signum(err) && Math.abs(rel) > abs) rel = err; // never overshoot
		return rel + ff;
	}

	/**
	 * Jerk-limited (S-curve) version of {@link #axis}: the acceleration itself ramps up and down by at most
	 * {@code jerk} per tick, the way a hand starts and stops a mouse (minimum-jerk movement), instead of jumping from
	 * rest to full acceleration in one tick. The braking curve accounts for the ramp so it still never overshoots:
	 * stopping from speed v takes v²/(2a) + v·a/(2j), so the allowed speed at distance d solves
	 * v²/(2a) + v·a/(2j) = d. Compared with the plain profile: about half the peak jerk, ≤ 2 ticks slower.
	 *
	 * @return {velocity, acceleration}
	 */
	static float[] smoothAxis(float err, float vel, float acc, float cap, float accel) {
		float abs = Math.abs(err);
		if (abs < 0.6F && Math.abs(vel) < 1.2F) return new float[]{0.0F, 0.0F}; // resting hand
		float jerk = Math.max(0.5F, accel * 0.5F);
		float desired = 0.0F;
		if (abs >= 0.6F) {
			// braking curve with margin (0.6·a, braking jerk 1.6·j) and the distance still covered while a
			// positive acceleration flips (~3 ticks); tuned offline: no overshoot / reversal for 2°..150° turns
			double ab = accel * 0.6;
			double b = ab / (2.0 * jerk * 1.6);
			double d = Math.max(0.0, abs - Math.max(0.0, acc * Math.signum(err)) * 3.0);
			double vAllowed = ab * (-b + Math.sqrt(b * b + 2.0 * d / ab));
			desired = Math.signum(err) * (float) Math.min(cap, vAllowed);
		}
		boolean braking = Math.abs(desired) < Math.abs(vel) || Math.signum(desired) != Math.signum(vel);
		float maxA = braking ? accel * 1.6F : accel;
		float wantAcc = Mth.clamp(desired - vel, -maxA, maxA);
		acc += Mth.clamp(wantAcc - acc, -jerk * (braking ? 1.6F : 1.0F), jerk * (braking ? 1.6F : 1.0F));
		vel += acc;
		if (Math.signum(vel) == Math.signum(err) && Math.abs(vel) > abs) { // never overshoot
			vel = err;
			acc = 0.0F;
		}
		return new float[]{vel, acc};
	}

	// ------------------------------------------------------------------ movement

	/** Presses the WASD combination that moves the player along a world-space direction. */
	void moveWorld(LocalPlayer p, double vx, double vz) {
		double len = Math.sqrt(vx * vx + vz * vz);
		if (len < 1.0E-4) return;
		vx /= len;
		vz /= len;
		double yaw = Math.toRadians(p.getYRot());
		double fx = -Math.sin(yaw), fz = Math.cos(yaw);   // forward
		double lx = Math.cos(yaw), lz = Math.sin(yaw);    // left
		double f = vx * fx + vz * fz;
		double l = vx * lx + vz * lz;
		forward = f > 0.38;
		back = f < -0.38;
		left = l > 0.38;
		right = l < -0.38;
	}
}
