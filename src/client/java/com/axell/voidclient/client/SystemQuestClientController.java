package com.axell.voidclient.client;

import com.axell.voidclient.client.compat.ClientCompat;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import com.axell.voidclient.client.gui.GuiVectorRenderer;
import com.axell.voidclient.client.gui.SystemQuestScreen;
import com.axell.voidclient.client.mixin.CameraAccessor;
import com.axell.voidclient.feature.SystemQuestFeature;
import com.google.gson.JsonObject;

public final class SystemQuestClientController {
	// Classic Manhwa Cyan-Blue Hologram Palette
	public static final int HOLO_BG_DEEP = 0xE6050F1E;
	public static final int HOLO_BG_CARD = 0xCC091B32;
	public static final int HOLO_BG_CARD_HOVER = 0xDC0E2847;
	public static final int HOLO_CYAN_NEON = 0xFF00E5FF;
	public static final int HOLO_CYAN_SOFT = 0xFF38BDF8;
	public static final int HOLO_CYAN_ICE = 0xFFB8F2FF;
	public static final int HOLO_TEXT_WHITE = 0xFFF0FAFF;
	public static final int HOLO_TEXT_MUTED = 0xFF8BB8D8;
	public static final int HOLO_GOLD = 0xFFFFCA3A;
	public static final int HOLO_EMERALD = 0xFF2EE59D;
	public static final int HOLO_URGENT_RED = 0xFFFF2E63;
	public static final int HOLO_VIOLET = 0xFFC084FC;

	private static final long BANNER_UNFOLD_MS = 210L;
	private static final long BANNER_HOLD_MS = 3700L;
	private static final long BANNER_FOLD_MS = 260L;
	private static final long BANNER_TOTAL_MS = BANNER_UNFOLD_MS + BANNER_HOLD_MS + BANNER_FOLD_MS;

	private static final long WINDOW_UNFOLD_MS = 195L;
	private static final long WINDOW_FOLD_MS = 165L;

	public record BannerRenderSnapshot(
			String header,
			String title,
			String subtitle,
			int accentColor,
			String eventKind,
			float openFactor
	) {
	}

	private record QueuedBanner(String header, String title, String subtitle, int accentColor, String eventKind) {
	}

	private static final Deque<QueuedBanner> BANNER_QUEUE = new ArrayDeque<>();
	private static QueuedBanner activeBanner = null;
	private static long activeBannerStartMs = 0L;

	// 3D World-Space Interactive Window State
	private static boolean windowOpen = false;
	private static long windowStateChangeMs = 0L;
	private static float windowAnchorYaw = 0.0F;
	private static float windowAnchorPitch = 0.0F;
	private static boolean windowAnchorInitialized = false;
	private static int activeTab = 0; // 0 = STATUS, 1 = QUESTS, 2 = SHADOWS, 3 = SKILLS & TITLES, 4 = STORE
	private static int skillsSubTab = 0; // 0 = RUNE SKILLS, 1 = TITLES
	private static int questScrollRow = 0;
	private static int shadowScrollRow = 0;
	private static int titleScrollRow = 0;
	private static int storeScrollRow = 0;
	private static float orbitYaw = 0.0F;
	private static float orbitPitch = 0.0F;
	private static boolean pendingSuddenAwakening = false;
	private static int suddenAwakeningGraceTicks = 0;

	private SystemQuestClientController() {
	}

	public static void reset() {
		BANNER_QUEUE.clear();
		activeBanner = null;
		activeBannerStartMs = 0L;
		windowOpen = false;
		windowStateChangeMs = 0L;
		windowAnchorInitialized = false;
		skillsSubTab = 0;
		questScrollRow = 0;
		shadowScrollRow = 0;
		titleScrollRow = 0;
		storeScrollRow = 0;
		orbitYaw = 0.0F;
		orbitPitch = 0.0F;
		pendingSuddenAwakening = false;
		suddenAwakeningGraceTicks = 0;
	}

	public static void notifyWindowOpened(Minecraft client) {
		long now = System.currentTimeMillis();
		if (!windowOpen) {
			windowOpen = true;
			windowStateChangeMs = now;
		}
		orbitYaw = 0.0F;
		orbitPitch = 0.0F;
		if (client != null && client.player != null) {
			windowAnchorYaw = client.player.getYRot();
			windowAnchorPitch = Mth.clamp(client.player.getXRot() * 0.45F, -14.0F, 14.0F);
			windowAnchorInitialized = true;
		}
	}

	public static void notifyWindowClosed() {
		if (windowOpen) {
			windowOpen = false;
			windowStateChangeMs = System.currentTimeMillis();
		}
		orbitYaw = 0.0F;
		orbitPitch = 0.0F;
	}

	public static void recenterWindowToPlayer(Minecraft client) {
		orbitYaw = 0.0F;
		orbitPitch = 0.0F;
		if (client != null && client.player != null) {
			windowAnchorYaw = client.player.getYRot();
			windowAnchorPitch = Mth.clamp(client.player.getXRot() * 0.45F, -14.0F, 14.0F);
			windowAnchorInitialized = true;
		}
	}

	public static void addCameraOrbit(float deltaYaw, float deltaPitch) {
		orbitYaw = Mth.wrapDegrees(orbitYaw + deltaYaw);
		orbitPitch = Mth.clamp(orbitPitch + deltaPitch, -65.0F, 65.0F);
	}

	public static void applyCameraOrbit(Camera camera, boolean thirdPerson, float tickProgress) {
		if (!windowOpen || camera == null) {
			return;
		}
		if (Math.abs(orbitYaw) < 0.01F && Math.abs(orbitPitch) < 0.01F) {
			return;
		}
		CameraAccessor acc = (CameraAccessor) camera;
		Minecraft client = Minecraft.getInstance();
		if (!thirdPerson) {
			acc.void$setRotation(
					ClientCompat.camYaw(camera) + orbitYaw,
					Mth.clamp(ClientCompat.camPitch(camera) + orbitPitch, -85.0F, 85.0F)
			);
		} else if (client != null && client.player != null) {
			Vec3 eyePos = client.player.getEyePosition(tickProgress);
			double rad = Math.toRadians(windowAnchorYaw);
			Vec3 forward = new Vec3(-Math.sin(rad), 0.0D, Math.cos(rad));
			Vec3 midPivot = eyePos.add(forward.scale(0.48D));
			acc.void$setPos(midPivot);
			acc.void$setRotation(
					ClientCompat.camYaw(camera) + orbitYaw,
					Mth.clamp(ClientCompat.camPitch(camera) + orbitPitch, -75.0F, 75.0F)
			);
			acc.void$moveBy(-acc.void$clipToSpace(2.65F), 0.0F, 0.0F);
		}
	}

	public static boolean isWindowOpen() {
		return windowOpen;
	}

	public static float getWindowOpenFactor() {
		long elapsed = Math.max(0L, System.currentTimeMillis() - windowStateChangeMs);
		if (windowOpen) {
			if (elapsed >= WINDOW_UNFOLD_MS) return 1.0F;
			float t = elapsed / (float) WINDOW_UNFOLD_MS;
			return 1.0F - (float) Math.pow(1.0F - t, 3.0D);
		} else {
			if (windowStateChangeMs == 0L || elapsed >= WINDOW_FOLD_MS) return 0.0F;
			float t = elapsed / (float) WINDOW_FOLD_MS;
			return Math.max(0.0F, 1.0F - t * t);
		}
	}

	public static float getWindowAnchorYaw() {
		return windowAnchorYaw;
	}

	public static void setWindowAnchorYaw(float yaw) {
		windowAnchorYaw = yaw;
	}

	public static float getWindowAnchorPitch() {
		return windowAnchorPitch;
	}

	public static boolean isWindowAnchorInitialized() {
		return windowAnchorInitialized;
	}

	public static int getActiveTab() {
		return activeTab;
	}

	public static void setActiveTab(int tab) {
		activeTab = Mth.clamp(tab, 0, 4);
		questScrollRow = 0;
		shadowScrollRow = 0;
		titleScrollRow = 0;
		storeScrollRow = 0;
	}

	public static int getSkillsSubTab() {
		return skillsSubTab;
	}

	public static void setSkillsSubTab(int sub) {
		skillsSubTab = Mth.clamp(sub, 0, 1);
		titleScrollRow = 0;
	}

	public static int getQuestScrollRow() {
		return questScrollRow;
	}

	public static void setQuestScrollRow(int row) {
		questScrollRow = Math.max(0, row);
	}

	public static int getShadowScrollRow() {
		return shadowScrollRow;
	}

	public static void setShadowScrollRow(int row) {
		shadowScrollRow = Math.max(0, row);
	}

	public static int getTitleScrollRow() {
		return titleScrollRow;
	}

	public static void setTitleScrollRow(int row) {
		titleScrollRow = Math.max(0, row);
	}

	public static int getStoreScrollRow() {
		return storeScrollRow;
	}

	public static void setStoreScrollRow(int row) {
		storeScrollRow = Math.max(0, row);
	}

	public static BannerRenderSnapshot getActiveBannerSnapshot() {
		QueuedBanner b = activeBanner;
		if (b == null) return null;
		long elapsed = Math.max(0L, System.currentTimeMillis() - activeBannerStartMs);
		if (elapsed >= BANNER_TOTAL_MS) return null;

		float openFactor;
		if (elapsed < BANNER_UNFOLD_MS) {
			float t = elapsed / (float) BANNER_UNFOLD_MS;
			openFactor = 1.0F - (float) Math.pow(1.0F - t, 3.0D);
		} else if (elapsed < BANNER_UNFOLD_MS + BANNER_HOLD_MS) {
			openFactor = 1.0F;
		} else {
			float t = (elapsed - BANNER_UNFOLD_MS - BANNER_HOLD_MS) / (float) BANNER_FOLD_MS;
			openFactor = Math.max(0.0F, 1.0F - t * t);
		}
		return new BannerRenderSnapshot(b.header(), b.title(), b.subtitle(), b.accentColor(), b.eventKind(), openFactor);
	}

	public static void handleServerEvent(String rawJson) {
		JsonObject sys = ClientStateSnapshot.INSTANCE.applySystemEventJson(rawJson);
		if (sys == null || !ClientStateSnapshot.INSTANCE.systemMasterEnabled) return;
		String event = sys.has("event") && !sys.get("event").isJsonNull() ? sys.get("event").getAsString() : "";
		if (event == null || event.isBlank()) {
			return;
		}
		if ("awaken_prompt".equals(event)) {
			if (!ClientStateSnapshot.INSTANCE.systemAwakened) {
				pendingSuddenAwakening = true;
				suddenAwakeningGraceTicks = 6;
			}
			return;
		}
		String header = sys.has("header") ? sys.get("header").getAsString() : "[ ! ] SYSTEM";
		String title = sys.has("title") ? sys.get("title").getAsString() : "";
		String subtitle = sys.has("subtitle") ? sys.get("subtitle").getAsString() : "";
		int accentKind = sys.has("accent") ? sys.get("accent").getAsInt() : SystemQuestFeature.ACCENT_CYAN;
		enqueueBanner(header, title, subtitle, accentColorForKind(accentKind), event);
	}

	public static void enqueueBanner(String header, String title, String subtitle, int accentColor, String eventKind) {
		if (!ClientStateSnapshot.INSTANCE.systemMasterEnabled) return;
		if (BANNER_QUEUE.size() >= 5) {
			BANNER_QUEUE.pollFirst();
		}
		BANNER_QUEUE.addLast(new QueuedBanner(
				VoidModClient.resolveDynamicKeyTokens(header),
				VoidModClient.resolveDynamicKeyTokens(title),
				VoidModClient.resolveDynamicKeyTokens(subtitle),
				accentColor,
				eventKind
		));
	}

	public static int accentColorForKind(int kind) {
		return switch (kind) {
			case SystemQuestFeature.ACCENT_GOLD -> HOLO_GOLD;
			case SystemQuestFeature.ACCENT_URGENT_RED -> HOLO_URGENT_RED;
			case SystemQuestFeature.ACCENT_EMERALD -> HOLO_EMERALD;
			case SystemQuestFeature.ACCENT_MONARCH_VIOLET -> HOLO_VIOLET;
			default -> HOLO_CYAN_NEON;
		};
	}

	public static void onClientTick(Minecraft client) {
		if (!ClientStateSnapshot.INSTANCE.systemMasterEnabled) {
			BANNER_QUEUE.clear();
			activeBanner = null;
			pendingSuddenAwakening = false;
			if (client != null && client.screen instanceof SystemQuestScreen) {
				client.setScreen(null);
			}
			return;
		}
		long now = System.currentTimeMillis();
		if (activeBanner != null && (now - activeBannerStartMs) >= BANNER_TOTAL_MS) {
			activeBanner = null;
		}
		if (activeBanner == null && !BANNER_QUEUE.isEmpty() && client != null && client.player != null) {
			activeBanner = BANNER_QUEUE.pollFirst();
			activeBannerStartMs = now;
			playBannerOpenChime(client, activeBanner.eventKind());
		}

		// Sudden Automatic 3D System Awakening Manifestation!
		if (pendingSuddenAwakening && client != null && client.player != null) {
			if (ClientStateSnapshot.INSTANCE.systemAwakened) {
				pendingSuddenAwakening = false;
			} else if (client.screen == null && !ReturnByDeathClientController.isActive()
					&& !com.axell.voidclient.client.autopilot.AutoPilotController.isControlling()) {
				// (never pops up while Auto Pilot plays: an open screen pauses the bot, mobs would get free hits)
				if (suddenAwakeningGraceTicks > 0) {
					suddenAwakeningGraceTicks--;
				} else {
					pendingSuddenAwakening = false;
					SoundEvent beaconEv = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.withDefaultNamespace("block.beacon.activate"));
					SoundEvent chimeEv = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.withDefaultNamespace("block.amethyst_block.chime"));
					if (beaconEv != null) {
						client.getSoundManager().play(SimpleSoundInstance.forUI(beaconEv, 1.42F, 0.75F));
					}
					if (chimeEv != null) {
						client.getSoundManager().play(SimpleSoundInstance.forUI(chimeEv, 1.28F, 0.95F));
					}
					client.setScreen(new SystemQuestScreen());
				}
			} else {
				// Wait patiently until the player finishes closing their inventory/chest/pause menu
				suddenAwakeningGraceTicks = 12;
			}
		}
	}

	private static void playBannerOpenChime(Minecraft client, String kind) {
		if (client.getSoundManager() == null) return;
		String soundId = ("urgent".equals(kind) || "penalty".equals(kind))
				? "block.note_block.pling"
				: "block.amethyst_block.chime";
		float pitch = ("urgent".equals(kind) || "penalty".equals(kind)) ? 0.72F : 1.35F;
		SoundEvent ev = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.withDefaultNamespace(soundId));
		if (ev != null) {
			client.getSoundManager().play(SimpleSoundInstance.forUI(ev, pitch, 0.90F));
		}
	}

	public static void renderHud(GuiGraphics ctx, DeltaTracker tickCounter) {
		// All System Quest holograms (Notification Popups, [J] Window & Optional Pin Badge)
		// now render as true 3D World-Space floating holograms in front of the local character
		// via SystemHologramWorldRenderer (client-only, visible only to the Player).
	}

	public static String buildClientUrgentLabel(ClientStateSnapshot s) {
		return switch (s.urgentQuestType) {
			case "BOSS" -> "Slay " + s.urgentTargetLabel + " " + s.urgentProg + "/" + s.urgentGoal;
			case "SURVIVE_LOW_HP" -> "Defy Death " + s.urgentProg + "/" + s.urgentGoal;
			case "HORDE" -> "Cull Pack " + s.urgentProg + "/" + s.urgentGoal;
			case "STORM_TRIAL" -> "Tempest Cull " + s.urgentProg + "/" + s.urgentGoal;
			case "MOONLIGHT_HUNT" -> "Blood Moon " + s.urgentProg + "/" + s.urgentGoal;
			case "HELLGATE_BLITZ" -> "Crimson Blitz " + s.urgentProg + "/" + s.urgentGoal;
			case "ABYSS_VEIN" -> "Deep Vein Rush " + s.urgentProg + "/" + s.urgentGoal;
			default -> "Urgent Quest";
		};
	}

	public static String formatSeconds(int totalSecs) {
		int clamped = Math.max(0, totalSecs);
		int m = clamped / 60;
		int sec = clamped % 60;
		return String.format("%d:%02d", m, sec);
	}

	// =========================================================================
	// Reusable Classic Cyan-Blue Hologram Primitives
	// =========================================================================

	public static void drawHologramWindow(
			GuiGraphics ctx,
			float x,
			float y,
			float w,
			float h,
			int accentColor,
			float alpha,
			boolean scanlines
	) {
		int ix = Math.round(x);
		int iy = Math.round(y);
		int iw = Math.max(2, Math.round(w));
		int ih = Math.max(2, Math.round(h));

		// Soft outer additive neon halo
		GuiVectorRenderer.submitQuads(ctx, true, x - 4.0F, y - 4.0F, x + w + 4.0F, y + h + 4.0F, (vc, pose) -> {
			int glow = withAlpha(accentColor, 0.16F * alpha);
			int zero = withAlpha(accentColor, 0.0F);
			// Top & bottom feather glow
			GuiVectorRenderer.putQuad(vc, pose, x, y - 3.5F, zero, x, y, glow, x + w, y, glow, x + w, y - 3.5F, zero);
			GuiVectorRenderer.putQuad(vc, pose, x, y + h, glow, x, y + h + 3.5F, zero, x + w, y + h + 3.5F, zero, x + w, y + h, glow);
		});

		// Translucent deep navy-cyan glass backdrop
		ctx.fillGradient(ix, iy, ix + iw, iy + ih,
				withAlpha(0xEE040E1C, alpha),
				withAlpha(0xF2081B33, alpha));

		// Subtle horizontal hologram scanlines + slow sweeping shimmer bar
		if (scanlines && ih >= 18) {
			int scanCol = withAlpha(accentColor, 0.045F * alpha);
			for (int sy = iy + 3; sy < iy + ih - 2; sy += 4) {
				ctx.fill(ix + 2, sy, ix + iw - 2, sy + 1, scanCol);
			}
			float sweepPhase = ((System.currentTimeMillis() % 3200L) / 3200.0F);
			int sweepY = iy + 2 + Math.round((ih - 6) * sweepPhase);
			ctx.fill(ix + 2, sweepY, ix + iw - 2, Math.min(iy + ih - 2, sweepY + 2), withAlpha(accentColor, 0.09F * alpha));
		}

		// Crisp outer neon border
		int borderMain = withAlpha(accentColor, 0.85F * alpha);
		int borderInner = withAlpha(HOLO_CYAN_ICE, 0.22F * alpha);
		ctx.fill(ix, iy, ix + iw, iy + 1, borderMain);
		ctx.fill(ix, iy + ih - 1, ix + iw, iy + ih, borderMain);
		ctx.fill(ix, iy, ix + 1, iy + ih, borderMain);
		ctx.fill(ix + iw - 1, iy, ix + iw, iy + ih, borderMain);

		// Inner hairline inset frame
		if (iw > 8 && ih > 8) {
			ctx.fill(ix + 2, iy + 2, ix + iw - 2, iy + 3, borderInner);
			ctx.fill(ix + 2, iy + ih - 3, ix + iw - 2, iy + ih - 2, borderInner);
		}

		// Bright Manhwa L-shaped corner brackets
		drawCornerBrackets(ctx, ix, iy, iw, ih, Math.min(10, Math.min(iw, ih) / 3), withAlpha(0xFFE0FFFF, alpha));
	}

	public static void drawCornerBrackets(GuiGraphics ctx, int x, int y, int w, int h, int len, int color) {
		if (len < 2) return;
		// Top-left
		ctx.fill(x - 1, y - 1, x + len, y + 1, color);
		ctx.fill(x - 1, y - 1, x + 1, y + len, color);
		// Top-right
		ctx.fill(x + w - len, y - 1, x + w + 1, y + 1, color);
		ctx.fill(x + w - 1, y - 1, x + w + 1, y + len, color);
		// Bottom-left
		ctx.fill(x - 1, y + h - 1, x + len, y + h + 1, color);
		ctx.fill(x - 1, y + h - len, x + 1, y + h + 1, color);
		// Bottom-right
		ctx.fill(x + w - len, y + h - 1, x + w + 1, y + h + 1, color);
		ctx.fill(x + w - 1, y + h - len, x + w + 1, y + h + 1, color);
	}

	public static void drawHologramCard(GuiGraphics ctx, int x, int y, int w, int h, int accentColor, boolean hovered) {
		ctx.fill(x, y, x + w, y + h, hovered ? HOLO_BG_CARD_HOVER : HOLO_BG_CARD);
		int bCol = withAlpha(accentColor, hovered ? 0.85F : 0.42F);
		ctx.fill(x, y, x + w, y + 1, bCol);
		ctx.fill(x, y + h - 1, x + w, y + h, withAlpha(accentColor, hovered ? 0.65F : 0.28F));
		ctx.fill(x, y, x + 2, y + h, withAlpha(accentColor, hovered ? 1.0F : 0.72F));
		ctx.fill(x + w - 1, y, x + w, y + h, withAlpha(accentColor, 0.28F));
	}

	public static void drawHologramButton(
			GuiGraphics ctx,
			Font tr,
			int x,
			int y,
			int w,
			int h,
			String label,
			int accentColor,
			boolean hovered,
			boolean enabled
	) {
		int bg = !enabled ? 0x8807111E : (hovered ? withAlpha(accentColor, 0.30F) : 0xCC081A30);
		int border = !enabled ? 0x44526D82 : (hovered ? 0xFFE6FFFF : withAlpha(accentColor, 0.85F));
		int textCol = !enabled ? 0xFF5A7690 : (hovered ? 0xFFFFFFFF : HOLO_TEXT_WHITE);

		ctx.fill(x, y, x + w, y + h, bg);
		ctx.fill(x, y, x + w, y + 1, border);
		ctx.fill(x, y + h - 1, x + w, y + h, border);
		ctx.fill(x, y, x + 1, y + h, border);
		ctx.fill(x + w - 1, y, x + w, y + h, border);

		String safeLabel = tr.plainSubstrByWidth(label == null ? "" : label, Math.max(8, w - 8));
		ctx.drawCenteredString(tr, safeLabel, x + w / 2, y + (h - 8) / 2, textCol);
	}

	public static void drawHologramBar(GuiGraphics ctx, int x, int y, int w, int h, float progress, int accentColor) {
		float clamped = Mth.clamp(progress, 0.0F, 1.0F);
		ctx.fill(x, y, x + w, y + h, 0xCC040B16);
		ctx.fill(x, y, x + w, y + 1, withAlpha(accentColor, 0.32F));
		ctx.fill(x, y + h - 1, x + w, y + h, withAlpha(accentColor, 0.22F));
		int fillW = Math.round((w - 2) * clamped);
		if (fillW > 0) {
			ctx.fill(x + 1, y + 1, x + 1 + fillW, y + h - 1, withAlpha(accentColor, 0.92F));
			// Crisp highlight along top pixel of filled bar
			ctx.fill(x + 1, y + 1, x + 1 + fillW, y + 2, withAlpha(0xFFFFFFFF, 0.45F));
		}
	}

	public static int withAlpha(int argb, float alphaMult) {
		int baseA = (argb >>> 24) & 0xFF;
		if (baseA == 0) baseA = 255;
		int outA = Mth.clamp(Math.round(baseA * alphaMult), 0, 255);
		return (outA << 24) | (argb & 0x00FFFFFF);
	}
}
