package com.axell.voidclient.client.autopilot;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;

/**
 * The bot's "hands and eyes": movement keys it wants pressed this tick and a smoothed,
 * human-like camera rotation toward a target.
 */
final class Motor {
	boolean forward, back, left, right, jump, sneak, sprint;

	private float targetYaw;
	private float targetPitch;
	private boolean hasAim;
	private float maxStep = 14.0F;
	private int jitterTick;

	void clearKeys() {
		forward = back = left = right = jump = sneak = sprint = false;
	}

	void resetAim() {
		hasAim = false;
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

	void lookAt(ClientPlayerEntity p, Vec3d point, float maxStep) {
		Vec3d eye = p.getEyePos();
		double dx = point.x - eye.x, dy = point.y - eye.y, dz = point.z - eye.z;
		look(yawTo(dx, dz), pitchTo(dx, dy, dz), maxStep);
	}

	void look(float yaw, float pitch, float maxStep) {
		this.targetYaw = yaw;
		this.targetPitch = MathHelper.clamp(pitch, -90.0F, 90.0F);
		this.maxStep = maxStep;
		this.hasAim = true;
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

	/** Eases the camera toward the target: fast for big turns, gentle near the end, tiny hand jitter. */
	void applyRotation(ClientPlayerEntity p) {
		if (!hasAim) return;
		jitterTick++;
		float jitterY = (float) Math.sin(jitterTick * 0.21) * 0.25F;
		float jitterP = (float) Math.cos(jitterTick * 0.17) * 0.18F;

		float dy = MathHelper.wrapDegrees(targetYaw + jitterY - p.getYaw());
		float dp = (targetPitch + jitterP) - p.getPitch();
		float stepY = Math.min(maxStep, Math.abs(dy) * 0.38F + 0.6F);
		float stepP = Math.min(maxStep * 0.8F, Math.abs(dp) * 0.38F + 0.4F);
		float ny = p.getYaw() + Math.copySign(Math.min(stepY, Math.abs(dy)), dy);
		float np = p.getPitch() + Math.copySign(Math.min(stepP, Math.abs(dp)), dp);
		p.setYaw(ny);
		p.setPitch(MathHelper.clamp(np, -90.0F, 90.0F));
		p.setHeadYaw(ny);
	}

	// ------------------------------------------------------------------ movement

	/** Presses the keys that move the player along a world-space direction, relative to the current yaw. */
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
		forward = f > 0.35;
		back = f < -0.35;
		left = l > 0.35;
		right = l < -0.35;
	}
}
