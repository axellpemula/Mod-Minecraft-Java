package com.axell.hardcoretools.client.render;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3fc;

import com.axell.hardcoretools.HardcoreToolsMod;
import com.axell.hardcoretools.client.ClientStateSnapshot;
import com.axell.hardcoretools.client.HardcoreToolsClient;
import com.axell.hardcoretools.client.ReturnByDeathClientController;
import com.axell.hardcoretools.client.SystemQuestClientController;
import com.axell.hardcoretools.feature.SystemQuestFeature;
import com.axell.hardcoretools.network.HardcoreNetworking;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.command.RenderCommandQueue;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.render.state.WorldRenderState;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.Window;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/**
 * Client-only 3D World-Space Hologram Renderer for the Manhwa Hunter System.
 * <p>
 * Renders floating translucent Cyan-Blue hologram panels directly in 3D world space
 * ~1.5 blocks in front of the local player's character (visible ONLY to the local player,
 * in both First-Person and {@code F5} Third-Person views), with full 3D perspective,
 * levitation bob, spring-lag tracking, and exact 3D mouse-raycast button interaction.
 */
public final class SystemHologramWorldRenderer {
	private static final Identifier HOLO_WHITE_TEX =
			Identifier.of(HardcoreToolsMod.MOD_ID, "textures/gui/holo_white.png");
	private static final Identifier SYSTEM_ICON_TEX =
			Identifier.of(HardcoreToolsMod.MOD_ID, "textures/gui/icons/system_quest.png");

	private static final int FULLBRIGHT = LightmapTextureManager.MAX_LIGHT_COORDINATE;

	// Virtual hologram dimensions & world scale
	private static final int WIN_W_MAIN = 436;
	private static final int WIN_H_MAIN = 276;
	private static final int WIN_W_AWAKEN = 336;
	private static final int WIN_H_AWAKEN = 198;
	private static final double BASE_WIN_DIST = 1.56D;
	private static final float BASE_WIN_PIXEL_SCALE = 0.00412F;

	private static final double BASE_BANNER_DIST = 1.48D;
	private static final float BASE_BANNER_PIXEL_SCALE = 0.00405F;

	private static final double BASE_PIN_DIST = 1.44D;
	private static final float BASE_PIN_PIXEL_SCALE = 0.00345F;

	private record HitZone(float x, float y, float w, float h, Runnable action) {
		boolean contains(float px, float py) {
			return px >= x && px <= x + w && py >= y && py <= y + h;
		}
	}

	private record QuadCmd(
			float x0, float y0, float x1, float y1, float z,
			int cTopLeft, int cBottomLeft, int cBottomRight, int cTopRight,
			float u0, float v0, float u1, float v1
	) {
	}

	private record TextCmd(float x, float y, float pixelW, OrderedText text, int color, boolean dropShadow) {
	}

	private static final List<HitZone> ACTIVE_HIT_ZONES = new ArrayList<>();
	private static float hoverUiX = -9999.0F;
	private static float hoverUiY = -9999.0F;
	private static boolean cursorHitsPanel = false;

	private static float lastRenderedFovDeg = 70.0F;
	private static float lastTickDelta = 1.0F;
	private static long lastFrameNs = 0L;

	// Spring-smoothed orientation for floating notification banners & pin badge
	private static boolean bannerPoseInit = false;
	private static float smoothBannerYaw = 0.0F;
	private static float smoothBannerPitch = 0.0F;

	private SystemHologramWorldRenderer() {
	}

	public static void setLastRenderedFov(float fovDeg, float tickDelta) {
		if (Float.isFinite(fovDeg) && fovDeg > 5.0F) {
			lastRenderedFovDeg = fovDeg;
		}
		lastTickDelta = MathHelper.clamp(tickDelta, 0.0F, 1.0F);
	}

	public static boolean isCursorOnPanel() {
		return cursorHitsPanel;
	}

	public static boolean handleMouseClick(int button) {
		if (button != 0 || !SystemQuestClientController.isWindowOpen() || !cursorHitsPanel) {
			return false;
		}
		for (int i = ACTIVE_HIT_ZONES.size() - 1; i >= 0; i--) {
			HitZone z = ACTIVE_HIT_ZONES.get(i);
			if (z.contains(hoverUiX, hoverUiY)) {
				z.action().run();
				return true;
			}
		}
		return false;
	}

	public static boolean handleMouseScroll(double verticalAmount) {
		if (!SystemQuestClientController.isWindowOpen() || Math.abs(verticalAmount) < 0.01D) {
			return false;
		}
		int step = verticalAmount > 0 ? -1 : 1;
		int tab = SystemQuestClientController.getActiveTab();
		if (tab == 1) {
			SystemQuestClientController.setQuestScrollRow(
					MathHelper.clamp(SystemQuestClientController.getQuestScrollRow() + step, 0, 3)
			);
			return true;
		} else if (tab == 2) {
			int maxShadowRow = Math.max(0, ClientStateSnapshot.INSTANCE.shadowArmy.size() - 3);
			SystemQuestClientController.setShadowScrollRow(
					MathHelper.clamp(SystemQuestClientController.getShadowScrollRow() + step, 0, maxShadowRow)
			);
			return true;
		} else if (tab == 3) {
			int maxTitleRow = Math.max(0, SystemQuestFeature.TITLE_DEFS.size() - 2);
			SystemQuestClientController.setTitleScrollRow(
					MathHelper.clamp(SystemQuestClientController.getTitleScrollRow() + step, 0, maxTitleRow)
			);
			return true;
		} else if (tab == 4) {
			int maxStoreRow = Math.max(0, ((SystemQuestFeature.SHOP_ITEMS.size() + 1) / 2) - 3);
			SystemQuestClientController.setStoreScrollRow(
					MathHelper.clamp(SystemQuestClientController.getStoreScrollRow() + step, 0, maxStoreRow)
			);
			return true;
		}
		return false;
	}

	// =========================================================================
	// Main World-Space Entry Hook (called at TAIL of WorldRenderer#pushEntityRenders)
	// =========================================================================

	public static void renderWorldHolograms(
			MatrixStack matrices,
			WorldRenderState renderStates,
			OrderedRenderCommandQueue queue
	) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.player == null || client.world == null || renderStates == null) {
			ACTIVE_HIT_ZONES.clear();
			cursorHitsPanel = false;
			return;
		}
		ClientStateSnapshot snap = ClientStateSnapshot.INSTANCE;
		if (!snap.systemMasterEnabled || client.options.hudHidden || ReturnByDeathClientController.isActive()) {
			ACTIVE_HIT_ZONES.clear();
			cursorHitsPanel = false;
			return;
		}

		CameraRenderState camState = renderStates.cameraRenderState;
		if (camState == null || camState.pos == null) {
			return;
		}

		long nowNs = System.nanoTime();
		float dt = lastFrameNs == 0L ? 0.016F : MathHelper.clamp((nowNs - lastFrameNs) / 1_000_000_000.0F, 0.001F, 0.08F);
		lastFrameNs = nowNs;
		double nowSec = (System.currentTimeMillis() % 1_000_000L) / 1000.0D;

		Vec3d camPos = camState.pos;
		Vec3d eyePos = client.player.getCameraPosVec(lastTickDelta);
		float playerYaw = client.player.getYaw(lastTickDelta);
		float playerPitch = client.player.getPitch(lastTickDelta);

		// Smooth spring orientation for floating banners & pin badge
		if (!bannerPoseInit) {
			smoothBannerYaw = playerYaw;
			smoothBannerPitch = playerPitch;
			bannerPoseInit = true;
		} else {
			float yawLerp = 1.0F - (float) Math.exp(-dt * 8.5F);
			float pitchLerp = 1.0F - (float) Math.exp(-dt * 8.5F);
			smoothBannerYaw = lerpAngleDeg(smoothBannerYaw, playerYaw, yawLerp);
			smoothBannerPitch = MathHelper.lerp(pitchLerp, smoothBannerPitch, playerPitch);
		}

		float winOpenFactor = SystemQuestClientController.getWindowOpenFactor();

		// 1. 3D Interactive [J] Floating System Hologram Window
		if (winOpenFactor > 0.005F) {
			render3DInteractiveWindow(client, matrices, queue, camPos, eyePos, playerYaw, dt, nowSec, winOpenFactor);
		} else {
			ACTIVE_HIT_ZONES.clear();
			cursorHitsPanel = false;
		}

		// 2. 3D Floating Notification Popup Banner (above-center in front of character)
		SystemQuestClientController.BannerRenderSnapshot banner = SystemQuestClientController.getActiveBannerSnapshot();
		if (banner != null) {
			// When the main [J] window is open, lift the notification banner slightly above it so they never collide
			double extraLift = winOpenFactor > 0.1F ? 0.44D : 0.21D;
			render3DFloatingBanner(client, matrices, queue, camPos, eyePos, smoothBannerYaw, smoothBannerPitch, nowSec, extraLift, banner);
		}

		// 3. Optional 3D Mini Pinned Quest Hologram Tag (upper-right periphery when [J] is closed)
		if (winOpenFactor <= 0.01F && snap.systemAwakened && snap.systemEnabled && snap.systemPinHud && client.currentScreen == null) {
			render3DPinnedBadge(client, matrices, queue, camPos, eyePos, smoothBannerYaw, smoothBannerPitch, nowSec, snap);
		}

		// 4. World-Space 3D « ARISE » Floating Soul Prompts & Abyssal Shadow Soldier Auras!
		if (snap.systemAwakened && snap.systemEnabled) {
			render3DAriseSouls(client, matrices, queue, camPos, nowSec, snap);
			renderShadowArmyAuras(client, matrices, queue, camPos, nowSec, snap);
		}
	}

	private static void render3DAriseSouls(
			MinecraftClient client,
			MatrixStack matrices,
			OrderedRenderCommandQueue queue,
			Vec3d camPos,
			double nowSec,
			ClientStateSnapshot snap
	) {
		if (snap.ariseSouls.isEmpty() || client.player == null) return;
		long elapsedSec = Math.max(0L, (System.currentTimeMillis() - snap.systemSyncTimestampMs) / 1000L);
		String ariseKey = HardcoreToolsClient.getKeyLabel(HardcoreToolsClient.shadowAriseKey, "Z");
		Vec3d playerPos = client.player.getLerpedPos(lastTickDelta);
		TextRenderer tr = client.textRenderer;

		for (ClientStateSnapshot.AriseSoulItem soul : snap.ariseSouls) {
			int liveSecs = soul.secsLeft - (int) elapsedSec;
			if (liveSecs <= 0) continue;
			Vec3d soulBase = new Vec3d(soul.x, soul.y, soul.z);
			double distSq = playerPos.squaredDistanceTo(soulBase);
			if (distSq > 32.0D * 32.0D) continue;

			boolean inRange = distSq <= 10.5D * 10.5D;
			int accent = inRange ? SystemQuestClientController.HOLO_VIOLET : SystemQuestClientController.HOLO_CYAN_SOFT;

			// Spinning Abyssal Mana Ring right on the ground beneath the fallen corpse
			renderHorizontalManaRing(matrices, queue, camPos, soul.x, soul.y + 0.06D, soul.z,
					inRange ? 0.85F : 0.65F, (float) (nowSec * 65.0D), accent, inRange ? 0.72F : 0.40F);

			// Floating 3D Hologram Prompt above the fallen soul
			double bobY = Math.sin(nowSec * 3.1D + soul.x) * 0.055D;
			Vec3d cardCenter = new Vec3d(soul.x, soul.y + 1.18D + bobY, soul.z);
			Vec3d toCam = camPos.subtract(cardCenter);
			float faceYaw = (float) Math.toDegrees(Math.atan2(-toCam.x, toCam.z));
			float facePitch = MathHelper.clamp((float) Math.toDegrees(Math.atan2(toCam.y, Math.hypot(toCam.x, toCam.z))) * 0.35F, -18.0F, 18.0F);

			String line1 = inRange ? "[ ! ] SHADOW EXTRACTION READY" : "[ SHADOW SOUL DETECTED ]";
			String line2 = "« ARISE » [" + ariseKey + "] — " + soul.name + " [" + soul.grade + "]";
			String line3 = "Chance: " + soul.chance + "%  ·  Tries: " + soul.tries + "  ·  " + liveSecs + "s";

			int boxW = Math.max(176, Math.max(tr.getWidth(line2) + 22, tr.getWidth(line3) + 20));
			int boxH = 42;
			float scale = 0.0052F;

			HoloCanvas3D c = new HoloCanvas3D(tr, 1.0F, boxW);
			c.drawWindowFrame(0.0F, 0.0F, boxW, boxH, accent, inRange ? 0.96F : 0.72F, true);
			c.drawCenteredText(line1, boxW * 0.5F, 5.0F, accent);
			c.drawCenteredText(line2, boxW * 0.5F, 16.5F, SystemQuestClientController.HOLO_TEXT_WHITE);
			c.drawCenteredText(line3, boxW * 0.5F, 28.0F, SystemQuestClientController.HOLO_CYAN_ICE);

			matrices.push();
			matrices.translate(cardCenter.x - camPos.x, cardCenter.y - camPos.y, cardCenter.z - camPos.z);
			matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F - faceYaw));
			matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-facePitch));
			matrices.scale(scale, -scale, scale);
			matrices.translate(-boxW * 0.5F, -boxH * 0.5F, 0.0F);
			c.flush(matrices, queue);
			matrices.pop();
		}
	}

	private static void renderShadowArmyAuras(
			MinecraftClient client,
			MatrixStack matrices,
			OrderedRenderCommandQueue queue,
			Vec3d camPos,
			double nowSec,
			ClientStateSnapshot snap
	) {
		if (!snap.shadowsSummoned || snap.activeShadowEntityIds.isEmpty() || client.world == null || client.player == null) {
			return;
		}
		for (Integer entId : snap.activeShadowEntityIds) {
			if (entId == null) continue;
			Entity ent = client.world.getEntityById(entId);
			if (ent == null || !ent.isAlive() || ent.squaredDistanceTo(client.player) > 36.0D * 36.0D) {
				continue;
			}
			Vec3d pos = ent.getLerpedPos(lastTickDelta);
			float radius = MathHelper.clamp(ent.getWidth() * 0.78F, 0.45F, 1.35F);
			renderHorizontalManaRing(matrices, queue, camPos, pos.x, pos.y + 0.04D, pos.z,
					radius, (float) (-nowSec * 52.0D + entId * 23.0D), SystemQuestClientController.HOLO_VIOLET, 0.58F);
		}
	}

	private static void renderHorizontalManaRing(
			MatrixStack matrices,
			OrderedRenderCommandQueue queue,
			Vec3d camPos,
			double wx,
			double wy,
			double wz,
			float radius,
			float spinDeg,
			int accentColor,
			float alpha
	) {
		RenderLayer glowLayer = RenderLayers.eyes(HOLO_WHITE_TEX);
		int ringCol = withAlpha(accentColor, alpha);
		int innerCol = withAlpha(SystemQuestClientController.HOLO_CYAN_NEON, alpha * 0.65F);

		matrices.push();
		matrices.translate(wx - camPos.x, wy - camPos.y, wz - camPos.z);
		matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(spinDeg));

		queue.getBatchingQueue(3).submitCustom(matrices, glowLayer, (entry, vc) -> {
			int segs = 16;
			float innerR = radius * 0.82F;
			for (int i = 0; i < segs; i++) {
				double a0 = (Math.PI * 2.0D * i) / segs;
				double a1 = (Math.PI * 2.0D * (i + 1)) / segs;
				float x0In = (float) Math.cos(a0) * innerR;
				float z0In = (float) Math.sin(a0) * innerR;
				float x0Out = (float) Math.cos(a0) * radius;
				float z0Out = (float) Math.sin(a0) * radius;
				float x1Out = (float) Math.cos(a1) * radius;
				float z1Out = (float) Math.sin(a1) * radius;
				float x1In = (float) Math.cos(a1) * innerR;
				float z1In = (float) Math.sin(a1) * innerR;

				int col = (i % 2 == 0) ? ringCol : innerCol;
				// Top face
				vc.vertex(entry, x0In, 0.0F, z0In).color(col).texture(0.0F, 0.0F).overlay(OverlayTexture.DEFAULT_UV).light(FULLBRIGHT).normal(entry, 0.0F, 1.0F, 0.0F);
				vc.vertex(entry, x0Out, 0.0F, z0Out).color(col).texture(0.0F, 1.0F).overlay(OverlayTexture.DEFAULT_UV).light(FULLBRIGHT).normal(entry, 0.0F, 1.0F, 0.0F);
				vc.vertex(entry, x1Out, 0.0F, z1Out).color(col).texture(1.0F, 1.0F).overlay(OverlayTexture.DEFAULT_UV).light(FULLBRIGHT).normal(entry, 0.0F, 1.0F, 0.0F);
				vc.vertex(entry, x1In, 0.0F, z1In).color(col).texture(1.0F, 0.0F).overlay(OverlayTexture.DEFAULT_UV).light(FULLBRIGHT).normal(entry, 0.0F, 1.0F, 0.0F);
			}
		});
		matrices.pop();
	}

	// =========================================================================
	// 1. 3D Interactive [J] Floating System Window
	// =========================================================================

	private static void render3DInteractiveWindow(
			MinecraftClient client,
			MatrixStack matrices,
			OrderedRenderCommandQueue queue,
			Vec3d camPos,
			Vec3d eyePos,
			float playerYaw,
			float dt,
			double nowSec,
			float openFactor
	) {
		ACTIVE_HIT_ZONES.clear();
		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		TextRenderer tr = client.textRenderer;

		if (!SystemQuestClientController.isWindowAnchorInitialized()) {
			SystemQuestClientController.recenterWindowToPlayer(client);
		}

		float anchorYaw = SystemQuestClientController.getWindowAnchorYaw();
		// If the player turns > 76 deg away, smoothly pull anchor within comfortable reach
		float diffYaw = MathHelper.wrapDegrees(playerYaw - anchorYaw);
		if (Math.abs(diffYaw) > 76.0F) {
			float targetYaw = playerYaw - Math.copySign(72.0F, diffYaw);
			anchorYaw = lerpAngleDeg(anchorYaw, targetYaw, 1.0F - (float) Math.exp(-dt * 7.0F));
			SystemQuestClientController.setWindowAnchorYaw(anchorYaw);
		}
		float panelPitch = SystemQuestClientController.getWindowAnchorPitch();

		int fullW = s.systemAwakened ? WIN_W_MAIN : WIN_W_AWAKEN;
		int fullH = s.systemAwakened ? WIN_H_MAIN : WIN_H_AWAKEN;

		double bobY = Math.sin(nowSec * 2.15D) * 0.025D;
		Vec3d forwardHoriz = yawToForward(anchorYaw);
		Vec3d baseAnchor = eyePos.add(0.0D, -0.07D + bobY, 0.0D);

		double halfWorldW = (fullW * BASE_WIN_PIXEL_SCALE) * 0.5D;
		double clearDist = computeSafeDistance(client, eyePos, forwardHoriz, BASE_WIN_DIST, halfWorldW);
		float distRatio = (float) (clearDist / BASE_WIN_DIST);
		float pixelScale = BASE_WIN_PIXEL_SCALE * distRatio;

		Vec3d panelCenter = baseAnchor.add(forwardHoriz.multiply(clearDist));

		// Compute exact 3D plane basis for raycasting & camera-side orientation
		PlaneBasis basis = computePlaneBasis(panelCenter, anchorYaw, panelPitch, fullW, fullH, pixelScale);
		double camSideDot = camPos.subtract(panelCenter).dotProduct(basis.normal);
		float zSign = camSideDot >= 0.0D ? 1.0F : -1.0F;

		// Update 3D Mouse Raycast against the floating hologram plane
		if (SystemQuestClientController.isWindowOpen() && openFactor > 0.75F) {
			updateCursorRaycast(client, camPos, basis, fullW, fullH, pixelScale);
		} else {
			cursorHitsPanel = false;
			hoverUiX = -9999.0F;
			hoverUiY = -9999.0F;
		}

		float curH = Math.max(2.5F, fullH * openFactor);
		float winY0 = (fullH - curH) * 0.5F;
		float alpha = MathHelper.clamp(openFactor * 1.25F, 0.0F, 1.0F);
		int mainAccent = (!s.systemAwakened || s.penaltySecsLeft == 0)
				? SystemQuestClientController.HOLO_CYAN_NEON
				: SystemQuestClientController.HOLO_URGENT_RED;

		HoloCanvas3D canvas = new HoloCanvas3D(tr, zSign, fullW);

		// Horizontal laser-slit flash during unfold & collapse
		if (openFactor < 0.96F) {
			float cy = fullH * 0.5F;
			float beamHalfW = (fullW * 0.58F) * (0.40F + 0.60F * openFactor);
			float cx = fullW * 0.5F;
			float beamHalfH = 2.4F * (1.0F - openFactor * 0.65F);
			canvas.fillGlow(cx - beamHalfW, cy - beamHalfH * 2.2F, cx + beamHalfW, cy + beamHalfH * 2.2F, 1.35F,
					withAlpha(mainAccent, alpha * 0.65F));
			canvas.fillGlow(cx - beamHalfW * 0.88F, cy - beamHalfH * 0.7F, cx + beamHalfW * 0.88F, cy + beamHalfH * 0.7F, 1.45F,
					withAlpha(0xFFFFFFFF, alpha * 0.95F));
		}

		if (curH >= 8.0F) {
			canvas.drawWindowFrame(0.0F, winY0, fullW, curH, mainAccent, alpha, true);
		}

		if (openFactor >= 0.72F) {
			if (!s.systemAwakened) {
				buildAwakeningPrompt3D(client, canvas, fullW, fullH);
			} else {
				buildMainSystemWindow3D(client, canvas, s, fullW, fullH, mainAccent);
			}

			// Glowing cyan holographic cursor reticle on the 3D glass surface
			if (cursorHitsPanel) {
				canvas.fillGlow(hoverUiX - 3.2F, hoverUiY - 0.7F, hoverUiX + 3.2F, hoverUiY + 0.7F, 1.85F, 0xCC00E5FF);
				canvas.fillGlow(hoverUiX - 0.7F, hoverUiY - 3.2F, hoverUiX + 0.7F, hoverUiY + 3.2F, 1.85F, 0xCC00E5FF);
				canvas.fillGlow(hoverUiX - 1.3F, hoverUiY - 1.3F, hoverUiX + 1.3F, hoverUiY + 1.3F, 1.90F, 0xFFFFFFFF);
			}
		}

		matrices.push();
		matrices.translate(panelCenter.x - camPos.x, panelCenter.y - camPos.y, panelCenter.z - camPos.z);
		matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F - anchorYaw));
		matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-panelPitch));
		matrices.scale(pixelScale, -pixelScale, pixelScale);
		matrices.translate(-fullW * 0.5F, -fullH * 0.5F, 0.0F);

		canvas.flush(matrices, queue);
		matrices.pop();
	}

	// =========================================================================
	// 2. 3D Floating Notification Popup Banner
	// =========================================================================

	private static void render3DFloatingBanner(
			MinecraftClient client,
			MatrixStack matrices,
			OrderedRenderCommandQueue queue,
			Vec3d camPos,
			Vec3d eyePos,
			float bannerYaw,
			float bannerPitch,
			double nowSec,
			double liftY,
			SystemQuestClientController.BannerRenderSnapshot b
	) {
		TextRenderer tr = client.textRenderer;
		float openFactor = b.openFactor();
		if (openFactor <= 0.01F) return;

		int headerW = tr.getWidth(b.header()) + 30;
		int titleW = tr.getWidth(b.title()) + 34;
		int subW = b.subtitle().isBlank() ? 0 : (tr.getWidth(b.subtitle()) + 30);
		int boxW = MathHelper.clamp(Math.max(headerW, Math.max(titleW, subW)), 214, 336);
		int fullH = b.subtitle().isBlank() ? 40 : 52;

		float clampedPitch = MathHelper.clamp(bannerPitch * 0.45F, -18.0F, 18.0F);
		Vec3d forward = yawToForward(bannerYaw);
		double bobY = Math.sin(nowSec * 2.6D + 0.8D) * 0.020D;

		double halfWorldW = (boxW * BASE_BANNER_PIXEL_SCALE) * 0.5D;
		double clearDist = computeSafeDistance(client, eyePos, forward, BASE_BANNER_DIST, halfWorldW);
		float pixelScale = BASE_BANNER_PIXEL_SCALE * (float) (clearDist / BASE_BANNER_DIST);

		Vec3d center = eyePos.add(0.0D, liftY + bobY, 0.0D).add(forward.multiply(clearDist));
		PlaneBasis basis = computePlaneBasis(center, bannerYaw, clampedPitch, boxW, fullH, pixelScale);
		float zSign = camPos.subtract(center).dotProduct(basis.normal) >= 0.0D ? 1.0F : -1.0F;

		float curH = Math.max(2.2F, fullH * openFactor);
		float y0 = (fullH - curH) * 0.5F;
		int accent = b.accentColor();
		float alpha = MathHelper.clamp(openFactor * 1.35F, 0.0F, 1.0F);

		HoloCanvas3D canvas = new HoloCanvas3D(tr, zSign, boxW);

		if (openFactor < 0.96F) {
			float cy = fullH * 0.5F;
			float cx = boxW * 0.5F;
			float beamHalfW = (boxW * 0.58F) * (0.42F + 0.58F * openFactor);
			float beamHalfH = 2.0F * (1.0F - openFactor * 0.65F);
			canvas.fillGlow(cx - beamHalfW, cy - beamHalfH * 2.0F, cx + beamHalfW, cy + beamHalfH * 2.0F, 1.30F,
					withAlpha(accent, alpha * 0.70F));
			canvas.fillGlow(cx - beamHalfW * 0.85F, cy - beamHalfH * 0.65F, cx + beamHalfW * 0.85F, cy + beamHalfH * 0.65F, 1.40F,
					withAlpha(0xFFFFFFFF, alpha));
		}

		if (curH >= 8.0F) {
			canvas.drawWindowFrame(0.0F, y0, boxW, curH, accent, alpha, true);
		}

		if (openFactor > 0.68F) {
			float textAlpha = MathHelper.clamp((openFactor - 0.68F) / 0.32F, 0.0F, 1.0F);
			float cx = boxW * 0.5F;
			canvas.drawCenteredText(b.header(), cx, 6.0F, withAlpha(accent, textAlpha));
			float divHalf = boxW * 0.5F - 18.0F;
			canvas.fillFg(cx - divHalf, 16.5F, cx + divHalf, 17.5F, withAlpha(accent, textAlpha * 0.45F));
			canvas.drawCenteredText(b.title(), cx, 21.0F, withAlpha(SystemQuestClientController.HOLO_TEXT_WHITE, textAlpha));
			if (!b.subtitle().isBlank()) {
				canvas.drawCenteredText(b.subtitle(), cx, 35.0F, withAlpha(SystemQuestClientController.HOLO_TEXT_MUTED, textAlpha));
			}
		}

		matrices.push();
		matrices.translate(center.x - camPos.x, center.y - camPos.y, center.z - camPos.z);
		matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F - bannerYaw));
		matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-clampedPitch));
		matrices.scale(pixelScale, -pixelScale, pixelScale);
		matrices.translate(-boxW * 0.5F, -fullH * 0.5F, 0.0F);

		canvas.flush(matrices, queue);
		matrices.pop();
	}

	// =========================================================================
	// 3. Optional 3D Mini Pinned Quest Hologram Badge
	// =========================================================================

	private static void render3DPinnedBadge(
			MinecraftClient client,
			MatrixStack matrices,
			OrderedRenderCommandQueue queue,
			Vec3d camPos,
			Vec3d eyePos,
			float yaw,
			float pitch,
			double nowSec,
			ClientStateSnapshot s
	) {
		TextRenderer tr = client.textRenderer;
		long elapsedSec = Math.max(0L, (System.currentTimeMillis() - s.systemSyncTimestampMs) / 1000L);
		int livePenalty = Math.max(0, s.penaltySecsLeft - (int) elapsedSec);
		int liveUrgent = Math.max(0, s.urgentSecsLeft - (int) elapsedSec);

		String line;
		int accent = SystemQuestClientController.HOLO_CYAN_NEON;

		if (livePenalty > 0) {
			accent = SystemQuestClientController.HOLO_URGENT_RED;
			line = "[ ! ] PENALTY · Survive " + SystemQuestClientController.formatSeconds(livePenalty);
		} else if (!s.urgentQuestType.isEmpty() && liveUrgent > 0 && (s.systemPinnedCategory == 0 || s.systemPinnedCategory == 3)) {
			accent = SystemQuestClientController.HOLO_URGENT_RED;
			line = "[ ! ] " + SystemQuestClientController.buildClientUrgentLabel(s) + " · " + SystemQuestClientController.formatSeconds(liveUrgent);
		} else if (s.bountyProg >= s.bountyGoal) {
			accent = s.bountyRarity >= 2 ? SystemQuestClientController.HOLO_GOLD : SystemQuestClientController.HOLO_EMERALD;
			line = "[ ! ] Bounty « " + s.bountyTitle + " » CLEAR — [J]";
		} else if (s.systemPinnedCategory == 2 || (s.systemPinnedCategory == 0 && s.dailyClaimed)) {
			SystemQuestFeature.ScenarioDef def = SystemQuestFeature.getMainScenarioDef(s.mainChapter, s.mainVariant);
			boolean done = s.mainProgA >= def.goalA() && (def.goalB() <= 0 || s.mainProgB >= def.goalB());
			if (done) {
				accent = SystemQuestClientController.HOLO_GOLD;
				line = "[ ! ] Scenario #" + s.mainChapter + " CLEAR — [J]";
			} else if (def.goalB() > 0) {
				line = "[ SYSTEM ] Ch." + s.mainChapter + " · " + s.mainProgA + "/" + def.goalA() + " · " + s.mainProgB + "/" + def.goalB();
			} else {
				line = "[ SYSTEM ] Ch." + s.mainChapter + " · " + def.objALabel() + " " + s.mainProgA + "/" + def.goalA();
			}
		} else {
			boolean dailyDone = s.dailyRun >= s.dailyRunGoal && s.dailyKills >= s.dailyKillsGoal && s.dailyMine >= s.dailyMineGoal;
			if (dailyDone && !s.dailyClaimed) {
				accent = s.dailyTier == 2 ? SystemQuestClientController.HOLO_GOLD : SystemQuestClientController.HOLO_EMERALD;
				line = "[ ! ] Daily Quest CLEAR — [J]";
			} else {
				line = "[ SYSTEM ] " + s.dailyRun + "/" + s.dailyRunGoal + s.dailyUnitA + " · "
						+ s.dailyKills + "/" + s.dailyKillsGoal + s.dailyUnitB + " · "
						+ s.dailyMine + "/" + s.dailyMineGoal + s.dailyUnitC;
			}
		}

		int pillW = tr.getWidth(line) + 16;
		int pillH = 18;

		Vec3d forward = yawToForward(yaw);
		Vec3d right = new Vec3d(-forward.z, 0.0D, forward.x); // viewer's right in Minecraft world space
		double bobY = Math.sin(nowSec * 1.9D + 1.7D) * 0.015D;

		Vec3d targetDir = forward.multiply(BASE_PIN_DIST).add(right.multiply(0.46D)).add(0.0D, 0.27D + bobY, 0.0D);
		double targetLen = targetDir.length();
		Vec3d unitDir = targetDir.multiply(1.0D / Math.max(0.001D, targetLen));
		double safeLen = computeSafeSingleRay(client, eyePos, unitDir, targetLen);
		float scale = BASE_PIN_PIXEL_SCALE * (float) (safeLen / targetLen);

		Vec3d center = eyePos.add(unitDir.multiply(safeLen));
		float angledYaw = yaw + 12.0F; // subtle inward peripheral tilt toward the player's eyes
		float clampedPitch = MathHelper.clamp(pitch * 0.35F, -14.0F, 14.0F);
		PlaneBasis basis = computePlaneBasis(center, angledYaw, clampedPitch, pillW, pillH, scale);
		float zSign = camPos.subtract(center).dotProduct(basis.normal) >= 0.0D ? 1.0F : -1.0F;

		HoloCanvas3D canvas = new HoloCanvas3D(tr, zSign, pillW);
		canvas.fillBg(0.0F, 0.0F, pillW, pillH, 0xBC051122);
		canvas.fillFg(0.0F, 0.0F, 2.5F, pillH, accent);
		canvas.fillFg(0.0F, 0.0F, pillW, 0.9F, withAlpha(accent, 0.65F));
		canvas.fillFg(0.0F, pillH - 0.9F, pillW, pillH, withAlpha(accent, 0.40F));
		canvas.fillGlow(0.0F, 0.0F, 2.5F, pillH, 1.25F, withAlpha(accent, 0.45F));
		canvas.drawText(line, 8.0F, 5.0F, SystemQuestClientController.HOLO_TEXT_WHITE);

		matrices.push();
		matrices.translate(center.x - camPos.x, center.y - camPos.y, center.z - camPos.z);
		matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F - angledYaw));
		matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-clampedPitch));
		matrices.scale(scale, -scale, scale);
		matrices.translate(-pillW * 0.5F, -pillH * 0.5F, 0.0F);

		canvas.flush(matrices, queue);
		matrices.pop();
	}

	// =========================================================================
	// 3D Awakening Prompt & Full [J] System Tabs (STATUS / QUESTS / STORE)
	// =========================================================================

	private static void buildAwakeningPrompt3D(MinecraftClient client, HoloCanvas3D c, int w, int h) {
		float cx = w * 0.5F;
		c.drawIcon(cx - 58.0F, 12.0F, 16.0F, 16.0F);
		c.drawCenteredText("[ ! ]  NOTIFICATION", cx + 6.0F, 16.0F, SystemQuestClientController.HOLO_CYAN_NEON);
		c.fillFg(22.0F, 32.0F, w - 22.0F, 33.0F, withAlpha(SystemQuestClientController.HOLO_CYAN_NEON, 0.48F));

		c.drawCenteredText("You have acquired the qualifications", cx, 46.0F, SystemQuestClientController.HOLO_TEXT_WHITE);
		c.drawCenteredText("to become a [Player].", cx, 60.0F, SystemQuestClientController.HOLO_CYAN_ICE);

		c.drawCenteredText("Secret Quest: « Courage of the Weak »", cx, 82.0F, SystemQuestClientController.HOLO_GOLD);
		c.drawCenteredText("Will you accept the System's contract?", cx, 98.0F, SystemQuestClientController.HOLO_TEXT_MUTED);
		c.drawCenteredText("(Unlocks Hunter Ranks, Stats, Quests & Store)", cx, 112.0F, 0xFF6B9EC2);

		int btnW = 132;
		int btnH = 24;
		float acceptX = cx - btnW - 8.0F;
		float closeX = cx + 8.0F;
		float btnY = h - 38.0F;

		drawInteractiveButton(c, acceptX, btnY, btnW, btnH, "[ ACCEPT ]", SystemQuestClientController.HOLO_CYAN_NEON, true, () -> {
			playChime(client, 1.45F);
			sendAction("system_awaken", new JsonObject());
			if (client.currentScreen != null) {
				client.currentScreen.close();
			} else {
				SystemQuestClientController.notifyWindowClosed();
			}
		});
		drawInteractiveButton(c, closeX, btnY, btnW, btnH, "[ LATER ]", SystemQuestClientController.HOLO_TEXT_MUTED, true, () -> {
			playClick(client, 0.85F);
			if (client.currentScreen != null) {
				client.currentScreen.close();
			} else {
				SystemQuestClientController.notifyWindowClosed();
			}
		});
	}

	private static void buildMainSystemWindow3D(
			MinecraftClient client,
			HoloCanvas3D c,
			ClientStateSnapshot s,
			int w,
			int h,
			int mainAccent
	) {
		int rankIdx = SystemQuestFeature.getRankIndex(s.systemLevel);
		String rankCode = SystemQuestFeature.RANK_CODES[rankIdx];
		String rankTitle = SystemQuestFeature.RANK_TITLES[rankIdx];

		// Top Header Bar
		c.drawIcon(10.0F, 7.0F, 16.0F, 16.0F);
		c.drawText("SYSTEM  //  " + rankCode, 30.0F, 8.0F, mainAccent);
		c.drawText("« " + rankTitle + " »", 30.0F, 18.0F, SystemQuestClientController.HOLO_TEXT_MUTED);

		// Right-side Header Controls: Gold Badge + [⟳] Re-Center + [F5] 3D View + [✕] Close
		String goldStr = "◈ " + s.systemCoins + " G";
		int goldW = c.tr.getWidth(goldStr);
		c.drawText(goldStr, w - 98.0F - goldW, 11.0F, SystemQuestClientController.HOLO_GOLD);

		String perspLabel = client.options.getPerspective().isFirstPerson() ? "F5" : "3D";
		drawInteractiveButton(c, w - 92.0F, 7.0F, 26.0F, 16.0F, "⟳", SystemQuestClientController.HOLO_CYAN_SOFT, true, () -> {
			playClick(client, 1.20F);
			SystemQuestClientController.recenterWindowToPlayer(client);
		});
		drawInteractiveButton(c, w - 63.0F, 7.0F, 30.0F, 16.0F, perspLabel, SystemQuestClientController.HOLO_VIOLET, true, () -> {
			playClick(client, 1.15F);
			Perspective next = client.options.getPerspective().next();
			client.options.setPerspective(next);
		});
		drawInteractiveButton(c, w - 30.0F, 7.0F, 20.0F, 16.0F, "✕", SystemQuestClientController.HOLO_URGENT_RED, true, () -> {
			playClick(client, 0.88F);
			if (client.currentScreen != null) {
				client.currentScreen.close();
			} else {
				SystemQuestClientController.notifyWindowClosed();
			}
		});

		c.fillFg(10.0F, 28.0F, w - 10.0F, 29.0F, withAlpha(mainAccent, 0.42F));

		// 5 Navigation Tabs: STATUS | QUESTS | SHADOWS | SKILLS | STORE
		String[] tabs = { "STATUS", "QUESTS", "SHADOWS", "SKILLS", "STORE" };
		int activeTab = SystemQuestClientController.getActiveTab();
		int tabGap = 5;
		float tabW = (w - 20.0F - tabGap * 4.0F) / 5.0F;
		float tabY = 33.0F;
		for (int i = 0; i < 5; i++) {
			final int idx = i;
			float tx = 10.0F + i * (tabW + tabGap);
			boolean sel = activeTab == i;
			String label = tabs[i];
			if (i == 0 && s.systemStatPoints > 0) {
				label = "STATUS +" + s.systemStatPoints;
			} else if (i == 1 && hasClaimableQuest(s)) {
				label = "QUESTS [!]";
			} else if (i == 2 && !s.shadowArmy.isEmpty()) {
				label = "SHADOWS (" + s.shadowArmy.size() + ")";
			}
			int col = sel
					? (i == 2 ? SystemQuestClientController.HOLO_VIOLET : SystemQuestClientController.HOLO_CYAN_NEON)
					: SystemQuestClientController.HOLO_TEXT_MUTED;
			drawInteractiveButton(c, tx, tabY, tabW, 18.0F, label, col, true, () -> {
				if (SystemQuestClientController.getActiveTab() != idx) {
					playClick(client, 1.18F);
					SystemQuestClientController.setActiveTab(idx);
				}
			});
			if (sel) {
				c.fillGlow(tx + 2.0F, tabY + 16.5F, tx + tabW - 2.0F, tabY + 18.0F, 1.35F, col);
			}
		}

		float bodyX = 12.0F;
		float bodyY = 56.0F;
		float bodyW = w - 24.0F;
		float bodyH = h - bodyY - 22.0F;

		switch (activeTab) {
			case 0 -> buildStatusTab3D(client, c, s, bodyX, bodyY, bodyW);
			case 1 -> buildQuestsTab3D(client, c, s, bodyX, bodyY, bodyW, bodyH);
			case 2 -> buildShadowsTab3D(client, c, s, bodyX, bodyY, bodyW, bodyH);
			case 3 -> buildSkillsAndTitlesTab3D(client, c, s, bodyX, bodyY, bodyW, bodyH);
			default -> buildStoreTab3D(client, c, s, bodyX, bodyY, bodyW, bodyH);
		}

		// Bottom Footer Bar
		float footY = h - 18.0F;
		c.fillFg(10.0F, footY - 3.0F, w - 10.0F, footY - 2.2F, withAlpha(mainAccent, 0.30F));

		drawInteractiveButton(c, 10.0F, footY, 92.0F, 14.0F,
				"Penalty: " + (s.systemPenaltyEnabled ? "ON" : "OFF"),
				s.systemPenaltyEnabled ? SystemQuestClientController.HOLO_URGENT_RED : SystemQuestClientController.HOLO_TEXT_MUTED,
				true, () -> {
					playClick(client, 1.05F);
					sendAction("system_toggle_penalty", new JsonObject());
				});

		drawInteractiveButton(c, 106.0F, footY, 86.0F, 14.0F,
				"Pin 3D: " + (s.systemPinHud ? "ON" : "OFF"),
				s.systemPinHud ? SystemQuestClientController.HOLO_EMERALD : SystemQuestClientController.HOLO_TEXT_MUTED,
				true, () -> {
					playClick(client, 1.05F);
					sendAction("system_toggle_pin_hud", new JsonObject());
				});

		drawInteractiveButton(c, 196.0F, footY, 84.0F, 14.0F,
				"System: " + (s.systemEnabled ? "ON" : "OFF"),
				s.systemEnabled ? SystemQuestClientController.HOLO_CYAN_NEON : SystemQuestClientController.HOLO_TEXT_MUTED,
				true, () -> {
					playClick(client, 1.0F);
					sendAction("system_toggle_enabled", new JsonObject());
				});

		String boxesText = "Boxes: " + s.systemBlessedBoxes + "B · " + s.systemSovereignBoxes + "S";
		c.drawText(boxesText, w - 12.0F - c.tr.getWidth(boxesText), footY + 3.0F, SystemQuestClientController.HOLO_CYAN_ICE);
	}

	private static void buildStatusTab3D(MinecraftClient client, HoloCanvas3D c, ClientStateSnapshot s, float x, float y, float w) {
		String playerName = client.player != null ? client.player.getName().getString() : "Hunter";
		int cp = 100 + s.systemLevel * 45
				+ (s.statStr - 10) * 18
				+ (s.statVit - 10) * 16
				+ (s.statAgi - 10) * 15
				+ (s.statLuk - 10) * 14
				+ SystemQuestFeature.getRankIndex(s.systemLevel) * 250
				+ s.shadowArmy.size() * 140;

		SystemQuestFeature.TitleDef curTitle = SystemQuestFeature.getTitleDef(s.activeTitleId);
		SystemQuestFeature.RuneDef curRune = SystemQuestFeature.getRuneDef(s.equippedRuneId);
		String skillKey = HardcoreToolsClient.getKeyLabel(HardcoreToolsClient.hunterSkillKey, "X");
		String ariseKey = HardcoreToolsClient.getKeyLabel(HardcoreToolsClient.shadowAriseKey, "Z");

		// 1. Hunter Overview Card (48px)
		c.drawCard(x, y, w, 48.0F, SystemQuestClientController.HOLO_CYAN_NEON, false);
		c.drawText("NAME: " + playerName + "  ·  LV. " + s.systemLevel + "  ·  TITLE: « " + curTitle.name() + " »",
				x + 8.0F, y + 6.0F, SystemQuestClientController.HOLO_TEXT_WHITE);
		String cpStr = "CP: " + cp;
		c.drawText(cpStr, x + w - 8.0F - c.tr.getWidth(cpStr), y + 6.0F, SystemQuestClientController.HOLO_GOLD);

		String statsLine = "Slain: " + s.systemMonstersSlain
				+ "  ·  Shadows: " + s.shadowArmy.size() + "/" + s.maxShadows
				+ "  ·  Skill [" + skillKey + "]: « " + curRune.name() + " »";
		c.drawText(statsLine, x + 8.0F, y + 18.5F, SystemQuestClientController.HOLO_TEXT_MUTED);

		float expRatio = s.systemNeedExp <= 0 ? 0.0F : (s.systemExp / (float) s.systemNeedExp);
		c.drawProgressBar(x + 8.0F, y + 32.5F, w - 16.0F, 9.0F, expRatio, SystemQuestClientController.HOLO_CYAN_NEON);
		String expLabel = "EXP " + s.systemExp + " / " + s.systemNeedExp;
		c.drawCenteredText(expLabel, x + w * 0.5F, y + 33.0F, SystemQuestClientController.HOLO_TEXT_WHITE);
		y += 53.0F;

		// 2. Stat Points Header + Reset Button
		boolean hasAllocated = (s.statStr + s.statVit + s.statAgi + s.statLuk) > 40;
		c.drawText("AVAILABLE STAT POINTS: " + s.systemStatPoints, x + 2.0F, y + 3.0F,
				s.systemStatPoints > 0 ? SystemQuestClientController.HOLO_GOLD : SystemQuestClientController.HOLO_TEXT_MUTED);
		drawInteractiveButton(c, x + w - 84.0F, y, 84.0F, 14.0F, "Reset Stats", SystemQuestClientController.HOLO_CYAN_SOFT,
				hasAllocated, () -> {
					playClick(client, 0.95F);
					sendAction("system_reset_stats", new JsonObject());
				});
		y += 18.0F;

		// 3. 2x2 Grid of Stat Cards (compact, clean, zero scroll needed!)
		float colGap = 6.0F;
		float cardW = (w - colGap) * 0.5F;
		float cardH = 44.0F;

		drawStatGridCard(client, c, s, x, y, cardW, cardH, "str", "STR · Strength", s.statStr,
				String.format("+%.1f ATK & Skill Power", Math.max(0, s.statStr - 10) * 0.35F), 0xFFFF6B6B);
		drawStatGridCard(client, c, s, x + cardW + colGap, y, cardW, cardH, "vit", "VIT · Vitality", s.statVit,
				String.format("+%.1f Max HP & Armor", Math.max(0, s.statVit - 10) * 0.50F), SystemQuestClientController.HOLO_EMERALD);
		y += cardH + 5.0F;

		drawStatGridCard(client, c, s, x, y, cardW, cardH, "agi", "AGI · Agility", s.statAgi,
				String.format("+%.1f%% SPD & Haste", Math.min(65.0F, Math.max(0, s.statAgi - 10) * 0.6F)), SystemQuestClientController.HOLO_CYAN_NEON);
		drawStatGridCard(client, c, s, x + cardW + colGap, y, cardW, cardH, "luk", "LUK · Luck", s.statLuk,
				String.format("%.1f%% Crit & Arise Boost", Math.min(45.0F, Math.max(0, s.statLuk - 10) * 0.35F)),
				SystemQuestClientController.HOLO_GOLD);
		y += cardH + 6.0F;

		// 4. Sovereign Hotkeys & Title Passive Strip
		c.drawCard(x, y, w, 22.0F, SystemQuestClientController.HOLO_VIOLET, false);
		c.drawCenteredText("[" + ariseKey + "] « ARISE » / Shadow Army   ·   [" + skillKey + "] Cast « " + curRune.name() + " »   ·   Title: " + curTitle.bonusDesc(),
				x + w * 0.5F, y + 7.0F, SystemQuestClientController.HOLO_CYAN_ICE);
	}

	private static void drawStatGridCard(
			MinecraftClient client,
			HoloCanvas3D c,
			ClientStateSnapshot s,
			float x,
			float y,
			float w,
			float h,
			String statKey,
			String title,
			int val,
			String subBonus,
			int accent
	) {
		c.drawCard(x, y, w, h, accent, false);
		c.drawText(title, x + 7.0F, y + 5.0F, SystemQuestClientController.HOLO_TEXT_WHITE);
		String valStr = String.valueOf(val);
		c.drawText(valStr, x + w - 7.0F - c.tr.getWidth(valStr), y + 5.0F, accent);
		c.drawText(subBonus, x + 7.0F, y + 17.0F, SystemQuestClientController.HOLO_TEXT_MUTED);

		float btnY = y + 28.0F;
		drawInteractiveButton(c, x + w - 66.0F, btnY, 28.0F, 13.0F, "+1", accent, s.systemStatPoints >= 1, () -> {
			playClick(client, 1.25F);
			JsonObject p = new JsonObject();
			p.addProperty("stat", statKey);
			p.addProperty("amount", 1);
			sendAction("system_add_stat", p);
		});
		drawInteractiveButton(c, x + w - 35.0F, btnY, 29.0F, 13.0F, "+5", accent, s.systemStatPoints >= 5, () -> {
			playClick(client, 1.38F);
			JsonObject p = new JsonObject();
			p.addProperty("stat", statKey);
			p.addProperty("amount", 5);
			sendAction("system_add_stat", p);
		});
	}

	private static void buildQuestsTab3D(MinecraftClient client, HoloCanvas3D c, ClientStateSnapshot s, float x, float y, float w, float h) {
		long elapsedSec = Math.max(0L, (System.currentTimeMillis() - s.systemSyncTimestampMs) / 1000L);
		int livePenalty = Math.max(0, s.penaltySecsLeft - (int) elapsedSec);
		int liveUrgent = Math.max(0, s.urgentSecsLeft - (int) elapsedSec);
		int liveDawn = Math.max(0, s.dawnSecsLeft - (int) elapsedSec);
		boolean hasAlert = livePenalty > 0 || (!s.urgentQuestType.isEmpty() && liveUrgent > 0);

		int maxScroll = hasAlert ? 2 : 1;
		int scrollRow = MathHelper.clamp(SystemQuestClientController.getQuestScrollRow(), 0, maxScroll);

		// Top Section Header + Scroll Controls
		c.drawText("DYNAMIC QUESTS & BOUNTIES   (Scroll or Click ▲/▼)", x + 2.0F, y + 1.5F, SystemQuestClientController.HOLO_CYAN_ICE);
		drawInteractiveButton(c, x + w - 58.0F, y, 26.0F, 12.0F, "▲", SystemQuestClientController.HOLO_CYAN_NEON, scrollRow > 0, () -> {
			playClick(client, 1.15F);
			SystemQuestClientController.setQuestScrollRow(scrollRow - 1);
		});
		drawInteractiveButton(c, x + w - 28.0F, y, 26.0F, 12.0F, "▼", SystemQuestClientController.HOLO_CYAN_NEON, scrollRow < maxScroll, () -> {
			playClick(client, 1.15F);
			SystemQuestClientController.setQuestScrollRow(scrollRow + 1);
		});
		y += 15.0F;

		float bottomLimit = 56.0F + h + 3.0F;
		int itemIdx = 0;

		// Optional Item 0: Urgent / Penalty Emergency Banner
		if (hasAlert) {
			if (itemIdx >= scrollRow && y + 36.0F <= bottomLimit) {
				if (livePenalty > 0) {
					c.drawCard(x, y, w, 34.0F, SystemQuestClientController.HOLO_URGENT_RED, false);
					c.drawText("[ ! ] PENALTY SURVIVAL TRIAL  ·  " + SystemQuestClientController.formatSeconds(livePenalty),
							x + 8.0F, y + 6.0F, SystemQuestClientController.HOLO_URGENT_RED);
					c.drawText("Survive the Penalty Fangs! (Toggle Penalty OFF below to abort)",
							x + 8.0F, y + 19.0F, SystemQuestClientController.HOLO_TEXT_WHITE);
					y += 38.0F;
				} else {
					c.drawCard(x, y, w, 36.0F, SystemQuestClientController.HOLO_URGENT_RED, false);
					c.drawText("[ ! ] URGENT: " + SystemQuestClientController.buildClientUrgentLabel(s)
							+ "  (" + SystemQuestClientController.formatSeconds(liveUrgent) + ")",
							x + 8.0F, y + 5.0F, SystemQuestClientController.HOLO_URGENT_RED);
					float ratio = s.urgentGoal <= 0 ? 0.0F : (s.urgentProg / (float) s.urgentGoal);
					c.drawProgressBar(x + 8.0F, y + 20.0F, w - 16.0F, 9.0F, ratio, SystemQuestClientController.HOLO_URGENT_RED);
					y += 40.0F;
				}
			}
			itemIdx++;
		}

		// Item A: Randomized Daily Quest Card (with Rarity Tier + Reroll!)
		if (itemIdx >= scrollRow) {
			boolean dailyDone = s.dailyRun >= s.dailyRunGoal && s.dailyKills >= s.dailyKillsGoal && s.dailyMine >= s.dailyMineGoal;
			int tierBaseAcc = s.dailyTier == 2 ? SystemQuestClientController.HOLO_GOLD
					: (s.dailyTier == 1 ? SystemQuestClientController.HOLO_EMERALD : SystemQuestClientController.HOLO_CYAN_NEON);
			int dailyAcc = s.dailyClaimed ? SystemQuestClientController.HOLO_EMERALD
					: (dailyDone ? SystemQuestClientController.HOLO_GOLD : tierBaseAcc);
			float dailyH = 70.0F;
			if (y + dailyH <= bottomLimit) {
				c.drawCard(x, y, w, dailyH, dailyAcc, false);
				String tierTag = switch (s.dailyTier) {
					case 2 -> "[ ❖ MYTHIC 2.2× ]  ";
					case 1 -> "[ ✦ BLESSED 1.5× ]  ";
					default -> "[ DAILY ]  ";
				};
				c.drawText(c.tr.trimToWidth(tierTag + s.dailyTitle, (int) w - 132), x + 8.0F, y + 5.0F, dailyAcc);

				String rerollLbl = s.dailyFreeRerolls > 0 ? "⟳ FREE" : "⟳ 75G";
				boolean canRerollDaily = !s.dailyClaimed && (s.dailyFreeRerolls > 0 || s.systemCoins >= 75L);
				drawInteractiveButton(c, x + w - 122.0F, y + 3.5F, 48.0F, 13.0F, rerollLbl,
						s.dailyFreeRerolls > 0 ? SystemQuestClientController.HOLO_EMERALD : SystemQuestClientController.HOLO_CYAN_SOFT,
						canRerollDaily, () -> {
							playClick(client, 1.22F);
							sendAction("system_reroll_daily", new JsonObject());
						});

				String claimDailyLbl = s.dailyClaimed ? "✓ DONE"
						: (dailyDone ? "CLAIM!" : SystemQuestClientController.formatSeconds(liveDawn));
				drawInteractiveButton(c, x + w - 70.0F, y + 3.5F, 64.0F, 13.0F, claimDailyLbl,
						dailyAcc, dailyDone && !s.dailyClaimed, () -> {
							playChime(client, 1.42F);
							sendAction("system_claim_daily", new JsonObject());
						});

				drawCompactQuestRow(c, x + 8.0F, y + 20.0F, w - 16.0F, s.dailyLabelA, s.dailyRun, s.dailyRunGoal, s.dailyUnitA, dailyAcc);
				drawCompactQuestRow(c, x + 8.0F, y + 35.5F, w - 16.0F, s.dailyLabelB, s.dailyKills, s.dailyKillsGoal, s.dailyUnitB, dailyAcc);
				drawCompactQuestRow(c, x + 8.0F, y + 51.0F, w - 16.0F, s.dailyLabelC, s.dailyMine, s.dailyMineGoal, s.dailyUnitC, dailyAcc);
				y += dailyH + 4.0F;
			}
		}
		itemIdx++;

		// Item B: Rotating Hunter Bounty Contract Card (Unlimited repeatable side-contracts!)
		if (itemIdx >= scrollRow) {
			boolean bountyDone = s.bountyProg >= s.bountyGoal;
			int rarityAcc = switch (s.bountyRarity) {
				case 3 -> SystemQuestClientController.HOLO_GOLD;
				case 2 -> SystemQuestClientController.HOLO_VIOLET;
				case 1 -> SystemQuestClientController.HOLO_CYAN_NEON;
				default -> SystemQuestClientController.HOLO_CYAN_ICE;
			};
			int bountyAcc = bountyDone ? SystemQuestClientController.HOLO_EMERALD : rarityAcc;
			float bountyH = 44.0F;
			if (y + bountyH <= bottomLimit) {
				c.drawCard(x, y, w, bountyH, bountyAcc, false);
				String rName = SystemQuestFeature.BOUNTY_RARITY_NAMES[MathHelper.clamp(s.bountyRarity, 0, 3)];
				String bHead = "[ BOUNTY · " + rName + " ]  " + s.bountyTitle + "  (+" + s.bountyGold + "G · +" + s.bountySp + "SP)";
				c.drawText(c.tr.trimToWidth(bHead, (int) w - 132), x + 8.0F, y + 5.0F, rarityAcc);

				drawInteractiveButton(c, x + w - 122.0F, y + 3.5F, 48.0F, 13.0F, "⟳ 40G",
						SystemQuestClientController.HOLO_CYAN_SOFT, s.systemCoins >= 40L, () -> {
							playClick(client, 1.22F);
							sendAction("system_reroll_bounty", new JsonObject());
						});

				drawInteractiveButton(c, x + w - 70.0F, y + 3.5F, 64.0F, 13.0F,
						bountyDone ? "CLAIM!" : "CONTRACT",
						bountyAcc, bountyDone, () -> {
							playChime(client, 1.44F);
							sendAction("system_claim_bounty", new JsonObject());
						});

				drawCompactQuestRow(c, x + 8.0F, y + 23.0F, w - 16.0F, s.bountyObj, s.bountyProg, s.bountyGoal, s.bountyUnit, bountyAcc);
				y += bountyH + 4.0F;
			}
		}
		itemIdx++;

		// Item C: Multi-Branch Main Scenario Card
		if (itemIdx >= scrollRow) {
			SystemQuestFeature.ScenarioDef def = SystemQuestFeature.getMainScenarioDef(s.mainChapter, s.mainVariant);
			boolean mainDone = s.mainProgA >= def.goalA() && (def.goalB() <= 0 || s.mainProgB >= def.goalB());
			int mainAcc = mainDone ? SystemQuestClientController.HOLO_GOLD : SystemQuestClientController.HOLO_CYAN_SOFT;
			float mainH = def.goalB() > 0 ? 70.0F : 55.0F;
			if (y + mainH <= bottomLimit) {
				c.drawCard(x, y, w, mainH, mainAcc, false);
				c.drawText("[ MAIN SCENARIO ]  " + c.tr.trimToWidth(def.title(), (int) w - 114), x + 8.0F, y + 5.0F, mainAcc);

				drawInteractiveButton(c, x + w - 98.0F, y + 3.5F, 92.0F, 13.0F,
						mainDone ? "CLAIM CHAPTER!" : ("+" + def.goldReward() + "G · +" + def.spReward() + "SP"),
						mainAcc, mainDone, () -> {
							playChime(client, 1.38F);
							sendAction("system_claim_main", new JsonObject());
						});

				c.drawText(c.tr.trimToWidth(def.lore(), (int) w - 16), x + 8.0F, y + 19.5F, SystemQuestClientController.HOLO_TEXT_MUTED);
				drawCompactQuestRow(c, x + 8.0F, y + 34.0F, w - 16.0F, def.objALabel(), s.mainProgA, def.goalA(), "", mainAcc);
				if (def.goalB() > 0) {
					drawCompactQuestRow(c, x + 8.0F, y + 49.5F, w - 16.0F, def.objBLabel(), s.mainProgB, def.goalB(), "", mainAcc);
				}
				y += mainH + 4.0F;
			}
		}

		// Item D: Mystery Box Quick-Opener Row (when space permits on current scroll page)
		if (y + 20.0F <= bottomLimit) {
			float halfW = (w - 6.0F) * 0.5F;
			drawInteractiveButton(c, x, y, halfW, 20.0F,
					"Open Blessed Box (" + s.systemBlessedBoxes + ")", SystemQuestClientController.HOLO_CYAN_NEON, s.systemBlessedBoxes > 0, () -> {
						playChime(client, 1.35F);
						JsonObject p = new JsonObject();
						p.addProperty("tier", "blessed");
						sendAction("system_open_box", p);
					});
			drawInteractiveButton(c, x + halfW + 6.0F, y, halfW, 20.0F,
					"Open Sovereign Box (" + s.systemSovereignBoxes + ")", SystemQuestClientController.HOLO_VIOLET, s.systemSovereignBoxes > 0, () -> {
						playChime(client, 1.48F);
						JsonObject p = new JsonObject();
						p.addProperty("tier", "sovereign");
						sendAction("system_open_box", p);
					});
		}
	}

	private static void drawCompactQuestRow(
			HoloCanvas3D c,
			float x,
			float y,
			float w,
			String label,
			int cur,
			int goal,
			String unit,
			int accent
	) {
		c.drawText("· " + label, x, y, SystemQuestClientController.HOLO_TEXT_WHITE);
		String stat = cur + "/" + goal + unit;
		c.drawText(stat, x + w - c.tr.getWidth(stat), y, cur >= goal ? SystemQuestClientController.HOLO_EMERALD : SystemQuestClientController.HOLO_CYAN_ICE);
		float ratio = goal <= 0 ? 1.0F : (cur / (float) goal);
		c.drawProgressBar(x, y + 10.0F, w, 4.0F, ratio, cur >= goal ? SystemQuestClientController.HOLO_EMERALD : accent);
	}

	private static void buildShadowsTab3D(MinecraftClient client, HoloCanvas3D c, ClientStateSnapshot s, float x, float y, float w, float h) {
		String ariseKey = HardcoreToolsClient.getKeyLabel(HardcoreToolsClient.shadowAriseKey, "Z");
		long elapsedSec = Math.max(0L, (System.currentTimeMillis() - s.systemSyncTimestampMs) / 1000L);

		// Top Monarch Army Control Bar
		c.drawCard(x, y, w, 34.0F, SystemQuestClientController.HOLO_VIOLET, false);
		c.drawText("« SHADOW ARMY »   " + s.shadowArmy.size() + " / " + s.maxShadows + " Soldiers",
				x + 8.0F, y + 6.0F, SystemQuestClientController.HOLO_VIOLET);
		c.drawText("Slay monsters & press [" + ariseKey + "] near their soul to command « ARISE »!",
				x + 8.0F, y + 19.0F, SystemQuestClientController.HOLO_TEXT_MUTED);

		String toggleLabel = s.shadowsSummoned ? ("RECALL [" + ariseKey + "]") : ("SUMMON [" + ariseKey + "]");
		drawInteractiveButton(c, x + w - 104.0F, y + 8.0F, 96.0F, 18.0F, toggleLabel,
				s.shadowsSummoned ? SystemQuestClientController.HOLO_EMERALD : SystemQuestClientController.HOLO_VIOLET,
				!s.shadowArmy.isEmpty(), () -> {
					playChime(client, s.shadowsSummoned ? 0.90F : 1.32F);
					sendAction("system_toggle_shadows", new JsonObject());
				});
		y += 40.0F;

		if (s.shadowArmy.isEmpty()) {
			c.drawCard(x, y, w, h - 44.0F, SystemQuestClientController.HOLO_CYAN_SOFT, false);
			float cy = y + (h - 44.0F) * 0.5F - 22.0F;
			c.drawCenteredText("« NO SHADOW SOLDIERS EXTRACTED YET »", x + w * 0.5F, cy, SystemQuestClientController.HOLO_VIOLET);
			c.drawCenteredText("1. Defeat any hostile monster or Boss (Zombie, Skeleton, Blaze, Warden, Wither...).",
					x + w * 0.5F, cy + 16.0F, SystemQuestClientController.HOLO_TEXT_WHITE);
			c.drawCenteredText("2. Walk up to the floating 3D Shadow Soul and press [" + ariseKey + "] to command « ARISE »!",
					x + w * 0.5F, cy + 29.0F, SystemQuestClientController.HOLO_CYAN_ICE);
			c.drawCenteredText("3. Extracted Shadows fight loyally, scale with your Level, and never burn in sunlight.",
					x + w * 0.5F, cy + 42.0F, SystemQuestClientController.HOLO_TEXT_MUTED);
			return;
		}

		int maxStart = Math.max(0, s.shadowArmy.size() - 3);
		int startIdx = MathHelper.clamp(SystemQuestClientController.getShadowScrollRow(), 0, maxStart);

		if (s.shadowArmy.size() > 3) {
			c.drawText("Showing " + (startIdx + 1) + "-" + Math.min(s.shadowArmy.size(), startIdx + 3) + " of " + s.shadowArmy.size(),
					x + 2.0F, y + 1.0F, SystemQuestClientController.HOLO_TEXT_MUTED);
			drawInteractiveButton(c, x + w - 56.0F, y - 1.0F, 25.0F, 12.0F, "▲", SystemQuestClientController.HOLO_VIOLET, startIdx > 0, () -> {
				playClick(client, 1.15F);
				SystemQuestClientController.setShadowScrollRow(startIdx - 1);
			});
			drawInteractiveButton(c, x + w - 27.0F, y - 1.0F, 25.0F, 12.0F, "▼", SystemQuestClientController.HOLO_VIOLET, startIdx < maxStart, () -> {
				playClick(client, 1.15F);
				SystemQuestClientController.setShadowScrollRow(startIdx + 1);
			});
			y += 14.0F;
		}

		float rowH = 42.0F;
		int endIdx = Math.min(s.shadowArmy.size(), startIdx + 3);
		for (int i = startIdx; i < endIdx; i++) {
			ClientStateSnapshot.ShadowSoldierItem sol = s.shadowArmy.get(i);
			int gradeCol = switch (sol.grade) {
				case "Commander" -> SystemQuestClientController.HOLO_VIOLET;
				case "Knight" -> SystemQuestClientController.HOLO_CYAN_NEON;
				case "Elite" -> SystemQuestClientController.HOLO_CYAN_SOFT;
				default -> SystemQuestClientController.HOLO_CYAN_ICE;
			};
			c.drawCard(x, y, w, rowH, gradeCol, false);
			c.drawText("« Shadow " + sol.name + " »   [" + sol.grade + "]", x + 8.0F, y + 6.0F, gradeCol);

			int liveRegen = Math.max(0, sol.regenSecs - (int) elapsedSec);
			String stateStr;
			int stateCol;
			if (!s.shadowsSummoned) {
				stateStr = "○ RECALLED IN SHADOW";
				stateCol = SystemQuestClientController.HOLO_TEXT_MUTED;
			} else if (liveRegen > 0) {
				stateStr = "⟳ MANA REGEN (" + liveRegen + "s)";
				stateCol = SystemQuestClientController.HOLO_GOLD;
			} else {
				stateStr = "● SUMMONED & GUARDING";
				stateCol = SystemQuestClientController.HOLO_EMERALD;
			}
			c.drawText(stateStr + "   ·   Kills: " + sol.kills, x + 8.0F, y + 21.0F, stateCol);

			final String targetUid = sol.uid;
			drawInteractiveButton(c, x + w - 74.0F, y + 12.0F, 66.0F, 17.0F, "DISMISS",
					SystemQuestClientController.HOLO_URGENT_RED, true, () -> {
						playClick(client, 0.85F);
						JsonObject p = new JsonObject();
						p.addProperty("uid", targetUid);
						sendAction("system_dismiss_shadow", p);
					});
			y += rowH + 5.0F;
		}
	}

	private static void buildSkillsAndTitlesTab3D(MinecraftClient client, HoloCanvas3D c, ClientStateSnapshot s, float x, float y, float w, float h) {
		String skillKey = HardcoreToolsClient.getKeyLabel(HardcoreToolsClient.hunterSkillKey, "X");
		long elapsedSec = Math.max(0L, (System.currentTimeMillis() - s.systemSyncTimestampMs) / 1000L);
		int liveCd = Math.max(0, s.runeCooldownSecs - (int) elapsedSec);

		// Section 1: Active Rune Skills [X] (2×2 Compact Grid)
		String cdText = liveCd > 0 ? ("Cooldown: " + liveCd + "s") : "READY";
		c.drawText("HUNTER RUNE SKILLS  —  Cast Key: [" + skillKey + "]  (" + cdText + ")",
				x + 2.0F, y + 1.0F, SystemQuestClientController.HOLO_VIOLET);
		y += 13.0F;

		float colGap = 6.0F;
		float cardW = (w - colGap) * 0.5F;
		float runeH = 38.0F;
		List<SystemQuestFeature.RuneDef> runes = SystemQuestFeature.RUNE_DEFS;
		for (int i = 0; i < runes.size(); i++) {
			SystemQuestFeature.RuneDef r = runes.get(i);
			int col = i % 2;
			int row = i / 2;
			float rx = x + col * (cardW + colGap);
			float ry = y + row * (runeH + 4.0F);

			boolean unlocked = s.unlockedRunes.contains(r.id()) || s.systemLevel >= r.unlockLevel();
			boolean equipped = r.id().equals(s.equippedRuneId);
			int acc = equipped ? SystemQuestClientController.HOLO_VIOLET
					: (unlocked ? SystemQuestClientController.HOLO_CYAN_NEON : SystemQuestClientController.HOLO_TEXT_MUTED);

			c.drawCard(rx, ry, cardW, runeH, acc, false);
			c.drawText("« " + r.name() + " »", rx + 6.0F, ry + 4.5F,
					unlocked ? SystemQuestClientController.HOLO_TEXT_WHITE : SystemQuestClientController.HOLO_TEXT_MUTED);
			c.drawText(c.tr.trimToWidth(r.desc(), (int) cardW - 68), rx + 6.0F, ry + 16.5F, SystemQuestClientController.HOLO_TEXT_MUTED);
			c.drawText("CD " + r.cooldownSecs() + "s", rx + 6.0F, ry + 27.0F, SystemQuestClientController.HOLO_CYAN_ICE);

			String btnLbl = equipped ? ("✓ [" + skillKey + "]")
					: (unlocked ? "EQUIP" : ("Lv." + r.unlockLevel() + "/Shop"));
			final String rid = r.id();
			drawInteractiveButton(c, rx + cardW - 60.0F, ry + 21.0F, 54.0F, 13.0F, btnLbl, acc,
					unlocked && !equipped, () -> {
						playChime(client, 1.32F);
						JsonObject p = new JsonObject();
						p.addProperty("id", rid);
						sendAction("system_equip_rune", p);
					});
		}
		y += 2 * (runeH + 4.0F) + 4.0F;

		// Section 2: Secret [ TITLES ] Collection (Scrollable 2 rows)
		List<SystemQuestFeature.TitleDef> titles = SystemQuestFeature.TITLE_DEFS;
		int maxTitleStart = Math.max(0, titles.size() - 2);
		int tStart = MathHelper.clamp(SystemQuestClientController.getTitleScrollRow(), 0, maxTitleStart);

		c.drawText("SECRET [ TITLES ] COLLECTION  (" + s.unlockedTitles.size() + "/" + titles.size() + " Unlocked)",
				x + 2.0F, y + 2.0F, SystemQuestClientController.HOLO_GOLD);
		drawInteractiveButton(c, x + w - 56.0F, y, 25.0F, 12.0F, "▲", SystemQuestClientController.HOLO_GOLD, tStart > 0, () -> {
			playClick(client, 1.15F);
			SystemQuestClientController.setTitleScrollRow(tStart - 1);
		});
		drawInteractiveButton(c, x + w - 27.0F, y, 25.0F, 12.0F, "▼", SystemQuestClientController.HOLO_GOLD, tStart < maxTitleStart, () -> {
			playClick(client, 1.15F);
			SystemQuestClientController.setTitleScrollRow(tStart + 1);
		});
		y += 15.0F;

		float titleRowH = 34.0F;
		int tEnd = Math.min(titles.size(), tStart + 2);
		for (int i = tStart; i < tEnd; i++) {
			SystemQuestFeature.TitleDef td = titles.get(i);
			boolean unlocked = s.unlockedTitles.contains(td.id()) || "awakened_one".equals(td.id());
			boolean active = td.id().equals(s.activeTitleId);
			int acc = active ? SystemQuestClientController.HOLO_GOLD
					: (unlocked ? SystemQuestClientController.HOLO_CYAN_SOFT : SystemQuestClientController.HOLO_TEXT_MUTED);

			c.drawCard(x, y, w, titleRowH, acc, false);
			String nameText = unlocked ? ("« " + td.name() + " »") : "« ??? Secret Title »";
			String subText = unlocked ? ("Passive: " + td.bonusDesc()) : ("Unlock Hint: " + td.secretHint());
			c.drawText(nameText, x + 8.0F, y + 5.0F, unlocked ? SystemQuestClientController.HOLO_GOLD : SystemQuestClientController.HOLO_TEXT_MUTED);
			c.drawText(c.tr.trimToWidth(subText, (int) w - 88), x + 8.0F, y + 18.0F,
					unlocked ? SystemQuestClientController.HOLO_TEXT_WHITE : SystemQuestClientController.HOLO_TEXT_MUTED);

			String btnLbl = active ? "✓ ACTIVE" : (unlocked ? "EQUIP" : "LOCKED");
			final String tid = td.id();
			drawInteractiveButton(c, x + w - 74.0F, y + 9.5F, 66.0F, 15.0F, btnLbl, acc,
					unlocked && !active, () -> {
						playChime(client, 1.35F);
						JsonObject p = new JsonObject();
						p.addProperty("id", tid);
						sendAction("system_equip_title", p);
					});
			y += titleRowH + 4.0F;
		}
	}

	private static void buildStoreTab3D(MinecraftClient client, HoloCanvas3D c, ClientStateSnapshot s, float x, float y, float w, float h) {
		List<SystemQuestFeature.ShopEntry> entries = SystemQuestFeature.SHOP_ITEMS;
		int totalRows = (entries.size() + 1) / 2;
		int maxStartRow = Math.max(0, totalRows - 3);
		int startRow = MathHelper.clamp(SystemQuestClientController.getStoreScrollRow(), 0, maxStartRow);

		// Header + Paging Buttons
		c.drawText("SYSTEM ARTIFACT & SUPPLY STORE   (Scroll or Click ▲/▼)", x + 2.0F, y + 2.0F, SystemQuestClientController.HOLO_GOLD);
		drawInteractiveButton(c, x + w - 58.0F, y, 26.0F, 13.0F, "▲", SystemQuestClientController.HOLO_CYAN_NEON, startRow > 0, () -> {
			playClick(client, 1.15F);
			SystemQuestClientController.setStoreScrollRow(startRow - 1);
		});
		drawInteractiveButton(c, x + w - 28.0F, y, 26.0F, 13.0F, "▼", SystemQuestClientController.HOLO_CYAN_NEON, startRow < maxStartRow, () -> {
			playClick(client, 1.15F);
			SystemQuestClientController.setStoreScrollRow(startRow + 1);
		});
		y += 17.0F;

		// 3 Visible Rows × 2 Columns (6 items per page — 100% clean inside 3D frame!)
		float colGap = 6.0F;
		float cardW = (w - colGap) * 0.5F;
		float cardH = 44.0F;

		int startIdx = startRow * 2;
		int endIdx = Math.min(entries.size(), startIdx + 6);
		for (int idx = startIdx; idx < endIdx; idx++) {
			SystemQuestFeature.ShopEntry entry = entries.get(idx);
			int local = idx - startIdx;
			int col = local % 2;
			int row = local / 2;
			float cx = x + col * (cardW + colGap);
			float cy = y + row * (cardH + 5.0F);

			boolean alreadyOwned = ("rune_quicksilver".equals(entry.id()) && (s.unlockedRunes.contains("quicksilver") || s.systemLevel >= 10))
					|| ("rune_stealth".equals(entry.id()) && (s.unlockedRunes.contains("stealth") || s.systemLevel >= 18))
					|| ("rune_rulers".equals(entry.id()) && (s.unlockedRunes.contains("rulers_authority") || s.systemLevel >= 25));
			boolean canAfford = !alreadyOwned && s.systemCoins >= entry.price();
			int acc = alreadyOwned ? SystemQuestClientController.HOLO_EMERALD
					: (canAfford ? SystemQuestClientController.HOLO_CYAN_NEON : SystemQuestClientController.HOLO_TEXT_MUTED);
			c.drawCard(cx, cy, cardW, cardH, acc, false);

			String title = entry.count() > 1 ? (entry.name() + " ×" + entry.count()) : entry.name();
			c.drawText(c.tr.trimToWidth(title, (int) cardW - 14), cx + 7.0F, cy + 5.0F, SystemQuestClientController.HOLO_TEXT_WHITE);
			c.drawText(c.tr.trimToWidth(entry.desc(), (int) cardW - 70), cx + 7.0F, cy + 17.0F, SystemQuestClientController.HOLO_TEXT_MUTED);

			String priceStr = alreadyOwned ? "OWNED ✓" : (entry.price() + "G");
			drawInteractiveButton(c, cx + cardW - 58.0F, cy + 26.0F, 52.0F, 14.0F, priceStr,
					alreadyOwned ? SystemQuestClientController.HOLO_EMERALD
							: (canAfford ? SystemQuestClientController.HOLO_GOLD : SystemQuestClientController.HOLO_TEXT_MUTED),
					canAfford, () -> {
						playClick(client, 1.25F);
						JsonObject p = new JsonObject();
						p.addProperty("item", entry.id());
						sendAction("system_buy", p);
					});
		}

		// Bottom Mystery Box Quick Bar
		float boxY = y + 3 * (cardH + 5.0F) + 1.0F;
		if (boxY + 20.0F <= 56.0F + h + 4.0F) {
			float halfW = (w - 6.0F) * 0.5F;
			drawInteractiveButton(c, x, boxY, halfW, 19.0F,
					"Open Blessed Box (" + s.systemBlessedBoxes + ")", SystemQuestClientController.HOLO_CYAN_NEON, s.systemBlessedBoxes > 0, () -> {
						playChime(client, 1.35F);
						JsonObject p = new JsonObject();
						p.addProperty("tier", "blessed");
						sendAction("system_open_box", p);
					});
			drawInteractiveButton(c, x + halfW + 6.0F, boxY, halfW, 19.0F,
					"Open Sovereign Box (" + s.systemSovereignBoxes + ")", SystemQuestClientController.HOLO_VIOLET, s.systemSovereignBoxes > 0, () -> {
						playChime(client, 1.48F);
						JsonObject p = new JsonObject();
						p.addProperty("tier", "sovereign");
						sendAction("system_open_box", p);
					});
		}
	}

	private static void drawInteractiveButton(
			HoloCanvas3D c,
			float x,
			float y,
			float w,
			float h,
			String label,
			int accentColor,
			boolean enabled,
			Runnable onClick
	) {
		boolean hovered = cursorHitsPanel && hoverUiX >= x && hoverUiX <= x + w && hoverUiY >= y && hoverUiY <= y + h;
		c.drawButton(x, y, w, h, label, accentColor, hovered, enabled);
		if (enabled && onClick != null) {
			ACTIVE_HIT_ZONES.add(new HitZone(x, y, w, h, onClick));
		}
	}

	private static boolean hasClaimableQuest(ClientStateSnapshot s) {
		boolean dailyReady = !s.dailyClaimed
				&& s.dailyRun >= s.dailyRunGoal
				&& s.dailyKills >= s.dailyKillsGoal
				&& s.dailyMine >= s.dailyMineGoal;
		boolean bountyReady = s.bountyProg >= s.bountyGoal;
		SystemQuestFeature.ScenarioDef def = SystemQuestFeature.getMainScenarioDef(s.mainChapter, s.mainVariant);
		boolean mainReady = s.mainProgA >= def.goalA() && (def.goalB() <= 0 || s.mainProgB >= def.goalB());
		return dailyReady || bountyReady || mainReady || s.systemBlessedBoxes > 0 || s.systemSovereignBoxes > 0;
	}

	// =========================================================================
	// 3D Plane Basis, Wall-Clearance Raycast & 3D Cursor Unprojection
	// =========================================================================

	private record PlaneBasis(Vec3d originTopLeft, Vec3d right, Vec3d down, Vec3d normal) {
	}

	private static PlaneBasis computePlaneBasis(
			Vec3d center,
			float panelYawDeg,
			float panelPitchDeg,
			float panelW,
			float panelH,
			float pixelScale
	) {
		// Exact match with:
		//   M = Translate(center) * Ry(180 - yaw) * Rx(-pitch) * Scale(s, -s, s) * Translate(-W/2, -H/2, 0)
		double theta = Math.toRadians(180.0D - panelYawDeg);
		double alpha = Math.toRadians(-panelPitchDeg);
		double cosT = Math.cos(theta);
		double sinT = Math.sin(theta);
		double cosA = Math.cos(alpha);
		double sinA = Math.sin(alpha);

		// Local +X -> Rx(-pitch): (1, 0, 0) -> Ry(180 - yaw): (cosT, 0, -sinT)
		Vec3d axisRight = new Vec3d(cosT, 0.0D, -sinT);

		// Local +Y -> Scale(s, -s, s) flips Y to (0, -1, 0) -> Rx(alpha): (0, -cosA, -sinA)
		// -> Ry(theta): (-sinA * sinT, -cosA, -sinA * cosT)
		Vec3d axisDown = new Vec3d(-sinA * sinT, -cosA, -sinA * cosT);

		// Local +Z (front normal toward player) -> Rx(alpha): (0, -sinA, cosA)
		// -> Ry(theta): (cosA * sinT, -sinA, cosA * cosT)
		Vec3d normal = new Vec3d(cosA * sinT, -sinA, cosA * cosT);

		Vec3d originTopLeft = center
				.subtract(axisRight.multiply(panelW * 0.5D * pixelScale))
				.subtract(axisDown.multiply(panelH * 0.5D * pixelScale));

		return new PlaneBasis(originTopLeft, axisRight, axisDown, normal);
	}

	private static void updateCursorRaycast(
			MinecraftClient client,
			Vec3d camPos,
			PlaneBasis basis,
			float panelW,
			float panelH,
			float pixelScale
	) {
		Window win = client.getWindow();
		Camera camera = client.gameRenderer.getCamera();
		if (win == null || camera == null || win.getWidth() <= 0 || win.getHeight() <= 0) {
			cursorHitsPanel = false;
			return;
		}

		double normX = client.mouse.getX() / (double) win.getWidth();
		double normY = client.mouse.getY() / (double) win.getHeight();
		double ndcX = normX * 2.0D - 1.0D;
		double ndcY = 1.0D - normY * 2.0D;

		double aspect = (double) win.getFramebufferWidth() / (double) Math.max(1, win.getFramebufferHeight());
		double tanHalfFov = Math.tan(Math.toRadians(lastRenderedFovDeg * 0.5D));

		Vector3fc f = camera.getHorizontalPlane();
		Vector3fc u = camera.getVerticalPlane();
		Vec3d forward = new Vec3d(f.x(), f.y(), f.z());
		Vec3d up = new Vec3d(u.x(), u.y(), u.z());
		Vec3d right = forward.crossProduct(up).normalize();

		Vec3d rayDir = forward
				.add(right.multiply(ndcX * aspect * tanHalfFov))
				.add(up.multiply(ndcY * tanHalfFov))
				.normalize();

		double denom = rayDir.dotProduct(basis.normal);
		if (Math.abs(denom) < 1.0E-5D) {
			cursorHitsPanel = false;
			return;
		}

		double t = basis.originTopLeft.subtract(camPos).dotProduct(basis.normal) / denom;
		if (t <= 0.03D || t > 16.0D) {
			cursorHitsPanel = false;
			return;
		}

		Vec3d hitPos = camPos.add(rayDir.multiply(t));
		Vec3d rel = hitPos.subtract(basis.originTopLeft);
		float uiX = (float) (rel.dotProduct(basis.right) / pixelScale);
		float uiY = (float) (rel.dotProduct(basis.down) / pixelScale);

		hoverUiX = uiX;
		hoverUiY = uiY;
		cursorHitsPanel = uiX >= -2.0F && uiX <= panelW + 2.0F && uiY >= -2.0F && uiY <= panelH + 2.0F;
	}

	private static double computeSafeDistance(
			MinecraftClient client,
			Vec3d eyePos,
			Vec3d forwardHoriz,
			double desiredDist,
			double halfWorldWidth
	) {
		Vec3d right = new Vec3d(-forwardHoriz.z, 0.0D, forwardHoriz.x);
		double dCenter = computeSafeSingleRay(client, eyePos, forwardHoriz, desiredDist);

		Vec3d leftTarget = forwardHoriz.multiply(desiredDist).subtract(right.multiply(halfWorldWidth * 0.85D));
		double leftLen = leftTarget.length();
		double dLeft = computeSafeSingleRay(client, eyePos, leftTarget.multiply(1.0D / leftLen), leftLen) * (desiredDist / leftLen);

		Vec3d rightTarget = forwardHoriz.multiply(desiredDist).add(right.multiply(halfWorldWidth * 0.85D));
		double rightLen = rightTarget.length();
		double dRight = computeSafeSingleRay(client, eyePos, rightTarget.multiply(1.0D / rightLen), rightLen) * (desiredDist / rightLen);

		return MathHelper.clamp(Math.min(dCenter, Math.min(dLeft, dRight)), 0.24D, desiredDist);
	}

	private static double computeSafeSingleRay(MinecraftClient client, Vec3d start, Vec3d unitDir, double maxDist) {
		if (client.world == null || client.player == null) return maxDist;
		Vec3d end = start.add(unitDir.multiply(maxDist + 0.10D));
		BlockHitResult hit = client.world.raycast(new RaycastContext(
				start,
				end,
				RaycastContext.ShapeType.COLLIDER,
				RaycastContext.FluidHandling.NONE,
				client.player
		));
		if (hit.getType() == HitResult.Type.MISS) {
			return maxDist;
		}
		double hitDist = start.distanceTo(hit.getPos());
		return MathHelper.clamp(hitDist - 0.10D, 0.24D, maxDist);
	}

	private static Vec3d yawToForward(float yawDeg) {
		double rad = Math.toRadians(yawDeg);
		return new Vec3d(-Math.sin(rad), 0.0D, Math.cos(rad));
	}

	private static float lerpAngleDeg(float current, float target, float delta) {
		return current + MathHelper.wrapDegrees(target - current) * MathHelper.clamp(delta, 0.0F, 1.0F);
	}

	private static void sendAction(String action, JsonObject payload) {
		if (ClientPlayNetworking.canSend(HardcoreNetworking.ActionC2SPayload.ID)) {
			ClientPlayNetworking.send(new HardcoreNetworking.ActionC2SPayload(action, payload.toString()));
		}
	}

	private static void playClick(MinecraftClient client, float pitch) {
		if (client != null && client.getSoundManager() != null) {
			client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, pitch));
		}
	}

	private static void playChime(MinecraftClient client, float pitch) {
		if (client != null && client.getSoundManager() != null) {
			client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, pitch));
		}
	}

	private static int withAlpha(int argb, float alphaMult) {
		return SystemQuestClientController.withAlpha(argb, alphaMult);
	}

	// =========================================================================
	// Batched 3D Hologram Canvas (Translucent Glass + Additive Neon + 3D Text)
	// =========================================================================

	private static final class HoloCanvas3D {
		final TextRenderer tr;
		final float zSign;
		final float panelWidth;

		private final List<QuadCmd> bgQuads = new ArrayList<>();
		private final List<QuadCmd> cardQuads = new ArrayList<>();
		private final List<QuadCmd> fgQuads = new ArrayList<>();
		private final List<QuadCmd> glowQuads = new ArrayList<>();
		private final List<QuadCmd> iconQuads = new ArrayList<>();
		private final List<TextCmd> texts = new ArrayList<>();

		HoloCanvas3D(TextRenderer tr, float zSign, float panelWidth) {
			this.tr = tr;
			this.zSign = zSign;
			this.panelWidth = panelWidth;
		}

		void fillBg(float x0, float y0, float x1, float y1, int argb) {
			bgQuads.add(new QuadCmd(x0, y0, x1, y1, 0.0F, argb, argb, argb, argb, 0.0F, 0.0F, 1.0F, 1.0F));
		}

		void fillBgGradient(float x0, float y0, float x1, float y1, int topArgb, int botArgb) {
			bgQuads.add(new QuadCmd(x0, y0, x1, y1, 0.0F, topArgb, botArgb, botArgb, topArgb, 0.0F, 0.0F, 1.0F, 1.0F));
		}

		void fillCard(float x0, float y0, float x1, float y1, int argb) {
			cardQuads.add(new QuadCmd(x0, y0, x1, y1, 0.55F * zSign, argb, argb, argb, argb, 0.0F, 0.0F, 1.0F, 1.0F));
		}

		void fillFg(float x0, float y0, float x1, float y1, int argb) {
			fgQuads.add(new QuadCmd(x0, y0, x1, y1, 1.05F * zSign, argb, argb, argb, argb, 0.0F, 0.0F, 1.0F, 1.0F));
		}

		void fillGlow(float x0, float y0, float x1, float y1, float zUnits, int argb) {
			glowQuads.add(new QuadCmd(x0, y0, x1, y1, zUnits * zSign, argb, argb, argb, argb, 0.0F, 0.0F, 1.0F, 1.0F));
		}

		void fillGlowGradV(float x0, float y0, float x1, float y1, float zUnits, int topArgb, int botArgb) {
			glowQuads.add(new QuadCmd(x0, y0, x1, y1, zUnits * zSign, topArgb, botArgb, botArgb, topArgb, 0.0F, 0.0F, 1.0F, 1.0F));
		}

		void drawIcon(float x, float y, float w, float h) {
			iconQuads.add(new QuadCmd(x, y, x + w, y + h, 1.25F * zSign, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0.0F, 0.0F, 1.0F, 1.0F));
		}

		void drawText(String str, float x, float y, int color) {
			if (str == null || str.isEmpty()) return;
			float pw = tr.getWidth(str);
			texts.add(new TextCmd(x, y, pw, Text.literal(str).asOrderedText(), color, true));
		}

		void drawCenteredText(String str, float cx, float y, int color) {
			if (str == null || str.isEmpty()) return;
			float pw = tr.getWidth(str);
			float x = cx - pw * 0.5F;
			texts.add(new TextCmd(x, y, pw, Text.literal(str).asOrderedText(), color, true));
		}

		void drawWindowFrame(float x, float y, float w, float h, int accentColor, float alpha, boolean scanlines) {
			// Outer additive cyan corona bloom in 3D air
			int glowEdge = withAlpha(accentColor, 0.24F * alpha);
			int glowZero = withAlpha(accentColor, 0.0F);
			fillGlowGradV(x - 3.0F, y - 5.0F, x + w + 3.0F, y, -0.25F, glowZero, glowEdge);
			fillGlowGradV(x - 3.0F, y + h, x + w + 3.0F, y + h + 5.0F, -0.25F, glowEdge, glowZero);

			// Translucent deep cyan-navy glass plane
			fillBgGradient(x, y, x + w, y + h,
					withAlpha(0xDC040E1D, alpha),
					withAlpha(0xE6081C36, alpha));

			// Subtle sweeping hologram scanbar
			if (scanlines && h >= 18.0F) {
				int scanCol = withAlpha(accentColor, 0.055F * alpha);
				for (float sy = y + 4.0F; sy < y + h - 3.0F; sy += 6.0F) {
					fillCard(x + 2.0F, sy, x + w - 2.0F, sy + 0.9F, scanCol);
				}
				float sweepPhase = (System.currentTimeMillis() % 3200L) / 3200.0F;
				float sweepY = y + 2.0F + (h - 6.0F) * sweepPhase;
				fillGlow(x + 2.0F, sweepY, x + w - 2.0F, Math.min(y + h - 2.0F, sweepY + 2.2F), 0.35F,
						withAlpha(accentColor, 0.16F * alpha));
			}

			// Neon border + inner inset frame
			int bMain = withAlpha(accentColor, 0.90F * alpha);
			int bInner = withAlpha(SystemQuestClientController.HOLO_CYAN_ICE, 0.25F * alpha);
			fillFg(x, y, x + w, y + 1.1F, bMain);
			fillFg(x, y + h - 1.1F, x + w, y + h, bMain);
			fillFg(x, y, x + 1.1F, y + h, bMain);
			fillFg(x + w - 1.1F, y, x + w, y + h, bMain);

			if (w > 12.0F && h > 12.0F) {
				fillFg(x + 2.5F, y + 2.5F, x + w - 2.5F, y + 3.2F, bInner);
				fillFg(x + 2.5F, y + h - 3.2F, x + w - 2.5F, y + h - 2.5F, bInner);
			}

			// Glowing Manhwa L-shaped corner brackets
			float len = Math.min(11.0F, Math.min(w, h) * 0.30F);
			int cornerCol = withAlpha(0xFFE6FFFF, alpha);
			// TL
			fillGlow(x - 1.0F, y - 1.0F, x + len, y + 1.2F, 1.30F, cornerCol);
			fillGlow(x - 1.0F, y - 1.0F, x + 1.2F, y + len, 1.30F, cornerCol);
			// TR
			fillGlow(x + w - len, y - 1.0F, x + w + 1.0F, y + 1.2F, 1.30F, cornerCol);
			fillGlow(x + w - 1.2F, y - 1.0F, x + w + 1.0F, y + len, 1.30F, cornerCol);
			// BL
			fillGlow(x - 1.0F, y + h - 1.2F, x + len, y + h + 1.0F, 1.30F, cornerCol);
			fillGlow(x - 1.0F, y + h - len, x + 1.2F, y + h + 1.0F, 1.30F, cornerCol);
			// BR
			fillGlow(x + w - len, y + h - 1.2F, x + w + 1.0F, y + h + 1.0F, 1.30F, cornerCol);
			fillGlow(x + w - 1.2F, y + h - len, x + w + 1.0F, y + h + 1.0F, 1.30F, cornerCol);
		}

		void drawCard(float x, float y, float w, float h, int accentColor, boolean hovered) {
			fillCard(x, y, x + w, y + h, hovered ? 0xD80F2A4C : 0xC4081A31);
			fillFg(x, y, x + w, y + 0.9F, withAlpha(accentColor, hovered ? 0.88F : 0.45F));
			fillFg(x, y + h - 0.9F, x + w, y + h, withAlpha(accentColor, hovered ? 0.68F : 0.28F));
			fillFg(x, y, x + 2.0F, y + h, withAlpha(accentColor, hovered ? 1.0F : 0.78F));
			fillFg(x + w - 0.9F, y, x + w, y + h, withAlpha(accentColor, 0.30F));
		}

		void drawButton(float x, float y, float w, float h, String label, int accentColor, boolean hovered, boolean enabled) {
			int bg = !enabled ? 0x8006101D : (hovered ? withAlpha(accentColor, 0.34F) : 0xC8081B33);
			int border = !enabled ? 0x48526D82 : (hovered ? 0xFFFFFFFF : withAlpha(accentColor, 0.86F));
			int textCol = !enabled ? 0xFF5D7A94 : (hovered ? 0xFFFFFFFF : SystemQuestClientController.HOLO_TEXT_WHITE);

			fillCard(x, y, x + w, y + h, bg);
			fillFg(x, y, x + w, y + 0.9F, border);
			fillFg(x, y + h - 0.9F, x + w, y + h, border);
			fillFg(x, y, x + 0.9F, y + h, border);
			fillFg(x + w - 0.9F, y, x + w, y + h, border);
			if (hovered && enabled) {
				fillGlow(x - 0.8F, y - 0.8F, x + w + 0.8F, y + h + 0.8F, 0.85F, withAlpha(accentColor, 0.30F));
			}

			drawCenteredText(label, x + w * 0.5F, y + (h - 8.0F) * 0.5F, textCol);
		}

		void drawProgressBar(float x, float y, float w, float h, float progress, int accentColor) {
			float clamped = MathHelper.clamp(progress, 0.0F, 1.0F);
			fillCard(x, y, x + w, y + h, 0xCC030A15);
			fillFg(x, y, x + w, y + 0.7F, withAlpha(accentColor, 0.35F));
			fillFg(x, y + h - 0.7F, x + w, y + h, withAlpha(accentColor, 0.25F));
			float fillW = (w - 1.6F) * clamped;
			if (fillW > 0.4F) {
				fillFg(x + 0.8F, y + 0.8F, x + 0.8F + fillW, y + h - 0.8F, withAlpha(accentColor, 0.92F));
				fillGlow(x + 0.8F, y + 0.8F, x + 0.8F + fillW, y + Math.min(h - 0.8F, 2.0F), 1.18F,
						withAlpha(0xFFFFFFFF, 0.42F));
			}
		}

		void flush(MatrixStack matrices, OrderedRenderCommandQueue queue) {
			RenderLayer glassLayer = RenderLayers.entityTranslucentEmissive(HOLO_WHITE_TEX);
			RenderLayer glowLayer = RenderLayers.eyes(HOLO_WHITE_TEX);

			submitQuadBatch(queue.getBatchingQueue(0), matrices, glassLayer, bgQuads, zSign);
			submitQuadBatch(queue.getBatchingQueue(1), matrices, glassLayer, cardQuads, zSign);
			submitQuadBatch(queue.getBatchingQueue(2), matrices, glassLayer, fgQuads, zSign);
			if (!iconQuads.isEmpty()) {
				submitQuadBatch(
						queue.getBatchingQueue(3),
						matrices,
						RenderLayers.entityTranslucentEmissive(SYSTEM_ICON_TEX),
						iconQuads,
						zSign
				);
			}
			if (!glowQuads.isEmpty()) {
				submitQuadBatch(queue.getBatchingQueue(3), matrices, glowLayer, glowQuads, zSign);
			}

			if (!texts.isEmpty()) {
				RenderCommandQueue textQueue = queue.getBatchingQueue(4);
				matrices.push();
				matrices.translate(0.0F, 0.0F, 1.48F * zSign);
				if (zSign < 0.0F) {
					// Viewed from behind the hologram (e.g. F5 Front View): flip winding so glyphs never cull
					// while authentically appearing mirrored from the back of the floating glass!
					matrices.translate(panelWidth, 0.0F, 0.0F);
					matrices.scale(-1.0F, 1.0F, 1.0F);
				}
				for (TextCmd tc : texts) {
					float drawX = zSign < 0.0F ? (panelWidth - tc.x - tc.pixelW) : tc.x;
					textQueue.submitText(
							matrices,
							drawX,
							tc.y,
							tc.text,
							tc.dropShadow,
							TextRenderer.TextLayerType.NORMAL,
							FULLBRIGHT,
							tc.color,
							0,
							0
					);
				}
				matrices.pop();
			}
		}

		private static void submitQuadBatch(
				RenderCommandQueue batchQueue,
				MatrixStack matrices,
				RenderLayer layer,
				List<QuadCmd> quads,
				float zSign
		) {
			if (quads.isEmpty()) return;
			List<QuadCmd> copy = new ArrayList<>(quads);
			batchQueue.submitCustom(matrices, layer, (entry, vc) -> {
				for (QuadCmd q : copy) {
					emitQuad(entry, vc, q, zSign >= 0.0F);
				}
			});
		}

		private static void emitQuad(MatrixStack.Entry entry, VertexConsumer vc, QuadCmd q, boolean frontFacing) {
			if (frontFacing) {
				putVertex(entry, vc, q.x0, q.y0, q.z, q.cTopLeft, q.u0, q.v0, 0.0F, 0.0F, 1.0F);
				putVertex(entry, vc, q.x0, q.y1, q.z, q.cBottomLeft, q.u0, q.v1, 0.0F, 0.0F, 1.0F);
				putVertex(entry, vc, q.x1, q.y1, q.z, q.cBottomRight, q.u1, q.v1, 0.0F, 0.0F, 1.0F);
				putVertex(entry, vc, q.x1, q.y0, q.z, q.cTopRight, q.u1, q.v0, 0.0F, 0.0F, 1.0F);
			} else {
				putVertex(entry, vc, q.x0, q.y0, q.z, q.cTopLeft, q.u0, q.v0, 0.0F, 0.0F, -1.0F);
				putVertex(entry, vc, q.x1, q.y0, q.z, q.cTopRight, q.u1, q.v0, 0.0F, 0.0F, -1.0F);
				putVertex(entry, vc, q.x1, q.y1, q.z, q.cBottomRight, q.u1, q.v1, 0.0F, 0.0F, -1.0F);
				putVertex(entry, vc, q.x0, q.y1, q.z, q.cBottomLeft, q.u0, q.v1, 0.0F, 0.0F, -1.0F);
			}
		}

		private static void putVertex(
				MatrixStack.Entry entry,
				VertexConsumer vc,
				float x,
				float y,
				float z,
				int argb,
				float u,
				float v,
				float nx,
				float ny,
				float nz
		) {
			vc.vertex(entry, x, y, z)
					.color(argb)
					.texture(u, v)
					.overlay(OverlayTexture.DEFAULT_UV)
					.light(FULLBRIGHT)
					.normal(entry, nx, ny, nz);
		}
	}
}
