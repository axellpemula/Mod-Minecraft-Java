package com.axell.voidclient.client.autopilot;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;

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

	void clearKeys() {
		forward = back = left = right = jump = sneak = sprint = false;
	}

	void resetAim() {
		hasAim = false;
		yawVel = 0.0F;
		pitchVel = 0.0F;
	}

	PlayerInput toPlayerInput() {
		return new PlayerInput(forward, back, left, right, jump, sneak, sprint);
	}

	Vec2f movementVector() {
		float f = (forward ? 1.0F : 0.0F) - (back ? 1.0F : 0.0F);
		float s = (left ? 1.0F : 0.0F) - (right ? 1.0F : 0.0F);
		Vec2f v = new Vec2f(s, f);
		return v.lengthSquared() > 0.0F ? v.normalize() : Vec2f.ZERO;
	}

	// ------------------------------------------------------------------ aiming

	static float yawTo(double dx, double dz) {
		return (float) (MathHelper.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
	}

	static float pitchTo(double dx, double dy, double dz) {
		double h = Math.sqrt(dx * dx + dz * dz);
		return (float) -(MathHelper.atan2(dy, h) * (180.0 / Math.PI));
	}

	/**
	 * Look at a point. When the point is (almost) straight above/below us the yaw is meaningless
	 * and would spin wildly, so the current heading is kept and only the pitch changes.
	 */
	void lookAt(ClientPlayerEntity p, Vec3d point, float speed) {
		Vec3d eye = p.getEyePos();
		double dx = point.x - eye.x, dy = point.y - eye.y, dz = point.z - eye.z;
		double h = Math.sqrt(dx * dx + dz * dz);
		float yaw = h < 0.45 ? (hasAim ? targetYaw : p.getYaw()) : yawTo(dx, dz);
		look(yaw, pitchTo(dx, dy, dz), speed);
	}

	void look(float yaw, float pitch, float speed) {
		this.targetYaw = yaw;
		this.targetPitch = MathHelper.clamp(pitch, -90.0F, 90.0F);
		this.speedHint = speed;
		this.urgent = false;
		this.hasAim = true;
	}

	/** Emergency flick (MLG water bucket): fast, but still eased. */
	void lookUrgent(float yaw, float pitch) {
		look(yaw, pitch, 60.0F);
		this.urgent = true;
	}

	/** Remaining angle (degrees) between where we look and where we want to look. */
	float aimError(ClientPlayerEntity p) {
		if (!hasAim) return 0.0F;
		float dy = Math.abs(MathHelper.wrapDegrees(targetYaw - p.getYaw()));
		float dp = Math.abs(targetPitch - p.getPitch());
		return Math.max(dy, dp);
	}

	float yawError(ClientPlayerEntity p) {
		if (!hasAim) return 0.0F;
		return Math.abs(MathHelper.wrapDegrees(targetYaw - p.getYaw()));
	}

	/** One tick of mouse movement toward the target. */
	void applyRotation(ClientPlayerEntity p) {
		if (!hasAim) {
			yawVel *= 0.5F;
			pitchVel *= 0.5F;
			return;
		}
		// speed hint 4..30 from callers → top speed 2..9 deg/tick (40..180°/s), like a calm hand
		float cap = urgent ? 32.0F : MathHelper.clamp(speedHint * 0.4F, 2.0F, 9.0F);
		float accel = urgent ? 9.0F : Math.max(0.9F, cap * 0.24F);

		float errY = MathHelper.wrapDegrees(targetYaw - p.getYaw());
		float errP = targetPitch - p.getPitch();
		yawVel = axis(errY, yawVel, cap, accel);
		pitchVel = axis(errP, pitchVel, cap * 0.75F, accel * 0.8F);
		if (yawVel == 0.0F && pitchVel == 0.0F) return;

		float ny = p.getYaw() + yawVel;
		float np = MathHelper.clamp(p.getPitch() + pitchVel, -90.0F, 90.0F);
		p.setYaw(ny);
		p.setPitch(np);
		p.setHeadYaw(ny);
	}

	/** Velocity for one axis: accelerate, cruise, brake just in time (v² = 2·a·d), rest when close. */
	private static float axis(float err, float vel, float cap, float accel) {
		float abs = Math.abs(err);
		if (abs < 0.6F && Math.abs(vel) < 1.2F) {
			return 0.0F; // close enough — a resting hand doesn't wobble
		}
		float desired = Math.signum(err) * Math.min(cap, (float) Math.sqrt(2.0F * accel * abs));
		boolean braking = Math.abs(desired) < Math.abs(vel) || Math.signum(desired) != Math.signum(vel);
		float maxDv = braking ? accel * 1.6F : accel;
		vel += MathHelper.clamp(desired - vel, -maxDv, maxDv);
		if (Math.signum(vel) == Math.signum(err) && Math.abs(vel) > abs) vel = err; // never overshoot
		return vel;
	}

	// ------------------------------------------------------------------ movement

	/** Presses the WASD combination that moves the player along a world-space direction. */
	void moveWorld(ClientPlayerEntity p, double vx, double vz) {
		double len = Math.sqrt(vx * vx + vz * vz);
		if (len < 1.0E-4) return;
		vx /= len;
		vz /= len;
		double yaw = Math.toRadians(p.getYaw());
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
