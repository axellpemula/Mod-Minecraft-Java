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
 * ~1.05 blocks in front of the local player's character (visible ONLY to the local player,
 * in both First-Person and {@code F5} Third-Person views), with adaptive FOV scaling,
 * levitation bob, spring-lag tracking, and exact 3D mouse-raycast button interaction.
 */
public final class SystemHologramWorldRenderer {
	private static final Identifier HOLO_WHITE_TEX =
			Identifier.of(HardcoreToolsMod.MOD_ID, "textures/gui/holo_white.png");
	private static final Identifier SYSTEM_ICON_TEX =
			Identifier.of(HardcoreToolsMod.MOD_ID, "textures/gui/icons/system_quest.png");

	private static final int FULLBRIGHT = LightmapTextureManager.MAX_LIGHT_COORDINATE;
	private static final int MANA_RING_SEGS = 16;
	private static final float[] MANA_RING_COS = new float[MANA_RING_SEGS + 1];
	private static final float[] MANA_RING_SIN = new float[MANA_RING_SEGS + 1];

	static {
		for (int i = 0; i <= MANA_RING_SEGS; i++) {
			double a = (Math.PI * 2.0D * i) / MANA_RING_SEGS;
			MANA_RING_COS[i] = (float) Math.cos(a);
			MANA_RING_SIN[i] = (float) Math.sin(a);
		}
	}

	// Virtual hologram dimensions & closer, larger world-space projection
	private static final int WIN_W_MAIN = 380;
	private static final int WIN_H_MAIN = 242;
	private static final int WIN_W_AWAKEN = 304;
	private static final int WIN_H_AWAKEN = 172;
	private static final double BASE_WIN_DIST = 1.05D;
	private static final float BASE_WIN_PIXEL_SCALE = 0.00450F;

	private static final double BASE_BANNER_DIST = 1.04D;
	private static final float BASE_BANNER_PIXEL_SCALE = 0.00445F;

	private static final double BASE_PIN_DIST = 1.05D;
	private static final float BASE_PIN_PIXEL_SCALE = 0.00415F;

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

	@FunctionalInterface
	private interface QuestCardDrawer {
		void draw(float y);
	}

	private record QuestCardBlock(float height, QuestCardDrawer drawer) {
	}

	private static final List<HitZone> ACTIVE_HIT_ZONES = new ArrayList<>();
	private static float hoverUiX = -9999.0F;
	private static float hoverUiY = -9999.0F;
	private static boolean cursorHitsPanel = false;

	private static float lastRenderedFovDeg = 70.0F;
	private static float lastTickDelta = 1.0F;
	private static long lastFrameNs = 0L;
	private static int lastMaxQuestScroll = 1;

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

	public static float getLastRenderedFov() {
		return lastRenderedFovDeg;
	}

	private static float computeFovScale(MinecraftClient client) {
		double baseTan = Math.tan(Math.toRadians(35.0D)); // 70 deg baseline
		double curTan = Math.tan(Math.toRadians(MathHelper.clamp(lastRenderedFovDeg, 50.0F, 125.0F) * 0.5D));
		float raw = (float) Math.pow(curTan / baseTan, 0.62D);
		boolean firstPerson = client == null || client.options.getPerspective().isFirstPerson();
		return firstPerson
				? MathHelper.clamp(raw, 0.92F, 1.44F)
				: MathHelper.clamp(raw, 0.95F, 1.20F);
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
					MathHelper.clamp(SystemQuestClientController.getQuestScrollRow() + step, 0, Math.max(0, lastMaxQuestScroll))
			);
			return true;
		} else if (tab == 2) {
			int total = ClientStateSnapshot.INSTANCE.shadowArmy.size();
			int maxShadowRow = total <= 3 ? 0 : Math.max(0, total - 2);
			SystemQuestClientController.setShadowScrollRow(
					MathHelper.clamp(SystemQuestClientController.getShadowScrollRow() + step, 0, maxShadowRow)
			);
			return true;
		} else if (tab == 3) {
			if (SystemQuestClientController.getSkillsSubTab() == 1) {
				int maxTitleRow = Math.max(0, SystemQuestFeature.TITLE_DEFS.size() - 3);
				SystemQuestClientController.setTitleScrollRow(
						MathHelper.clamp(SystemQuestClientController.getTitleScrollRow() + step, 0, maxTitleRow)
				);
			}
			return true;
		} else if (tab == 4) {
			int maxStorePage = Math.max(0, ((SystemQuestFeature.SHOP_ITEMS.size() + 3) / 4) - 1);
			SystemQuestClientController.setStoreScrollRow(
					MathHelper.clamp(SystemQuestClientController.getStoreScrollRow() + step, 0, maxStorePage)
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

		float winOpenFactor = SystemQuestClientController.getWindowOpenFactor();
		SystemQuestClientController.BannerRenderSnapshot banner = SystemQuestClientController.getActiveBannerSnapshot();
		boolean showPin = winOpenFactor <= 0.01F && snap.systemAwakened && snap.systemEnabled && snap.systemPinHud && client.currentScreen == null;
		boolean hasSoulsOrShadows = snap.systemAwakened && snap.systemEnabled
				&& (!snap.ariseSouls.isEmpty() || (snap.shadowsSummoned && !snap.activeShadowEntityIds.isEmpty()));

		if (winOpenFactor <= 0.005F && banner == null && !showPin && !hasSoulsOrShadows) {
			if (!ACTIVE_HIT_ZONES.isEmpty()) {
				ACTIVE_HIT_ZONES.clear();
			}
			cursorHitsPanel = false;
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

		// 1. 3D Interactive [J] Floating System Hologram Window
		if (winOpenFactor > 0.005F) {
			render3DInteractiveWindow(client, matrices, queue, camPos, eyePos, playerYaw, dt, nowSec, winOpenFactor);
		} else {
			ACTIVE_HIT_ZONES.clear();
			cursorHitsPanel = false;
		}

		// 2. 3D Floating Notification Popup Banner (above-center in front of character)
		if (banner != null) {
			double extraLift = winOpenFactor > 0.1F ? 0.30D : 0.16D;
			double distMult = winOpenFactor > 0.1F ? 0.88D : 1.0D;
			render3DFloatingBanner(client, matrices, queue, camPos, eyePos, smoothBannerYaw, smoothBannerPitch, nowSec, extraLift, distMult, banner);
		}

		// 3. Optional 3D Mini Pinned Quest Hologram Tag (upper-right periphery when [J] is closed)
		if (showPin) {
			render3DPinnedBadge(client, matrices, queue, camPos, eyePos, smoothBannerYaw, smoothBannerPitch, nowSec, snap);
		}

		// 4. World-Space 3D ARISE Floating Soul Prompts & Abyssal Shadow Soldier Auras
		if (hasSoulsOrShadows) {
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
			double sdx = playerPos.x - soul.x;
			double sdy = playerPos.y - soul.y;
			double sdz = playerPos.z - soul.z;
			double distSq = sdx * sdx + sdy * sdy + sdz * sdz;
			if (distSq > 32.0D * 32.0D) continue;

			boolean inRange = distSq <= 10.5D * 10.5D;
			int soulGrade = SystemQuestFeature.shadowGradeToTier(soul.grade);
			int gradeCol = ShadowSoldierVisuals.getManaRingColor(soulGrade);
			int accent = inRange ? gradeCol : SystemQuestClientController.HOLO_CYAN_SOFT;

			// Abyssal Shadow Pool + Spinning Mana Ring right on the ground beneath the fallen corpse
			renderShadowPoolDisc(matrices, queue, camPos, soul.x, soul.y + 0.025D, soul.z,
					inRange ? 0.90F : 0.68F, gradeCol);
			renderHorizontalManaRing(matrices, queue, camPos, soul.x, soul.y + 0.06D, soul.z,
					inRange ? 0.85F : 0.65F, (float) (nowSec * 65.0D), accent, inRange ? 0.72F : 0.40F);

			// Floating 3D Hologram Prompt above the fallen soul
			double bobY = Math.sin(nowSec * 3.1D + soul.x) * 0.055D;
			double cardX = soul.x;
			double cardY = soul.y + 1.20D + bobY;
			double cardZ = soul.z;
			double toCamX = camPos.x - cardX;
			double toCamY = camPos.y - cardY;
			double toCamZ = camPos.z - cardZ;
			float faceYaw = (float) Math.toDegrees(Math.atan2(-toCamX, toCamZ));
			float facePitch = MathHelper.clamp((float) Math.toDegrees(Math.atan2(toCamY, Math.hypot(toCamX, toCamZ))) * 0.35F, -18.0F, 18.0F);

			String line1 = inRange ? "SHADOW EXTRACTION" : "SHADOW SOUL";
			String line2 = "ARISE [" + ariseKey + "] · " + soul.name + " (" + soul.grade + ")";
			String line3 = soul.chance + "% · " + soul.tries + " Tries · " + liveSecs + "s";

			int boxW = MathHelper.clamp(Math.max(156, Math.max(tr.getWidth(line2) + 20, tr.getWidth(line3) + 20)), 156, 232);
			int boxH = 42;
			float scale = 0.0060F;

			HoloCanvas3D c = new HoloCanvas3D(tr, 1.0F, boxW);
			c.drawWindowFrame(0.0F, 0.0F, boxW, boxH, accent, inRange ? 0.96F : 0.75F, true);
			c.drawCenteredTrimmed(line1, boxW * 0.5F, 5.0F, boxW - 14.0F, accent);
			c.drawCenteredTrimmed(line2, boxW * 0.5F, 16.5F, boxW - 14.0F, SystemQuestClientController.HOLO_TEXT_WHITE);
			c.drawCenteredTrimmed(line3, boxW * 0.5F, 28.0F, boxW - 14.0F, SystemQuestClientController.HOLO_CYAN_ICE);

			matrices.push();
			matrices.translate(cardX - camPos.x, cardY - camPos.y, cardZ - camPos.z);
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
			int grade = Math.max(1, ShadowSoldierVisuals.resolveShadowGradeForEntity(ent));
			int ringColor = ShadowSoldierVisuals.getManaRingColor(grade);
			Vec3d pos = ent.getLerpedPos(lastTickDelta);
			float radius = MathHelper.clamp(ent.getWidth() * 0.82F, 0.48F, 1.45F);

			// Dark Abyssal Shadow Pool on the floor beneath the Shadow Soldier
			renderShadowPoolDisc(matrices, queue, camPos, pos.x, pos.y + 0.025D, pos.z, radius * 1.12F, ringColor);

			// Grade-evolved Monarch Mana Ring (plus counter-rotating inner ring for Commander!)
			renderHorizontalManaRing(matrices, queue, camPos, pos.x, pos.y + 0.045D, pos.z,
					radius, (float) (-nowSec * 52.0D + entId * 23.0D), ringColor, 0.66F);
			if (grade >= 4) {
				renderHorizontalManaRing(matrices, queue, camPos, pos.x, pos.y + 0.052D, pos.z,
						radius * 0.68F, (float) (nowSec * 78.0D + entId * 11.0D), 0xFFA855F7, 0.60F);
			}
		}
	}

	private static void renderShadowPoolDisc(
			MatrixStack matrices,
			OrderedRenderCommandQueue queue,
			Vec3d camPos,
			double wx,
			double wy,
			double wz,
			float radius,
			int edgeTint
	) {
		RenderLayer poolLayer = RenderLayers.entityTranslucent(HOLO_WHITE_TEX);
		int centerCol = 0xC8090414;
		int midCol = 0x8C140929;
		int rimCol = (0x00 << 24) | (edgeTint & 0x00FFFFFF);

		matrices.push();
		matrices.translate(wx - camPos.x, wy - camPos.y, wz - camPos.z);

		queue.getBatchingQueue(2).submitCustom(matrices, poolLayer, (entry, vc) -> {
			float midR = radius * 0.62F;
			for (int i = 0; i < MANA_RING_SEGS; i++) {
				float c0 = MANA_RING_COS[i];
				float s0 = MANA_RING_SIN[i];
				float c1 = MANA_RING_COS[i + 1];
				float s1 = MANA_RING_SIN[i + 1];

				// Inner core quad (degenerate triangle fan via center point)
				vc.vertex(entry, 0.0F, 0.0F, 0.0F).color(centerCol).texture(0.5F, 0.5F).overlay(OverlayTexture.DEFAULT_UV).light(FULLBRIGHT).normal(entry, 0.0F, 1.0F, 0.0F);
				vc.vertex(entry, c0 * midR, 0.0F, s0 * midR).color(midCol).texture(0.0F, 1.0F).overlay(OverlayTexture.DEFAULT_UV).light(FULLBRIGHT).normal(entry, 0.0F, 1.0F, 0.0F);
				vc.vertex(entry, c1 * midR, 0.0F, s1 * midR).color(midCol).texture(1.0F, 1.0F).overlay(OverlayTexture.DEFAULT_UV).light(FULLBRIGHT).normal(entry, 0.0F, 1.0F, 0.0F);
				vc.vertex(entry, 0.0F, 0.0F, 0.0F).color(centerCol).texture(0.5F, 0.5F).overlay(OverlayTexture.DEFAULT_UV).light(FULLBRIGHT).normal(entry, 0.0F, 1.0F, 0.0F);

				// Feathered outer shadow rim
				vc.vertex(entry, c0 * midR, 0.0F, s0 * midR).color(midCol).texture(0.0F, 0.0F).overlay(OverlayTexture.DEFAULT_UV).light(FULLBRIGHT).normal(entry, 0.0F, 1.0F, 0.0F);
				vc.vertex(entry, c0 * radius, 0.0F, s0 * radius).color(rimCol).texture(0.0F, 1.0F).overlay(OverlayTexture.DEFAULT_UV).light(FULLBRIGHT).normal(entry, 0.0F, 1.0F, 0.0F);
				vc.vertex(entry, c1 * radius, 0.0F, s1 * radius).color(rimCol).texture(1.0F, 1.0F).overlay(OverlayTexture.DEFAULT_UV).light(FULLBRIGHT).normal(entry, 0.0F, 1.0F, 0.0F);
				vc.vertex(entry, c1 * midR, 0.0F, s1 * midR).color(midCol).texture(1.0F, 0.0F).overlay(OverlayTexture.DEFAULT_UV).light(FULLBRIGHT).normal(entry, 0.0F, 1.0F, 0.0F);
			}
		});
		matrices.pop();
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
			float innerR = radius * 0.82F;
			for (int i = 0; i < MANA_RING_SEGS; i++) {
				float c0 = MANA_RING_COS[i];
				float s0 = MANA_RING_SIN[i];
				float c1 = MANA_RING_COS[i + 1];
				float s1 = MANA_RING_SIN[i + 1];
				float x0In = c0 * innerR;
				float z0In = s0 * innerR;
				float x0Out = c0 * radius;
				float z0Out = s0 * radius;
				float x1Out = c1 * radius;
				float z1Out = s1 * radius;
				float x1In = c1 * innerR;
				float z1In = s1 * innerR;

				int col = (i % 2 == 0) ? ringCol : innerCol;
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
		float diffYaw = MathHelper.wrapDegrees(playerYaw - anchorYaw);
		if (Math.abs(diffYaw) > 76.0F) {
			float targetYaw = playerYaw - Math.copySign(72.0F, diffYaw);
			anchorYaw = lerpAngleDeg(anchorYaw, targetYaw, 1.0F - (float) Math.exp(-dt * 7.0F));
			SystemQuestClientController.setWindowAnchorYaw(anchorYaw);
		}
		float panelPitch = SystemQuestClientController.getWindowAnchorPitch();

		int fullW = s.systemAwakened ? WIN_W_MAIN : WIN_W_AWAKEN;
		int fullH = s.systemAwakened ? WIN_H_MAIN : WIN_H_AWAKEN;

		float fovScale = computeFovScale(client);
		float targetPixelScale = BASE_WIN_PIXEL_SCALE * fovScale;

		double bobY = Math.sin(nowSec * 2.15D) * 0.018D;
		Vec3d forwardHoriz = yawToForward(anchorYaw);
		Vec3d baseAnchor = eyePos.add(0.0D, -0.045D + bobY, 0.0D);

		double halfWorldW = (fullW * targetPixelScale) * 0.5D;
		double clearDist = computeSafeDistance(client, eyePos, forwardHoriz, BASE_WIN_DIST, halfWorldW);
		float distRatio = (float) (clearDist / BASE_WIN_DIST);
		float pixelScale = targetPixelScale * distRatio;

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
			double distMult,
			SystemQuestClientController.BannerRenderSnapshot b
	) {
		TextRenderer tr = client.textRenderer;
		float openFactor = b.openFactor();
		if (openFactor <= 0.01F) return;

		String cleanHeader = cleanBannerString(b.header());
		String cleanTitle = cleanBannerString(b.title());
		String cleanSub = cleanBannerString(b.subtitle());

		int headerW = tr.getWidth(cleanHeader) + 28;
		int titleW = tr.getWidth(cleanTitle) + 30;
		int subW = cleanSub.isBlank() ? 0 : (tr.getWidth(cleanSub) + 28);
		int boxW = MathHelper.clamp(Math.max(headerW, Math.max(titleW, subW)), 196, 304);
		int fullH = cleanSub.isBlank() ? 38 : 50;

		float fovScale = computeFovScale(client);
		float targetPixelScale = BASE_BANNER_PIXEL_SCALE * fovScale;
		double targetDist = BASE_BANNER_DIST * distMult;

		float clampedPitch = MathHelper.clamp(bannerPitch * 0.45F, -18.0F, 18.0F);
		Vec3d forward = yawToForward(bannerYaw);
		double bobY = Math.sin(nowSec * 2.6D + 0.8D) * 0.015D;

		double halfWorldW = (boxW * targetPixelScale) * 0.5D;
		double clearDist = computeSafeDistance(client, eyePos, forward, targetDist, halfWorldW);
		float pixelScale = targetPixelScale * (float) (clearDist / targetDist);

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
			float maxTextW = boxW - 20.0F;
			canvas.drawCenteredTrimmed(cleanHeader, cx, 6.0F, maxTextW, withAlpha(accent, textAlpha));
			float divHalf = boxW * 0.5F - 16.0F;
			canvas.fillFg(cx - divHalf, 16.0F, cx + divHalf, 16.9F, withAlpha(accent, textAlpha * 0.45F));
			canvas.drawCenteredTrimmed(cleanTitle, cx, 20.5F, maxTextW, withAlpha(SystemQuestClientController.HOLO_TEXT_WHITE, textAlpha));
			if (!cleanSub.isBlank()) {
				canvas.drawCenteredTrimmed(cleanSub, cx, 34.0F, maxTextW, withAlpha(SystemQuestClientController.HOLO_TEXT_MUTED, textAlpha));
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

	private static String cleanBannerString(String raw) {
		if (raw == null) return "";
		return raw.replace("//", "·").replace("« ", "").replace(" »", "").trim();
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

		String sysKey = HardcoreToolsClient.getKeyLabel(HardcoreToolsClient.systemQuestKey, "J");
		String line;
		int accent = SystemQuestClientController.HOLO_CYAN_NEON;

		if (livePenalty > 0) {
			accent = SystemQuestClientController.HOLO_URGENT_RED;
			line = "PENALTY · Survive " + SystemQuestClientController.formatSeconds(livePenalty);
		} else if (!s.urgentQuestType.isEmpty() && liveUrgent > 0 && (s.systemPinnedCategory == 0 || s.systemPinnedCategory == 3)) {
			accent = SystemQuestClientController.HOLO_URGENT_RED;
			line = SystemQuestClientController.buildClientUrgentLabel(s) + " · " + SystemQuestClientController.formatSeconds(liveUrgent);
		} else if (s.bountyProg >= s.bountyGoal) {
			accent = s.bountyRarity >= 2 ? SystemQuestClientController.HOLO_GOLD : SystemQuestClientController.HOLO_EMERALD;
			line = "Bounty Ready · [" + sysKey + "]";
		} else if (s.systemPinnedCategory == 2 || (s.systemPinnedCategory == 0 && s.dailyClaimed)) {
			SystemQuestFeature.ScenarioDef def = SystemQuestFeature.getMainScenarioDef(s.mainChapter, s.mainVariant);
			boolean done = s.mainProgA >= def.goalA() && (def.goalB() <= 0 || s.mainProgB >= def.goalB());
			if (done) {
				accent = SystemQuestClientController.HOLO_GOLD;
				line = "Ch." + s.mainChapter + " Clear · [" + sysKey + "]";
			} else if (def.goalB() > 0) {
				line = "Ch." + s.mainChapter + " · " + s.mainProgA + "/" + def.goalA() + " · " + s.mainProgB + "/" + def.goalB();
			} else {
				line = "Ch." + s.mainChapter + " · " + s.mainProgA + "/" + def.goalA();
			}
		} else {
			boolean dailyDone = s.dailyRun >= s.dailyRunGoal && s.dailyKills >= s.dailyKillsGoal && s.dailyMine >= s.dailyMineGoal;
			if (dailyDone && !s.dailyClaimed) {
				accent = s.dailyTier == 2 ? SystemQuestClientController.HOLO_GOLD : SystemQuestClientController.HOLO_EMERALD;
				line = "Daily Ready · [" + sysKey + "]";
			} else {
				line = "Daily · " + s.dailyRun + "/" + s.dailyRunGoal + s.dailyUnitA + " · "
						+ s.dailyKills + "/" + s.dailyKillsGoal + s.dailyUnitB + " · "
						+ s.dailyMine + "/" + s.dailyMineGoal + s.dailyUnitC;
			}
		}

		String safeLine = tr.trimToWidth(line, 184);
		int pillW = MathHelper.clamp(tr.getWidth(safeLine) + 16, 84, 204);
		int pillH = 18;

		float fovScale = computeFovScale(client);
		Vec3d forward = yawToForward(yaw);
		Vec3d right = new Vec3d(-forward.z, 0.0D, forward.x);
		double bobY = Math.sin(nowSec * 1.9D + 1.7D) * 0.012D;

		Vec3d targetDir = forward.multiply(BASE_PIN_DIST)
				.add(right.multiply(0.34D * fovScale))
				.add(0.0D, 0.21D * fovScale + bobY, 0.0D);
		double targetLen = targetDir.length();
		Vec3d unitDir = targetDir.multiply(1.0D / Math.max(0.001D, targetLen));
		double safeLen = computeSafeSingleRay(client, eyePos, unitDir, targetLen);
		float scale = BASE_PIN_PIXEL_SCALE * fovScale * (float) (safeLen / targetLen);

		Vec3d center = eyePos.add(unitDir.multiply(safeLen));
		float angledYaw = yaw + 11.0F;
		float clampedPitch = MathHelper.clamp(pitch * 0.35F, -14.0F, 14.0F);
		PlaneBasis basis = computePlaneBasis(center, angledYaw, clampedPitch, pillW, pillH, scale);
		float zSign = camPos.subtract(center).dotProduct(basis.normal) >= 0.0D ? 1.0F : -1.0F;

		HoloCanvas3D canvas = new HoloCanvas3D(tr, zSign, pillW);
		canvas.fillBg(0.0F, 0.0F, pillW, pillH, 0xC4051122);
		canvas.fillFg(0.0F, 0.0F, 2.5F, pillH, accent);
		canvas.fillFg(0.0F, 0.0F, pillW, 0.9F, withAlpha(accent, 0.65F));
		canvas.fillFg(0.0F, pillH - 0.9F, pillW, pillH, withAlpha(accent, 0.40F));
		canvas.fillGlow(0.0F, 0.0F, 2.5F, pillH, 1.25F, withAlpha(accent, 0.45F));
		canvas.drawTextTrimmed(safeLine, 8.0F, 5.0F, pillW - 14.0F, SystemQuestClientController.HOLO_TEXT_WHITE);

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
	// 3D Awakening Prompt & Full [J] System Tabs
	// =========================================================================

	private static void buildAwakeningPrompt3D(MinecraftClient client, HoloCanvas3D c, int w, int h) {
		float cx = w * 0.5F;
		float maxTextW = w - 24.0F;
		c.drawIcon(cx - 52.0F, 11.0F, 15.0F, 15.0F);
		c.drawCenteredTrimmed("SYSTEM NOTIFICATION", cx + 8.0F, 15.0F, maxTextW, SystemQuestClientController.HOLO_CYAN_NEON);
		c.fillFg(20.0F, 30.0F, w - 20.0F, 31.0F, withAlpha(SystemQuestClientController.HOLO_CYAN_NEON, 0.48F));

		c.drawCenteredTrimmed("You have qualified to awaken", cx, 45.0F, maxTextW, SystemQuestClientController.HOLO_TEXT_WHITE);
		c.drawCenteredTrimmed("as a [Player].", cx, 58.0F, maxTextW, SystemQuestClientController.HOLO_CYAN_ICE);

		c.drawCenteredTrimmed("Secret Quest: Courage of the Weak", cx, 80.0F, maxTextW, SystemQuestClientController.HOLO_GOLD);
		c.drawCenteredTrimmed("Will you accept?", cx, 96.0F, maxTextW, SystemQuestClientController.HOLO_TEXT_MUTED);

		int btnW = 118;
		int btnH = 22;
		float acceptX = cx - btnW - 7.0F;
		float closeX = cx + 7.0F;
		float btnY = h - 34.0F;

		drawInteractiveButton(c, acceptX, btnY, btnW, btnH, "ACCEPT", SystemQuestClientController.HOLO_CYAN_NEON, true, () -> {
			playChime(client, 1.45F);
			sendAction("system_awaken", new JsonObject());
			if (client.currentScreen != null) {
				client.currentScreen.close();
			} else {
				SystemQuestClientController.notifyWindowClosed();
			}
		});
		drawInteractiveButton(c, closeX, btnY, btnW, btnH, "LATER", SystemQuestClientController.HOLO_TEXT_MUTED, true, () -> {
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

		// Right-side Header Controls: Gold Badge + [⟳] Re-Center + [3D/F5] View + [✕] Close
		String perspKey = c.tr.trimToWidth(HardcoreToolsClient.getPerspectiveKeyLabel(), 20);
		String perspLabel = client.options.getPerspective().isFirstPerson() ? perspKey : "3D";
		drawInteractiveButton(c, w - 87.0F, 6.0F, 24.0F, 15.0F, "⟳", SystemQuestClientController.HOLO_CYAN_SOFT, true, () -> {
			playClick(client, 1.20F);
			SystemQuestClientController.recenterWindowToPlayer(client);
		});
		drawInteractiveButton(c, w - 60.0F, 6.0F, 29.0F, 15.0F, perspLabel, SystemQuestClientController.HOLO_VIOLET, true, () -> {
			playClick(client, 1.15F);
			Perspective next = client.options.getPerspective().next();
			client.options.setPerspective(next);
		});
		drawInteractiveButton(c, w - 28.0F, 6.0F, 18.0F, 15.0F, "✕", SystemQuestClientController.HOLO_URGENT_RED, true, () -> {
			playClick(client, 0.88F);
			if (client.currentScreen != null) {
				client.currentScreen.close();
			} else {
				SystemQuestClientController.notifyWindowClosed();
			}
		});

		String goldStr = "◈ " + s.systemCoins + " G";
		int goldW = c.tr.getWidth(goldStr);
		float goldX = w - 93.0F - goldW;
		c.drawTextTrimmed(goldStr, goldX, 9.5F, 92.0F, SystemQuestClientController.HOLO_GOLD);

		// Top-Left Header Title (clean dot separator — zero // anywhere!)
		float maxLeftHeaderW = Math.max(72.0F, goldX - 36.0F);
		c.drawIcon(10.0F, 6.0F, 15.0F, 15.0F);
		c.drawTextTrimmed("SYSTEM · " + rankCode, 29.0F, 6.0F, maxLeftHeaderW, mainAccent);
		c.drawTextTrimmed(rankTitle, 29.0F, 16.0F, maxLeftHeaderW, SystemQuestClientController.HOLO_TEXT_MUTED);

		c.fillFg(10.0F, 26.5F, w - 10.0F, 27.4F, withAlpha(mainAccent, 0.42F));

		// 5 Navigation Tabs: STATUS | QUESTS | SHADOWS | SKILLS | STORE
		String[] tabs = { "STATUS", "QUESTS", "SHADOWS", "SKILLS", "STORE" };
		int activeTab = SystemQuestClientController.getActiveTab();
		float tabGap = 4.0F;
		float tabW = (w - 20.0F - tabGap * 4.0F) / 5.0F;
		float tabY = 31.0F;
		for (int i = 0; i < 5; i++) {
			final int idx = i;
			float tx = 10.0F + i * (tabW + tabGap);
			boolean sel = activeTab == i;
			String label = tabs[i];
			if (i == 0 && s.systemStatPoints > 0) {
				label = "STATUS +";
			} else if (i == 1 && hasClaimableQuest(s)) {
				label = "QUESTS !";
			}
			int col = sel
					? (i == 2 ? SystemQuestClientController.HOLO_VIOLET : SystemQuestClientController.HOLO_CYAN_NEON)
					: SystemQuestClientController.HOLO_TEXT_MUTED;
			drawInteractiveButton(c, tx, tabY, tabW, 17.0F, label, col, true, () -> {
				if (SystemQuestClientController.getActiveTab() != idx) {
					playClick(client, 1.18F);
					SystemQuestClientController.setActiveTab(idx);
				}
			});
			if (sel) {
				c.fillGlow(tx + 2.0F, tabY + 15.6F, tx + tabW - 2.0F, tabY + 17.0F, 1.35F, col);
			}
		}

		float bodyX = 12.0F;
		float bodyY = 53.0F;
		float bodyW = w - 24.0F;
		float footY = h - 19.0F;
		float bodyH = footY - 4.0F - bodyY;

		switch (activeTab) {
			case 0 -> buildStatusTab3D(client, c, s, bodyX, bodyY, bodyW);
			case 1 -> buildQuestsTab3D(client, c, s, bodyX, bodyY, bodyW, bodyH);
			case 2 -> buildShadowsTab3D(client, c, s, bodyX, bodyY, bodyW, bodyH);
			case 3 -> buildSkillsAndTitlesTab3D(client, c, s, bodyX, bodyY, bodyW, bodyH);
			default -> buildStoreTab3D(client, c, s, bodyX, bodyY, bodyW, bodyH);
		}

		// Bottom Footer Bar
		c.fillFg(10.0F, footY - 3.0F, w - 10.0F, footY - 2.2F, withAlpha(mainAccent, 0.30F));

		drawInteractiveButton(c, 10.0F, footY, 78.0F, 14.0F,
				"Penalty: " + (s.systemPenaltyEnabled ? "ON" : "OFF"),
				s.systemPenaltyEnabled ? SystemQuestClientController.HOLO_URGENT_RED : SystemQuestClientController.HOLO_TEXT_MUTED,
				true, () -> {
					playClick(client, 1.05F);
					sendAction("system_toggle_penalty", new JsonObject());
				});

		drawInteractiveButton(c, 92.0F, footY, 74.0F, 14.0F,
				"Pin: " + (s.systemPinHud ? "ON" : "OFF"),
				s.systemPinHud ? SystemQuestClientController.HOLO_EMERALD : SystemQuestClientController.HOLO_TEXT_MUTED,
				true, () -> {
					playClick(client, 1.05F);
					sendAction("system_toggle_pin_hud", new JsonObject());
				});

		drawInteractiveButton(c, 170.0F, footY, 76.0F, 14.0F,
				"Active: " + (s.systemEnabled ? "ON" : "OFF"),
				s.systemEnabled ? SystemQuestClientController.HOLO_CYAN_NEON : SystemQuestClientController.HOLO_TEXT_MUTED,
				true, () -> {
					playClick(client, 1.0F);
					sendAction("system_toggle_enabled", new JsonObject());
				});

		String boxesText = c.tr.trimToWidth("Boxes " + s.systemBlessedBoxes + "B · " + s.systemSovereignBoxes + "S", w - 260);
		c.drawTextTrimmed(boxesText, w - 12.0F - c.tr.getWidth(boxesText), footY + 3.0F, w - 256.0F, SystemQuestClientController.HOLO_CYAN_ICE);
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

		// 1. Spacious Hunter Overview Card (46px)
		c.drawCard(x, y, w, 46.0F, SystemQuestClientController.HOLO_CYAN_NEON, false);
		String cpStr = "CP " + cp;
		int cpW = c.tr.getWidth(cpStr);
		c.drawTextTrimmed("Lv." + s.systemLevel + " · " + playerName,
				x + 8.0F, y + 6.0F, w - cpW - 22.0F, SystemQuestClientController.HOLO_TEXT_WHITE);
		c.drawTextTrimmed(cpStr, x + w - 8.0F - cpW, y + 6.0F, cpW + 4.0F, SystemQuestClientController.HOLO_GOLD);

		String shadowStat = "Shadows " + s.shadowArmy.size() + "/" + s.maxShadows + " · Kills " + s.systemMonstersSlain;
		int rightStatW = c.tr.getWidth(shadowStat);
		c.drawTextTrimmed("Title: " + curTitle.name(),
				x + 8.0F, y + 18.0F, Math.max(80.0F, w - rightStatW - 24.0F), SystemQuestClientController.HOLO_CYAN_ICE);
		c.drawTextTrimmed(shadowStat,
				x + w - 8.0F - rightStatW, y + 18.0F, rightStatW + 4.0F, SystemQuestClientController.HOLO_TEXT_MUTED);

		float expRatio = s.systemNeedExp <= 0 ? 0.0F : (s.systemExp / (float) s.systemNeedExp);
		c.drawProgressBar(x + 8.0F, y + 31.0F, w - 16.0F, 9.0F, expRatio, SystemQuestClientController.HOLO_CYAN_NEON);
		String expLabel = "EXP " + s.systemExp + " / " + s.systemNeedExp;
		c.drawCenteredTrimmed(expLabel, x + w * 0.5F, y + 31.5F, w - 24.0F, SystemQuestClientController.HOLO_TEXT_WHITE);
		y += 51.0F;

		// 2. Stat Points Header + Reset Button
		boolean hasAllocated = (s.statStr + s.statVit + s.statAgi + s.statLuk) > 40;
		c.drawTextTrimmed("Stat Points: " + s.systemStatPoints, x + 2.0F, y + 3.0F, w - 76.0F,
				s.systemStatPoints > 0 ? SystemQuestClientController.HOLO_GOLD : SystemQuestClientController.HOLO_TEXT_MUTED);
		drawInteractiveButton(c, x + w - 68.0F, y, 68.0F, 14.0F, "Reset", SystemQuestClientController.HOLO_CYAN_SOFT,
				hasAllocated, () -> {
					playClick(client, 0.95F);
					sendAction("system_reset_stats", new JsonObject());
				});
		y += 18.0F;

		// 3. Clean 2×2 Stat Grid (generous spacing, concise bonuses, zero crowding)
		float colGap = 6.0F;
		float cardW = (w - colGap) * 0.5F;
		float cardH = 42.0F;

		drawStatGridCard(client, c, s, x, y, cardW, cardH, "str", "STR · Strength", s.statStr,
				String.format("+%.1f ATK", Math.max(0, s.statStr - 10) * 0.35F), 0xFFFF6B6B);
		drawStatGridCard(client, c, s, x + cardW + colGap, y, cardW, cardH, "vit", "VIT · Vitality", s.statVit,
				String.format("+%.1f HP", Math.max(0, s.statVit - 10) * 0.50F), SystemQuestClientController.HOLO_EMERALD);
		y += cardH + 5.0F;

		drawStatGridCard(client, c, s, x, y, cardW, cardH, "agi", "AGI · Agility", s.statAgi,
				String.format("+%.1f%% SPD", Math.min(65.0F, Math.max(0, s.statAgi - 10) * 0.6F)), SystemQuestClientController.HOLO_CYAN_NEON);
		drawStatGridCard(client, c, s, x + cardW + colGap, y, cardW, cardH, "luk", "LUK · Luck", s.statLuk,
				String.format("+%.1f%% Crit", Math.min(45.0F, Math.max(0, s.statLuk - 10) * 0.35F)),
				SystemQuestClientController.HOLO_GOLD);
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
		String valStr = String.valueOf(val);
		int valW = c.tr.getWidth(valStr);
		c.drawTextTrimmed(title, x + 8.0F, y + 6.0F, w - valW - 20.0F, SystemQuestClientController.HOLO_TEXT_WHITE);
		c.drawTextTrimmed(valStr, x + w - 8.0F - valW, y + 6.0F, valW + 4.0F, accent);

		c.drawTextTrimmed(subBonus, x + 8.0F, y + 24.0F, w - 78.0F, SystemQuestClientController.HOLO_TEXT_MUTED);

		float btnY = y + 22.0F;
		drawInteractiveButton(c, x + w - 66.0F, btnY, 28.0F, 14.0F, "+1", accent, s.systemStatPoints >= 1, () -> {
			playClick(client, 1.25F);
			JsonObject p = new JsonObject();
			p.addProperty("stat", statKey);
			p.addProperty("amount", 1);
			sendAction("system_add_stat", p);
		});
		drawInteractiveButton(c, x + w - 35.0F, btnY, 29.0F, 14.0F, "+5", accent, s.systemStatPoints >= 5, () -> {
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

		List<QuestCardBlock> cards = new ArrayList<>();

		// Optional Card 0: Penalty / Urgent Alert
		if (hasAlert) {
			cards.add(new QuestCardBlock(36.0F, cy -> {
				if (livePenalty > 0) {
					c.drawCard(x, cy, w, 36.0F, SystemQuestClientController.HOLO_URGENT_RED, false);
					String timer = SystemQuestClientController.formatSeconds(livePenalty);
					int tw = c.tr.getWidth(timer);
					c.drawTextTrimmed("PENALTY TRIAL", x + 8.0F, cy + 6.0F, w - tw - 22.0F, SystemQuestClientController.HOLO_URGENT_RED);
					c.drawTextTrimmed(timer, x + w - 8.0F - tw, cy + 6.0F, tw + 4.0F, SystemQuestClientController.HOLO_URGENT_RED);
					c.drawTextTrimmed("Survive the Penalty Stalkers!", x + 8.0F, cy + 20.0F, w - 16.0F, SystemQuestClientController.HOLO_TEXT_WHITE);
				} else {
					c.drawCard(x, cy, w, 36.0F, SystemQuestClientController.HOLO_URGENT_RED, false);
					String timer = SystemQuestClientController.formatSeconds(liveUrgent);
					int tw = c.tr.getWidth(timer);
					c.drawTextTrimmed("URGENT · " + SystemQuestClientController.buildClientUrgentLabel(s),
							x + 8.0F, cy + 6.0F, w - tw - 22.0F, SystemQuestClientController.HOLO_URGENT_RED);
					c.drawTextTrimmed(timer, x + w - 8.0F - tw, cy + 6.0F, tw + 4.0F, SystemQuestClientController.HOLO_URGENT_RED);
					float ratio = s.urgentGoal <= 0 ? 0.0F : (s.urgentProg / (float) s.urgentGoal);
					c.drawProgressBar(x + 8.0F, cy + 21.0F, w - 16.0F, 8.0F, ratio, SystemQuestClientController.HOLO_URGENT_RED);
				}
			}));
		}

		// Card 1: Daily Quest
		cards.add(new QuestCardBlock(68.0F, cy -> {
			boolean dailyDone = s.dailyRun >= s.dailyRunGoal && s.dailyKills >= s.dailyKillsGoal && s.dailyMine >= s.dailyMineGoal;
			int tierBaseAcc = s.dailyTier == 2 ? SystemQuestClientController.HOLO_GOLD
					: (s.dailyTier == 1 ? SystemQuestClientController.HOLO_EMERALD : SystemQuestClientController.HOLO_CYAN_NEON);
			int dailyAcc = s.dailyClaimed ? SystemQuestClientController.HOLO_EMERALD
					: (dailyDone ? SystemQuestClientController.HOLO_GOLD : tierBaseAcc);

			c.drawCard(x, cy, w, 68.0F, dailyAcc, false);
			String tierPrefix = switch (s.dailyTier) {
				case 2 -> "Mythic Daily · ";
				case 1 -> "Blessed Daily · ";
				default -> "Daily · ";
			};
			c.drawTextTrimmed(tierPrefix + s.dailyTitle, x + 8.0F, cy + 5.5F, w - 122.0F, dailyAcc);

			String rerollLbl = s.dailyFreeRerolls > 0 ? "⟳ Free" : "⟳ 75G";
			boolean canRerollDaily = !s.dailyClaimed && (s.dailyFreeRerolls > 0 || s.systemCoins >= 75L);
			drawInteractiveButton(c, x + w - 112.0F, cy + 4.0F, 44.0F, 13.0F, rerollLbl,
					s.dailyFreeRerolls > 0 ? SystemQuestClientController.HOLO_EMERALD : SystemQuestClientController.HOLO_CYAN_SOFT,
					canRerollDaily, () -> {
						playClick(client, 1.22F);
						sendAction("system_reroll_daily", new JsonObject());
					});

			String claimDailyLbl = s.dailyClaimed ? "Done"
					: (dailyDone ? "Claim" : SystemQuestClientController.formatSeconds(liveDawn));
			drawInteractiveButton(c, x + w - 64.0F, cy + 4.0F, 56.0F, 13.0F, claimDailyLbl,
					dailyAcc, dailyDone && !s.dailyClaimed, () -> {
						playChime(client, 1.42F);
						sendAction("system_claim_daily", new JsonObject());
					});

			drawCompactQuestRow(c, x + 8.0F, cy + 20.5F, w - 16.0F, s.dailyLabelA, s.dailyRun, s.dailyRunGoal, s.dailyUnitA, dailyAcc);
			drawCompactQuestRow(c, x + 8.0F, cy + 35.5F, w - 16.0F, s.dailyLabelB, s.dailyKills, s.dailyKillsGoal, s.dailyUnitB, dailyAcc);
			drawCompactQuestRow(c, x + 8.0F, cy + 50.5F, w - 16.0F, s.dailyLabelC, s.dailyMine, s.dailyMineGoal, s.dailyUnitC, dailyAcc);
		}));

		// Card 2: Bounty Contract
		cards.add(new QuestCardBlock(45.0F, cy -> {
			boolean bountyDone = s.bountyProg >= s.bountyGoal;
			int rarityAcc = switch (s.bountyRarity) {
				case 3 -> SystemQuestClientController.HOLO_GOLD;
				case 2 -> SystemQuestClientController.HOLO_VIOLET;
				case 1 -> SystemQuestClientController.HOLO_CYAN_NEON;
				default -> SystemQuestClientController.HOLO_CYAN_ICE;
			};
			int bountyAcc = bountyDone ? SystemQuestClientController.HOLO_EMERALD : rarityAcc;

			c.drawCard(x, cy, w, 45.0F, bountyAcc, false);
			String rName = SystemQuestFeature.BOUNTY_RARITY_NAMES[MathHelper.clamp(s.bountyRarity, 0, 3)];
			String bHead = "Bounty (" + rName + ") · +" + s.bountyGold + "G +" + s.bountySp + "SP";
			c.drawTextTrimmed(bHead, x + 8.0F, cy + 5.5F, w - 122.0F, rarityAcc);

			drawInteractiveButton(c, x + w - 112.0F, cy + 4.0F, 44.0F, 13.0F, "⟳ 40G",
					SystemQuestClientController.HOLO_CYAN_SOFT, s.systemCoins >= 40L, () -> {
						playClick(client, 1.22F);
						sendAction("system_reroll_bounty", new JsonObject());
					});

			drawInteractiveButton(c, x + w - 64.0F, cy + 4.0F, 56.0F, 13.0F,
					bountyDone ? "Claim" : "Active",
					bountyAcc, bountyDone, () -> {
						playChime(client, 1.44F);
						sendAction("system_claim_bounty", new JsonObject());
					});

			drawCompactQuestRow(c, x + 8.0F, cy + 23.5F, w - 16.0F, s.bountyObj, s.bountyProg, s.bountyGoal, s.bountyUnit, bountyAcc);
		}));

		// Card 3: Main Scenario (concise title + clean objective bars without dense lore text)
		SystemQuestFeature.ScenarioDef def = SystemQuestFeature.getMainScenarioDef(s.mainChapter, s.mainVariant);
		float mainCardH = def.goalB() > 0 ? 58.0F : 44.0F;
		cards.add(new QuestCardBlock(mainCardH, cy -> {
			boolean mainDone = s.mainProgA >= def.goalA() && (def.goalB() <= 0 || s.mainProgB >= def.goalB());
			int mainAcc = mainDone ? SystemQuestClientController.HOLO_GOLD : SystemQuestClientController.HOLO_CYAN_SOFT;

			c.drawCard(x, cy, w, mainCardH, mainAcc, false);
			String cleanTitle = def.title();
			int colonIdx = cleanTitle.indexOf(':');
			if (colonIdx >= 0 && colonIdx + 1 < cleanTitle.length()) {
				cleanTitle = cleanTitle.substring(colonIdx + 1).trim();
			}
			c.drawTextTrimmed("Ch." + s.mainChapter + " · " + cleanTitle, x + 8.0F, cy + 5.5F, w - 102.0F, mainAcc);

			drawInteractiveButton(c, x + w - 92.0F, cy + 4.0F, 84.0F, 13.0F,
					mainDone ? "Claim Chapter" : ("+" + def.goldReward() + "G +" + def.spReward() + "SP"),
					mainAcc, mainDone, () -> {
						playChime(client, 1.38F);
						sendAction("system_claim_main", new JsonObject());
					});

			drawCompactQuestRow(c, x + 8.0F, cy + 23.0F, w - 16.0F, def.objALabel(), s.mainProgA, def.goalA(), "", mainAcc);
			if (def.goalB() > 0) {
				drawCompactQuestRow(c, x + 8.0F, cy + 38.5F, w - 16.0F, def.objBLabel(), s.mainProgB, def.goalB(), "", mainAcc);
			}
		}));

		// Card 4: Mystery Box Quick Row
		cards.add(new QuestCardBlock(20.0F, cy -> {
			float halfW = (w - 6.0F) * 0.5F;
			drawInteractiveButton(c, x, cy, halfW, 20.0F,
					"Blessed Box (" + s.systemBlessedBoxes + ")", SystemQuestClientController.HOLO_CYAN_NEON, s.systemBlessedBoxes > 0, () -> {
						playChime(client, 1.35F);
						JsonObject p = new JsonObject();
						p.addProperty("tier", "blessed");
						sendAction("system_open_box", p);
					});
			drawInteractiveButton(c, x + halfW + 6.0F, cy, halfW, 20.0F,
					"Sovereign Box (" + s.systemSovereignBoxes + ")", SystemQuestClientController.HOLO_VIOLET, s.systemSovereignBoxes > 0, () -> {
						playChime(client, 1.48F);
						JsonObject p = new JsonObject();
						p.addProperty("tier", "sovereign");
						sendAction("system_open_box", p);
					});
		}));

		float availH = h - 15.0F;
		int maxStart = computeMaxQuestScroll(cards, availH);
		lastMaxQuestScroll = maxStart;
		int scrollRow = MathHelper.clamp(SystemQuestClientController.getQuestScrollRow(), 0, maxStart);

		c.drawTextTrimmed("ACTIVE QUESTS", x + 2.0F, y + 1.5F, w - 68.0F, SystemQuestClientController.HOLO_CYAN_ICE);
		drawInteractiveButton(c, x + w - 54.0F, y, 24.0F, 12.0F, "▲", SystemQuestClientController.HOLO_CYAN_NEON, scrollRow > 0, () -> {
			playClick(client, 1.15F);
			SystemQuestClientController.setQuestScrollRow(scrollRow - 1);
		});
		drawInteractiveButton(c, x + w - 26.0F, y, 24.0F, 12.0F, "▼", SystemQuestClientController.HOLO_CYAN_NEON, scrollRow < maxStart, () -> {
			playClick(client, 1.15F);
			SystemQuestClientController.setQuestScrollRow(scrollRow + 1);
		});
		y += 15.0F;

		float bottomLimit = y + availH + 1.0F;
		for (int i = scrollRow; i < cards.size(); i++) {
			QuestCardBlock block = cards.get(i);
			if (y + block.height() > bottomLimit) {
				break;
			}
			block.drawer().draw(y);
			y += block.height() + 5.0F;
		}
	}

	private static int computeMaxQuestScroll(List<QuestCardBlock> cards, float availH) {
		for (int start = 0; start < cards.size(); start++) {
			float sum = 0.0F;
			boolean allFit = true;
			for (int i = start; i < cards.size(); i++) {
				if (i > start) sum += 5.0F;
				sum += cards.get(i).height();
				if (sum > availH + 1.0F) {
					allFit = false;
					break;
				}
			}
			if (allFit) {
				return start;
			}
		}
		return Math.max(0, cards.size() - 1);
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
		String stat = cur + "/" + goal + (unit == null ? "" : unit);
		int statW = c.tr.getWidth(stat);
		c.drawTextTrimmed("· " + (label == null ? "" : label), x, y, w - statW - 10.0F, SystemQuestClientController.HOLO_TEXT_WHITE);
		c.drawTextTrimmed(stat, x + w - statW, y, statW + 4.0F, cur >= goal ? SystemQuestClientController.HOLO_EMERALD : SystemQuestClientController.HOLO_CYAN_ICE);
		float ratio = goal <= 0 ? 1.0F : (cur / (float) goal);
		c.drawProgressBar(x, y + 10.0F, w, 3.8F, ratio, cur >= goal ? SystemQuestClientController.HOLO_EMERALD : accent);
	}

	private static void buildShadowsTab3D(MinecraftClient client, HoloCanvas3D c, ClientStateSnapshot s, float x, float y, float w, float h) {
		String ariseKey = HardcoreToolsClient.getKeyLabel(HardcoreToolsClient.shadowAriseKey, "Z");
		long elapsedSec = Math.max(0L, (System.currentTimeMillis() - s.systemSyncTimestampMs) / 1000L);

		// Top Monarch Army Control Bar
		c.drawCard(x, y, w, 34.0F, SystemQuestClientController.HOLO_VIOLET, false);
		c.drawTextTrimmed("Shadow Army · " + s.shadowArmy.size() + " / " + s.maxShadows,
				x + 8.0F, y + 6.0F, w - 108.0F, SystemQuestClientController.HOLO_VIOLET);
		c.drawTextTrimmed("Press [" + ariseKey + "] near a fallen soul to extract.",
				x + 8.0F, y + 19.0F, w - 108.0F, SystemQuestClientController.HOLO_TEXT_MUTED);

		String toggleLabel = s.shadowsSummoned ? ("Recall [" + ariseKey + "]") : ("Summon [" + ariseKey + "]");
		drawInteractiveButton(c, x + w - 98.0F, y + 8.0F, 90.0F, 18.0F, toggleLabel,
				s.shadowsSummoned ? SystemQuestClientController.HOLO_EMERALD : SystemQuestClientController.HOLO_VIOLET,
				!s.shadowArmy.isEmpty(), () -> {
					playChime(client, s.shadowsSummoned ? 0.90F : 1.32F);
					sendAction("system_toggle_shadows", new JsonObject());
				});
		y += 40.0F;

		if (s.shadowArmy.isEmpty()) {
			float emptyH = h - 42.0F;
			c.drawCard(x, y, w, emptyH, SystemQuestClientController.HOLO_CYAN_SOFT, false);
			float cy = y + emptyH * 0.5F - 12.0F;
			c.drawCenteredTrimmed("No Shadows Extracted", x + w * 0.5F, cy, w - 20.0F, SystemQuestClientController.HOLO_VIOLET);
			c.drawCenteredTrimmed("Slay mobs and press [" + ariseKey + "] near their soul.",
					x + w * 0.5F, cy + 15.0F, w - 20.0F, SystemQuestClientController.HOLO_CYAN_ICE);
			return;
		}

		boolean needsScroll = s.shadowArmy.size() > 3;
		int visibleRows = needsScroll ? 2 : 3;
		int maxStart = needsScroll ? Math.max(0, s.shadowArmy.size() - visibleRows) : 0;
		int startIdx = MathHelper.clamp(SystemQuestClientController.getShadowScrollRow(), 0, maxStart);

		if (needsScroll) {
			c.drawTextTrimmed("Soldiers " + (startIdx + 1) + "-" + Math.min(s.shadowArmy.size(), startIdx + visibleRows) + " of " + s.shadowArmy.size(),
					x + 2.0F, y + 1.5F, w - 64.0F, SystemQuestClientController.HOLO_TEXT_MUTED);
			drawInteractiveButton(c, x + w - 54.0F, y, 24.0F, 12.0F, "▲", SystemQuestClientController.HOLO_VIOLET, startIdx > 0, () -> {
				playClick(client, 1.15F);
				SystemQuestClientController.setShadowScrollRow(startIdx - 1);
			});
			drawInteractiveButton(c, x + w - 26.0F, y, 24.0F, 12.0F, "▼", SystemQuestClientController.HOLO_VIOLET, startIdx < maxStart, () -> {
				playClick(client, 1.15F);
				SystemQuestClientController.setShadowScrollRow(startIdx + 1);
			});
			y += 15.0F;
		}

		float rowH = needsScroll ? 44.0F : 36.0F;
		float gap = needsScroll ? 6.0F : 4.5F;
		int endIdx = Math.min(s.shadowArmy.size(), startIdx + visibleRows);
		for (int i = startIdx; i < endIdx; i++) {
			ClientStateSnapshot.ShadowSoldierItem sol = s.shadowArmy.get(i);
			int gradeCol = switch (sol.grade) {
				case "Commander" -> SystemQuestClientController.HOLO_VIOLET;
				case "Knight" -> SystemQuestClientController.HOLO_CYAN_NEON;
				case "Elite" -> SystemQuestClientController.HOLO_CYAN_SOFT;
				default -> SystemQuestClientController.HOLO_CYAN_ICE;
			};
			c.drawCard(x, y, w, rowH, gradeCol, false);
			c.drawTextTrimmed(sol.name + " · " + sol.grade, x + 8.0F, y + 5.5F, w - 82.0F, gradeCol);

			int liveRegen = Math.max(0, sol.regenSecs - (int) elapsedSec);
			String stateStr;
			int stateCol;
			if (!s.shadowsSummoned) {
				stateStr = "Recalled";
				stateCol = SystemQuestClientController.HOLO_TEXT_MUTED;
			} else if (liveRegen > 0) {
				stateStr = "Regen " + liveRegen + "s";
				stateCol = SystemQuestClientController.HOLO_GOLD;
			} else {
				stateStr = "Summoned";
				stateCol = SystemQuestClientController.HOLO_EMERALD;
			}
			c.drawTextTrimmed(stateStr + " · Kills: " + sol.kills, x + 8.0F, y + (needsScroll ? 22.0F : 19.5F), w - 82.0F, stateCol);

			final String targetUid = sol.uid;
			drawInteractiveButton(c, x + w - 70.0F, y + (rowH - 16.0F) * 0.5F, 62.0F, 16.0F, "Dismiss",
					SystemQuestClientController.HOLO_URGENT_RED, true, () -> {
						playClick(client, 0.85F);
						JsonObject p = new JsonObject();
						p.addProperty("uid", targetUid);
						sendAction("system_dismiss_shadow", p);
					});
			y += rowH + gap;
		}
	}

	private static void buildSkillsAndTitlesTab3D(MinecraftClient client, HoloCanvas3D c, ClientStateSnapshot s, float x, float y, float w, float h) {
		String skillKey = HardcoreToolsClient.getKeyLabel(HardcoreToolsClient.hunterSkillKey, "X");
		long elapsedSec = Math.max(0L, (System.currentTimeMillis() - s.systemSyncTimestampMs) / 1000L);
		int liveCd = Math.max(0, s.runeCooldownSecs - (int) elapsedSec);
		String cdText = liveCd > 0 ? (liveCd + "s") : "READY";

		int subTab = SystemQuestClientController.getSkillsSubTab();
		float halfW = (w - 6.0F) * 0.5F;

		drawInteractiveButton(c, x, y, halfW, 16.0F,
				"Runes [" + skillKey + "] · " + cdText,
				subTab == 0 ? SystemQuestClientController.HOLO_VIOLET : SystemQuestClientController.HOLO_TEXT_MUTED,
				true, () -> {
					if (SystemQuestClientController.getSkillsSubTab() != 0) {
						playClick(client, 1.18F);
						SystemQuestClientController.setSkillsSubTab(0);
					}
				});

		List<SystemQuestFeature.TitleDef> titles = SystemQuestFeature.TITLE_DEFS;
		drawInteractiveButton(c, x + halfW + 6.0F, y, halfW, 16.0F,
				"Titles · " + s.unlockedTitles.size() + "/" + titles.size(),
				subTab == 1 ? SystemQuestClientController.HOLO_GOLD : SystemQuestClientController.HOLO_TEXT_MUTED,
				true, () -> {
					if (SystemQuestClientController.getSkillsSubTab() != 1) {
						playClick(client, 1.18F);
						SystemQuestClientController.setSkillsSubTab(1);
					}
				});
		y += 22.0F;

		if (subTab == 0) {
			// Spacious 2×2 Rune Skill Grid (62px tall per card — zero crowding!)
			float colGap = 6.0F;
			float cardW = (w - colGap) * 0.5F;
			float runeH = 62.0F;
			List<SystemQuestFeature.RuneDef> runes = SystemQuestFeature.RUNE_DEFS;
			for (int i = 0; i < runes.size(); i++) {
				SystemQuestFeature.RuneDef r = runes.get(i);
				int col = i % 2;
				int row = i / 2;
				float rx = x + col * (cardW + colGap);
				float ry = y + row * (runeH + 6.0F);

				boolean unlocked = s.unlockedRunes.contains(r.id()) || s.systemLevel >= r.unlockLevel();
				boolean equipped = r.id().equals(s.equippedRuneId);
				int acc = equipped ? SystemQuestClientController.HOLO_VIOLET
						: (unlocked ? SystemQuestClientController.HOLO_CYAN_NEON : SystemQuestClientController.HOLO_TEXT_MUTED);

				c.drawCard(rx, ry, cardW, runeH, acc, false);
				String cdBadge = r.cooldownSecs() + "s CD";
				int cdW = c.tr.getWidth(cdBadge);
				c.drawTextTrimmed(r.name(), rx + 8.0F, ry + 6.5F, cardW - cdW - 20.0F,
						unlocked ? SystemQuestClientController.HOLO_TEXT_WHITE : SystemQuestClientController.HOLO_TEXT_MUTED);
				c.drawTextTrimmed(cdBadge, rx + cardW - 8.0F - cdW, ry + 6.5F, cdW + 4.0F, SystemQuestClientController.HOLO_CYAN_ICE);

				c.drawTextTrimmed(r.desc(), rx + 8.0F, ry + 21.5F, cardW - 16.0F, SystemQuestClientController.HOLO_TEXT_MUTED);

				String btnLbl = equipped ? ("Equipped [" + skillKey + "]")
						: (unlocked ? "Equip" : ("Unlock Lv." + r.unlockLevel()));
				final String rid = r.id();
				drawInteractiveButton(c, rx + cardW - 92.0F, ry + 40.5F, 84.0F, 15.0F, btnLbl, acc,
						unlocked && !equipped, () -> {
							playChime(client, 1.32F);
							JsonObject p = new JsonObject();
							p.addProperty("id", rid);
							sendAction("system_equip_rune", p);
						});
			}
		} else {
			// Spacious 3-Row Scrollable Secret Titles View
			int maxTitleStart = Math.max(0, titles.size() - 3);
			int tStart = MathHelper.clamp(SystemQuestClientController.getTitleScrollRow(), 0, maxTitleStart);

			c.drawTextTrimmed("Unlocked Titles (" + s.unlockedTitles.size() + "/" + titles.size() + ")",
					x + 2.0F, y + 1.5F, w - 64.0F, SystemQuestClientController.HOLO_GOLD);
			drawInteractiveButton(c, x + w - 54.0F, y, 24.0F, 12.0F, "▲", SystemQuestClientController.HOLO_GOLD, tStart > 0, () -> {
				playClick(client, 1.15F);
				SystemQuestClientController.setTitleScrollRow(tStart - 1);
			});
			drawInteractiveButton(c, x + w - 26.0F, y, 24.0F, 12.0F, "▼", SystemQuestClientController.HOLO_GOLD, tStart < maxTitleStart, () -> {
				playClick(client, 1.15F);
				SystemQuestClientController.setTitleScrollRow(tStart + 1);
			});
			y += 15.0F;

			float titleRowH = 37.0F;
			int tEnd = Math.min(titles.size(), tStart + 3);
			for (int i = tStart; i < tEnd; i++) {
				SystemQuestFeature.TitleDef td = titles.get(i);
				boolean unlocked = s.unlockedTitles.contains(td.id()) || "awakened_one".equals(td.id());
				boolean active = td.id().equals(s.activeTitleId);
				int acc = active ? SystemQuestClientController.HOLO_GOLD
						: (unlocked ? SystemQuestClientController.HOLO_CYAN_SOFT : SystemQuestClientController.HOLO_TEXT_MUTED);

				c.drawCard(x, y, w, titleRowH, acc, false);
				String nameText = unlocked ? td.name() : "??? Secret Title";
				String subText = unlocked ? td.bonusDesc() : ("Hint: " + td.secretHint());
				c.drawTextTrimmed(nameText, x + 8.0F, y + 6.0F, w - 82.0F,
						unlocked ? SystemQuestClientController.HOLO_GOLD : SystemQuestClientController.HOLO_TEXT_MUTED);
				c.drawTextTrimmed(subText, x + 8.0F, y + 20.0F, w - 82.0F,
						unlocked ? SystemQuestClientController.HOLO_TEXT_WHITE : SystemQuestClientController.HOLO_TEXT_MUTED);

				String btnLbl = active ? "Active" : (unlocked ? "Equip" : "Locked");
				final String tid = td.id();
				drawInteractiveButton(c, x + w - 70.0F, y + 10.5F, 62.0F, 16.0F, btnLbl, acc,
						unlocked && !active, () -> {
							playChime(client, 1.35F);
							JsonObject p = new JsonObject();
							p.addProperty("id", tid);
							sendAction("system_equip_title", p);
						});
				y += titleRowH + 4.5F;
			}
		}
	}

	private static void buildStoreTab3D(MinecraftClient client, HoloCanvas3D c, ClientStateSnapshot s, float x, float y, float w, float h) {
		List<SystemQuestFeature.ShopEntry> entries = SystemQuestFeature.SHOP_ITEMS;
		int totalPages = Math.max(1, (entries.size() + 3) / 4);
		int maxPage = totalPages - 1;
		int page = MathHelper.clamp(SystemQuestClientController.getStoreScrollRow(), 0, maxPage);

		// Header + Paging Buttons
		c.drawTextTrimmed("SYSTEM STORE · Page " + (page + 1) + "/" + totalPages,
				x + 2.0F, y + 2.0F, w - 66.0F, SystemQuestClientController.HOLO_GOLD);
		drawInteractiveButton(c, x + w - 54.0F, y, 24.0F, 13.0F, "▲", SystemQuestClientController.HOLO_CYAN_NEON, page > 0, () -> {
			playClick(client, 1.15F);
			SystemQuestClientController.setStoreScrollRow(page - 1);
		});
		drawInteractiveButton(c, x + w - 26.0F, y, 24.0F, 13.0F, "▼", SystemQuestClientController.HOLO_CYAN_NEON, page < maxPage, () -> {
			playClick(client, 1.15F);
			SystemQuestClientController.setStoreScrollRow(page + 1);
		});
		y += 17.0F;

		// Spacious 2 Rows × 2 Columns (4 items per page — dedicated lines for Title, Desc & Buy Button!)
		float colGap = 6.0F;
		float cardW = (w - colGap) * 0.5F;
		float cardH = 54.0F;

		int startIdx = page * 4;
		int endIdx = Math.min(entries.size(), startIdx + 4);
		for (int idx = startIdx; idx < endIdx; idx++) {
			SystemQuestFeature.ShopEntry entry = entries.get(idx);
			int local = idx - startIdx;
			int col = local % 2;
			int row = local / 2;
			float cx = x + col * (cardW + colGap);
			float cy = y + row * (cardH + 6.0F);

			boolean alreadyOwned = ("rune_quicksilver".equals(entry.id()) && (s.unlockedRunes.contains("quicksilver") || s.systemLevel >= 10))
					|| ("rune_stealth".equals(entry.id()) && (s.unlockedRunes.contains("stealth") || s.systemLevel >= 18))
					|| ("rune_rulers".equals(entry.id()) && (s.unlockedRunes.contains("rulers_authority") || s.systemLevel >= 25));
			boolean canAfford = !alreadyOwned && s.systemCoins >= entry.price();
			int acc = alreadyOwned ? SystemQuestClientController.HOLO_EMERALD
					: (canAfford ? SystemQuestClientController.HOLO_CYAN_NEON : SystemQuestClientController.HOLO_TEXT_MUTED);
			c.drawCard(cx, cy, cardW, cardH, acc, false);

			String title = entry.name().replace("« ", "").replace(" »", "");
			String cleanDesc = entry.desc().replace("« ", "").replace(" »", "");
			c.drawTextTrimmed(title, cx + 8.0F, cy + 6.0F, cardW - 16.0F, SystemQuestClientController.HOLO_TEXT_WHITE);
			c.drawTextTrimmed(cleanDesc, cx + 8.0F, cy + 19.5F, cardW - 16.0F, SystemQuestClientController.HOLO_TEXT_MUTED);

			String priceStr = alreadyOwned ? "Owned" : (entry.price() + " G");
			drawInteractiveButton(c, cx + cardW - 70.0F, cy + 34.0F, 62.0F, 15.0F, priceStr,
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
		float boxY = y + 2 * (cardH + 6.0F) + 2.0F;
		float halfW = (w - 6.0F) * 0.5F;
		drawInteractiveButton(c, x, boxY, halfW, 19.0F,
				"Blessed Box (" + s.systemBlessedBoxes + ")", SystemQuestClientController.HOLO_CYAN_NEON, s.systemBlessedBoxes > 0, () -> {
					playChime(client, 1.35F);
					JsonObject p = new JsonObject();
					p.addProperty("tier", "blessed");
					sendAction("system_open_box", p);
				});
		drawInteractiveButton(c, x + halfW + 6.0F, boxY, halfW, 19.0F,
				"Sovereign Box (" + s.systemSovereignBoxes + ")", SystemQuestClientController.HOLO_VIOLET, s.systemSovereignBoxes > 0, () -> {
					playChime(client, 1.48F);
					JsonObject p = new JsonObject();
					p.addProperty("tier", "sovereign");
					sendAction("system_open_box", p);
				});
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
		double theta = Math.toRadians(180.0D - panelYawDeg);
		double alpha = Math.toRadians(-panelPitchDeg);
		double cosT = Math.cos(theta);
		double sinT = Math.sin(theta);
		double cosA = Math.cos(alpha);
		double sinA = Math.sin(alpha);

		Vec3d axisRight = new Vec3d(cosT, 0.0D, -sinT);
		Vec3d axisDown = new Vec3d(-sinA * sinT, -cosA, -sinA * cosT);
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

		void drawTextTrimmed(String str, float x, float y, float maxWidth, int color) {
			if (str == null || str.isEmpty()) return;
			int panelCap = Math.max(8, Math.round(panelWidth - x - 6.0F));
			int limit = Math.max(8, Math.min(panelCap, Math.round(maxWidth)));
			String safe = tr.getWidth(str) > limit ? tr.trimToWidth(str, limit) : str;
			if (safe.isEmpty()) return;
			float pw = tr.getWidth(safe);
			texts.add(new TextCmd(x, y, pw, Text.literal(safe).asOrderedText(), color, true));
		}

		void drawCenteredTrimmed(String str, float cx, float y, float maxWidth, int color) {
			if (str == null || str.isEmpty()) return;
			int maxAllowedByPanel = Math.max(8, Math.round(Math.min(cx - 6.0F, panelWidth - cx - 6.0F) * 2.0F));
			int limit = Math.max(8, Math.min(maxAllowedByPanel, Math.round(maxWidth)));
			String safe = tr.getWidth(str) > limit ? tr.trimToWidth(str, limit) : str;
			if (safe.isEmpty()) return;
			float pw = tr.getWidth(safe);
			float x = cx - pw * 0.5F;
			texts.add(new TextCmd(x, y, pw, Text.literal(safe).asOrderedText(), color, true));
		}

		void drawWindowFrame(float x, float y, float w, float h, int accentColor, float alpha, boolean scanlines) {
			// Outer additive cyan corona bloom in 3D air
			int glowEdge = withAlpha(accentColor, 0.24F * alpha);
			int glowZero = withAlpha(accentColor, 0.0F);
			fillGlowGradV(x - 3.0F, y - 5.0F, x + w + 3.0F, y, -0.25F, glowZero, glowEdge);
			fillGlowGradV(x - 3.0F, y + h, x + w + 3.0F, y + h + 5.0F, -0.25F, glowEdge, glowZero);

			// Translucent deep cyan-navy glass plane
			fillBgGradient(x, y, x + w, y + h,
					withAlpha(0xE2040E1D, alpha),
					withAlpha(0xEC081C36, alpha));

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
			fillGlow(x - 1.0F, y - 1.0F, x + len, y + 1.2F, 1.30F, cornerCol);
			fillGlow(x - 1.0F, y - 1.0F, x + 1.2F, y + len, 1.30F, cornerCol);
			fillGlow(x + w - len, y - 1.0F, x + w + 1.0F, y + 1.2F, 1.30F, cornerCol);
			fillGlow(x + w - 1.2F, y - 1.0F, x + w + 1.0F, y + len, 1.30F, cornerCol);
			fillGlow(x - 1.0F, y + h - 1.2F, x + len, y + h + 1.0F, 1.30F, cornerCol);
			fillGlow(x - 1.0F, y + h - len, x + 1.2F, y + h + 1.0F, 1.30F, cornerCol);
			fillGlow(x + w - len, y + h - 1.2F, x + w + 1.0F, y + h + 1.0F, 1.30F, cornerCol);
			fillGlow(x + w - 1.2F, y + h - len, x + w + 1.0F, y + h + 1.0F, 1.30F, cornerCol);
		}

		void drawCard(float x, float y, float w, float h, int accentColor, boolean hovered) {
			fillCard(x, y, x + w, y + h, hovered ? 0xDC0F2A4C : 0xCA081A31);
			fillFg(x, y, x + w, y + 0.9F, withAlpha(accentColor, hovered ? 0.88F : 0.45F));
			fillFg(x, y + h - 0.9F, x + w, y + h, withAlpha(accentColor, hovered ? 0.68F : 0.28F));
			fillFg(x, y, x + 2.0F, y + h, withAlpha(accentColor, hovered ? 1.0F : 0.78F));
			fillFg(x + w - 0.9F, y, x + w, y + h, withAlpha(accentColor, 0.30F));
		}

		void drawButton(float x, float y, float w, float h, String label, int accentColor, boolean hovered, boolean enabled) {
			int bg = !enabled ? 0x8006101D : (hovered ? withAlpha(accentColor, 0.34F) : 0xCC081B33);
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

			drawCenteredTrimmed(label, x + w * 0.5F, y + (h - 8.0F) * 0.5F, Math.max(6.0F, w - 6.0F), textCol);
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
			// HoloCanvas3D owns its quad lists and is discarded right after flush(), so no defensive copy is needed.
			batchQueue.submitCustom(matrices, layer, (entry, vc) -> {
				for (int i = 0, n = quads.size(); i < n; i++) {
					emitQuad(entry, vc, quads.get(i), zSign >= 0.0F);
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
