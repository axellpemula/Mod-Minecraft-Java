package com.axell.voidclient.client;

import com.axell.voidclient.client.compat.ClientCompat;
import java.util.Locale;

import com.axell.voidclient.client.compat.GuiCompat;
import com.axell.voidclient.client.gui.CrimsonTheme;
import com.axell.voidclient.client.gui.GuiVectorRenderer;
import com.axell.voidclient.feature.CombatAimFeature;
import com.axell.voidclient.network.VoidNetworking;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class CombatAimClientController {
	private static long lastRenderNs = 0L;
	private static CombatAimFeature.AimTargetResult currentLockedTarget = null;

	private CombatAimClientController() {
	}

	public static void reset() {
		lastRenderNs = 0L;
		currentLockedTarget = null;
	}

	/**
	 * Runs once per rendered world frame for ultra-smooth FPS-matched Aimbot tracking & target lock preview.
	 */
	public static void onBeforeWorldRender(DeltaTracker tickCounter) {
		long nowNs = System.nanoTime();
		double dtSec = (lastRenderNs == 0L) ? (1.0 / 60.0) : ((nowNs - lastRenderNs) * 1.0e-9);
		lastRenderNs = nowNs;
		dtSec = Mth.clamp(dtSec, 0.0005, 0.1);

		Minecraft mc = Minecraft.getInstance();
		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		if (!s.serverModSynced || ReturnByDeathClientController.isActive()
				|| mc.player == null || mc.level == null || !mc.player.isAlive() || mc.screen != null) {
			currentLockedTarget = null;
			return;
		}
		if (!s.aimbotEnabled && !s.aimSilentEnabled) {
			currentLockedTarget = null;
			return;
		}

		float tickDelta = tickCounter.getGameTimeDeltaPartialTick(false);
		CombatAimFeature.AimConfig cfg = s.toAimConfig();
		double range = CombatAimFeature.getEffectiveRange(mc.player, cfg);
		CombatAimFeature.AimTargetResult best = CombatAimFeature.findBestTarget(mc.player, cfg, range, tickDelta);
		currentLockedTarget = best;

		if (!s.aimbotEnabled || best == null) {
			return;
		}

		Vec3 eyePos = mc.player.getEyePosition(tickDelta);
		Vec3 targetPt = best.aimPoint();
		if (CombatAimFeature.isRangedWeaponHeld(mc.player)) {
			double speed = (mc.player.getMainHandItem().getItem() instanceof TridentItem) ? 2.5 : 3.0;
			targetPt = CombatAimFeature.solveBallisticAimPoint(eyePos, best.entity(), targetPt, speed, 0.05);
		}

		float[] desired = CombatAimFeature.directionToYawPitch(eyePos, targetPt);
		float curYaw = mc.player.getYRot();
		float curPitch = mc.player.getXRot();
		float dYaw = Mth.wrapDegrees(desired[0] - curYaw);
		float dPitch = desired[1] - curPitch;

		float alpha;
		if (s.aimSmoothSpeed >= 98) {
			alpha = 1.0F;
		} else {
			double norm = s.aimSmoothSpeed / 100.0;
			double rate = 2.2 + (norm * norm) * 44.0;
			alpha = (float) Mth.clamp(1.0 - Math.exp(-rate * dtSec), 0.0, 1.0);
		}

		float nextYaw = curYaw + dYaw * alpha;
		float nextPitch = Mth.clamp(curPitch + dPitch * alpha, -90.0F, 90.0F);
		mc.player.setYRot(nextYaw);
		mc.player.setXRot(nextPitch);
		mc.player.yRotO = nextYaw;
		mc.player.xRotO = nextPitch;
	}

	/**
	 * Intercepts left-click attacks on the client when Aim Silent or Mob Protection is active.
	 * Returns Boolean.TRUE / Boolean.FALSE if handled, or null to fall through to vanilla doAttack().
	 */
	public static Boolean handleClientDoAttack(Minecraft mc) {
		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		LocalPlayer player = mc.player;
		if (!s.serverModSynced || ReturnByDeathClientController.isActive()
				|| player == null || mc.level == null || !player.isAlive() || player.isSpectator()) {
			return null;
		}
		if (!s.aimSilentEnabled && !s.aimbotEnabled) {
			return null;
		}

		CombatAimFeature.AimConfig cfg = s.toAimConfig();
		if (!CombatAimFeature.isHoldingCombatWeapon(player, cfg.aimWeaponOnly())) {
			return null;
		}

		HitResult hit = mc.hitResult;
		if (hit instanceof EntityHitResult ehr && ehr.getEntity() instanceof LivingEntity hitLiv) {
			if (CombatAimFeature.isAllowedTarget(player, hitLiv, cfg)) {
				// Vanilla crosshair is already directly on a valid target — let vanilla attack proceed!
				return null;
			}
			// Crosshair is on a PROTECTED / EXCLUDED mob (e.g. Pet Wolf, Villager, Blacklisted Mob)!
			if (s.aimSilentEnabled) {
				CombatAimFeature.AimTargetResult alt = CombatAimFeature.findBestTarget(player, cfg, cfg.aimMaxReach(), 1.0F);
				if (alt != null) {
					dispatchSilentMeleeHit(player, alt.entity());
					return Boolean.TRUE;
				}
			}
			// Shield the protected mob from accidental swing!
			player.swing(InteractionHand.MAIN_HAND);
			return Boolean.FALSE;
		}

		if (!s.aimSilentEnabled) {
			return null;
		}

		// Silent Aim: even when aiming at empty air or beside a mob, hit the best valid target inside the FOV Circle!
		CombatAimFeature.AimTargetResult best = CombatAimFeature.findBestTarget(player, cfg, cfg.aimMaxReach(), 1.0F);
		if (best != null) {
			dispatchSilentMeleeHit(player, best.entity());
			return Boolean.TRUE;
		}
		return null;
	}

	private static void dispatchSilentMeleeHit(LocalPlayer player, LivingEntity target) {
		if (ClientPlayNetworking.canSend(VoidNetworking.ActionC2SPayload.ID)) {
			JsonObject o = new JsonObject();
			o.addProperty("targetId", target.getId());
			ClientPlayNetworking.send(new VoidNetworking.ActionC2SPayload("silent_melee_hit", o.toString()));
		}
		ClientCompat.resetAttackTicker(player);
		player.swing(InteractionHand.MAIN_HAND);
	}

	/**
	 * Renders the HUD FOV Circle and Target Lock Reticle when Aimbot or Silent Aim is active.
	 */
	public static void renderAimHud(GuiGraphics ctx, DeltaTracker tickCounter) {
		Minecraft mc = Minecraft.getInstance();
		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		if (!s.serverModSynced || ReturnByDeathClientController.isActive()) {
			return;
		}
		if (mc.player == null || mc.level == null || mc.options.hideGui || mc.screen != null) {
			return;
		}
		if ((!s.aimbotEnabled && !s.aimSilentEnabled) || !s.aimShowFovCircle) {
			return;
		}
		if (!CombatAimFeature.isHoldingCombatWeapon(mc.player, s.aimWeaponOnly)) {
			return;
		}

		int sw = ctx.guiWidth();
		int sh = ctx.guiHeight();
		float cx = sw * 0.5F;
		float cy = sh * 0.5F;

		double baseFov = mc.options.fov().get();
		float fovMult = mc.player.getFieldOfViewModifier(
				mc.options.getCameraType().isFirstPerson(),
				mc.options.fovEffectScale().get().floatValue()
		);
		double effVertFovDeg = Mth.clamp(baseFov * fovMult, 15.0, 150.0);
		double focal = (sh * 0.5) / Math.tan(Math.toRadians(effVertFovDeg * 0.5));
		double coneDeg = Math.min(82.0, s.aimFovDegrees);
		float radiusPx = (float) Math.min(Math.max(sw, sh) * 0.70, focal * Math.tan(Math.toRadians(coneDeg)));

		CombatAimFeature.AimTargetResult locked = currentLockedTarget;
		boolean hasLock = (locked != null && locked.entity().isAlive());

		int ringCol = hasLock
				? CrimsonTheme.withAlpha(CrimsonTheme.EMERALD, 185)
				: CrimsonTheme.withAlpha(CrimsonTheme.CRIMSON_BRIGHT, 110);
		int glowCol = hasLock
				? CrimsonTheme.withAlpha(CrimsonTheme.EMERALD, 36)
				: CrimsonTheme.withAlpha(CrimsonTheme.CRIMSON_BRIGHT, 22);

		drawSmoothRing(ctx, cx, cy, radiusPx, 2.6F, glowCol, 72);
		drawSmoothRing(ctx, cx, cy, radiusPx, 1.05F, ringCol, 72);

		if (hasLock) {
			// Project 3D locked target point onto screen inside the FOV circle
			Camera cam = mc.gameRenderer.getMainCamera();
			Vec3 camPos = ClientCompat.camPos(cam);
			Vec3 forward = Vec3.directionFromRotation(ClientCompat.camPitch(cam), ClientCompat.camYaw(cam)).normalize();
			Vec3 worldUp = new Vec3(0.0, 1.0, 0.0);
			Vec3 right = forward.cross(worldUp);
			if (right.lengthSqr() < 1e-6) {
				right = new Vec3(1.0, 0.0, 0.0);
			} else {
				right = right.normalize();
			}
			Vec3 up = right.cross(forward).normalize();

			Vec3 rel = locked.aimPoint().subtract(camPos);
			double zCam = rel.dot(forward);
			if (zCam > 0.05) {
				double xCam = rel.dot(right);
				double yCam = rel.dot(up);
				float tx = cx + (float) ((xCam / zCam) * focal);
				float ty = cy - (float) ((yCam / zCam) * focal);
				drawTargetBracket(ctx, tx, ty, 5.5F, CrimsonTheme.withAlpha(CrimsonTheme.EMERALD, 230));
			}

			String modeTag = (s.aimbotEnabled && s.aimSilentEnabled) ? "LOCK+SILENT"
					: (s.aimSilentEnabled ? "SILENT" : "LOCK");
			String label = String.format(Locale.US, "🎯 %s · %s (%.1fm)",
					modeTag, locked.entity().getName().getString(), locked.distance());
			GuiCompat.push(ctx);
			float labelScale = 0.78F;
			int lw = Math.round(mc.font.width(label) * labelScale);
			float lx = cx - lw * 0.5F;
			float ly = Math.min(sh - 36.0F, cy + radiusPx + 6.0F);
			GuiCompat.translate(ctx, lx, ly);
			GuiCompat.scale(ctx, labelScale, labelScale);
			ctx.drawString(mc.font, label, 0, 0, CrimsonTheme.EMERALD);
			GuiCompat.pop(ctx);
		}
	}

	private static void drawTargetBracket(GuiGraphics ctx, float x, float y, float halfSize, int color) {
		int x1 = Math.round(x - halfSize);
		int y1 = Math.round(y - halfSize);
		int x2 = Math.round(x + halfSize);
		int y2 = Math.round(y + halfSize);
		int arm = 3;
		// Top-left
		ctx.fill(x1, y1, x1 + arm, y1 + 1, color);
		ctx.fill(x1, y1, x1 + 1, y1 + arm, color);
		// Top-right
		ctx.fill(x2 - arm, y1, x2, y1 + 1, color);
		ctx.fill(x2 - 1, y1, x2, y1 + arm, color);
		// Bottom-left
		ctx.fill(x1, y2 - 1, x1 + arm, y2, color);
		ctx.fill(x1, y2 - arm, x1 + 1, y2, color);
		// Bottom-right
		ctx.fill(x2 - arm, y2 - 1, x2, y2, color);
		ctx.fill(x2 - 1, y2 - arm, x2, y2, color);
		// Center pinpoint dot
		ctx.fill(Math.round(x) - 1, Math.round(y) - 1, Math.round(x) + 1, Math.round(y) + 1, color);
	}

	private static void drawSmoothRing(GuiGraphics ctx, float cx, float cy, float radius, float thickness, int argb, int segments) {
		if (radius < 2.0F || ((argb >>> 24) & 0xFF) == 0) return;
		float innerR = Math.max(0.5F, radius - thickness * 0.5F);
		float outerR = radius + thickness * 0.5F;
		GuiVectorRenderer.drawAnnulusRing(ctx, false, cx, cy, innerR, outerR, segments, argb, argb);
	}
}
