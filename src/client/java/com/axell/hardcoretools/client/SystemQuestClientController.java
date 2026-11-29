package com.axell.hardcoretools.client;

import java.util.ArrayDeque;
import java.util.Deque;

import com.axell.hardcoretools.client.gui.GuiVectorRenderer;
import com.axell.hardcoretools.feature.SystemQuestFeature;
import com.google.gson.JsonObject;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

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

	private record QueuedBanner(String header, String title, String subtitle, int accentColor, String eventKind) {
	}

	private static final Deque<QueuedBanner> BANNER_QUEUE = new ArrayDeque<>();
	private static QueuedBanner activeBanner = null;
	private static long activeBannerStartMs = 0L;

	private SystemQuestClientController() {
	}

	public static void reset() {
		BANNER_QUEUE.clear();
		activeBanner = null;
		activeBannerStartMs = 0L;
	}

	public static void handleServerEvent(String rawJson) {
		JsonObject sys = ClientStateSnapshot.INSTANCE.applySystemEventJson(rawJson);
		if (sys == null) return;
		String event = sys.has("event") && !sys.get("event").isJsonNull() ? sys.get("event").getAsString() : "";
		if (event == null || event.isBlank()) {
			return;
		}
		String header = sys.has("header") ? sys.get("header").getAsString() : "[ ! ] SYSTEM";
		String title = sys.has("title") ? sys.get("title").getAsString() : "";
		String subtitle = sys.has("subtitle") ? sys.get("subtitle").getAsString() : "";
		int accentKind = sys.has("accent") ? sys.get("accent").getAsInt() : SystemQuestFeature.ACCENT_CYAN;
		enqueueBanner(header, title, subtitle, accentColorForKind(accentKind), event);
	}

	public static void enqueueBanner(String header, String title, String subtitle, int accentColor, String eventKind) {
		if (BANNER_QUEUE.size() >= 5) {
			BANNER_QUEUE.pollFirst();
		}
		BANNER_QUEUE.addLast(new QueuedBanner(header, title, subtitle, accentColor, eventKind));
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

	public static void onClientTick(MinecraftClient client) {
		long now = System.currentTimeMillis();
		if (activeBanner != null && (now - activeBannerStartMs) >= BANNER_TOTAL_MS) {
			activeBanner = null;
		}
		if (activeBanner == null && !BANNER_QUEUE.isEmpty() && client != null && client.player != null) {
			activeBanner = BANNER_QUEUE.pollFirst();
			activeBannerStartMs = now;
			playBannerOpenChime(client, activeBanner.eventKind());
		}
	}

	private static void playBannerOpenChime(MinecraftClient client, String kind) {
		if (client.getSoundManager() == null) return;
		String soundId = ("urgent".equals(kind) || "penalty".equals(kind))
				? "block.note_block.pling"
				: "block.amethyst_block.chime";
		float pitch = ("urgent".equals(kind) || "penalty".equals(kind)) ? 0.72F : 1.35F;
		SoundEvent ev = Registries.SOUND_EVENT.get(Identifier.ofVanilla(soundId));
		if (ev != null) {
			client.getSoundManager().play(PositionedSoundInstance.ui(ev, pitch, 0.90F));
		}
	}

	public static void renderHud(DrawContext ctx, RenderTickCounter tickCounter) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.player == null || client.options.hudHidden) {
			return;
		}
		if (ReturnByDeathClientController.isActive()) {
			return;
		}

		// 1. Floating Top-Center Hologram Notification Popup (brief, auto-dismisses cleanly)
		if (activeBanner != null) {
			renderActiveBanner(ctx, client.textRenderer, ctx.getScaledWindowWidth(), activeBanner);
		}

		// 2. Optional 1-Line Minimalist Pinned Quest Tracker (ONLY when gameplay screen is clear & Pin HUD is ON)
		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		if (s.systemAwakened && s.systemEnabled && s.systemPinHud && client.currentScreen == null) {
			renderMinimalPinnedTracker(ctx, client.textRenderer, s, ctx.getScaledWindowWidth());
		}
	}

	private static void renderActiveBanner(DrawContext ctx, TextRenderer tr, int sw, QueuedBanner b) {
		long elapsed = Math.max(0L, System.currentTimeMillis() - activeBannerStartMs);
		if (elapsed >= BANNER_TOTAL_MS) return;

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

		int headerW = tr.getWidth(b.header()) + 28;
		int titleW = tr.getWidth(b.title()) + 32;
		int subW = b.subtitle().isBlank() ? 0 : (tr.getWidth(b.subtitle()) + 28);
		int boxW = MathHelper.clamp(Math.max(headerW, Math.max(titleW, subW)), 210, Math.min(340, sw - 24));
		int fullH = b.subtitle().isBlank() ? 38 : 50;

		float cx = sw * 0.5F;
		float cy = 14.0F + fullH * 0.5F;
		float curH = Math.max(2.0F, fullH * openFactor);
		float x0 = cx - boxW * 0.5F;
		float y0 = cy - curH * 0.5F;

		int accent = b.accentColor();
		float alpha = MathHelper.clamp(openFactor * 1.35F, 0.0F, 1.0F);

		// Horizontal slit laser flash during unfold/fold
		if (openFactor < 0.96F) {
			float beamHalfW = (boxW * 0.58F) * (0.45F + 0.55F * openFactor);
			GuiVectorRenderer.drawLineSegment(ctx, true,
					cx - beamHalfW, cy, cx + beamHalfW, cy,
					3.2F * (1.0F - openFactor * 0.65F),
					withAlpha(accent, alpha * 0.85F), withAlpha(0xFFFFFFFF, alpha));
		}

		if (curH >= 8.0F) {
			drawHologramWindow(ctx, x0, y0, boxW, curH, accent, alpha, true);
		}

		if (openFactor > 0.68F) {
			float textAlpha = MathHelper.clamp((openFactor - 0.68F) / 0.32F, 0.0F, 1.0F);
			int iy = Math.round(cy - fullH * 0.5F);

			// Header line
			ctx.drawCenteredTextWithShadow(tr, b.header(), Math.round(cx), iy + 6, withAlpha(accent, textAlpha));
			// Thin inner divider line
			int divHalf = (boxW / 2) - 18;
			ctx.fill(Math.round(cx) - divHalf, iy + 16, Math.round(cx) + divHalf, iy + 17, withAlpha(accent, textAlpha * 0.42F));
			// Title
			ctx.drawCenteredTextWithShadow(tr, b.title(), Math.round(cx), iy + 21, withAlpha(HOLO_TEXT_WHITE, textAlpha));
			// Subtitle
			if (!b.subtitle().isBlank()) {
				ctx.drawCenteredTextWithShadow(tr, b.subtitle(), Math.round(cx), iy + 34, withAlpha(HOLO_TEXT_MUTED, textAlpha));
			}
		}
	}

	private static void renderMinimalPinnedTracker(DrawContext ctx, TextRenderer tr, ClientStateSnapshot s, int sw) {
		long elapsedSec = Math.max(0L, (System.currentTimeMillis() - s.systemSyncTimestampMs) / 1000L);
		int livePenalty = Math.max(0, s.penaltySecsLeft - (int) elapsedSec);
		int liveUrgent = Math.max(0, s.urgentSecsLeft - (int) elapsedSec);

		String line;
		int accent = HOLO_CYAN_NEON;

		if (livePenalty > 0) {
			accent = HOLO_URGENT_RED;
			line = "[ ! ] PENALTY TRIAL · Survive " + formatSeconds(livePenalty);
		} else if (!s.urgentQuestType.isEmpty() && liveUrgent > 0 && (s.systemPinnedCategory == 0 || s.systemPinnedCategory == 3)) {
			accent = HOLO_URGENT_RED;
			line = "[ ! ] " + buildClientUrgentLabel(s) + " · " + formatSeconds(liveUrgent);
		} else if (s.systemPinnedCategory == 2 || (s.systemPinnedCategory == 0 && s.dailyClaimed)) {
			SystemQuestFeature.ScenarioDef def = SystemQuestFeature.getMainScenarioDef(s.mainChapter);
			boolean done = s.mainProgA >= def.goalA() && (def.goalB() <= 0 || s.mainProgB >= def.goalB());
			if (done) {
				accent = HOLO_GOLD;
				line = "[ ! ] Scenario #" + s.mainChapter + " CLEAR — Press [J]";
			} else if (def.goalB() > 0) {
				line = "[ SYSTEM ] Ch." + s.mainChapter + " · " + s.mainProgA + "/" + def.goalA() + " · " + s.mainProgB + "/" + def.goalB();
			} else {
				line = "[ SYSTEM ] Ch." + s.mainChapter + " · " + def.objALabel() + " " + s.mainProgA + "/" + def.goalA();
			}
		} else {
			boolean dailyDone = s.dailyRun >= s.dailyRunGoal && s.dailyKills >= s.dailyKillsGoal && s.dailyMine >= s.dailyMineGoal;
			if (dailyDone && !s.dailyClaimed) {
				accent = HOLO_EMERALD;
				line = "[ ! ] Daily Quest CLEAR — Press [J] to Claim";
			} else {
				line = "[ SYSTEM ] Daily · " + s.dailyRun + "/" + s.dailyRunGoal + "m · "
						+ s.dailyKills + "/" + s.dailyKillsGoal + " Kills · "
						+ s.dailyMine + "/" + s.dailyMineGoal + " Mine";
			}
		}

		int textW = tr.getWidth(line);
		int pillW = textW + 14;
		int pillH = 15;
		int x = sw - pillW - 7;
		int y = 7;

		ctx.fill(x, y, x + pillW, y + pillH, 0xA805101F);
		ctx.fill(x, y, x + 2, y + pillH, accent);
		ctx.fill(x, y, x + pillW, y + 1, withAlpha(accent, 0.55F));
		ctx.fill(x, y + pillH - 1, x + pillW, y + pillH, withAlpha(accent, 0.35F));
		ctx.drawTextWithShadow(tr, line, x + 7, y + 4, HOLO_TEXT_WHITE);
	}

	public static String buildClientUrgentLabel(ClientStateSnapshot s) {
		return switch (s.urgentQuestType) {
			case "BOSS" -> "Slay " + s.urgentTargetLabel + " " + s.urgentProg + "/" + s.urgentGoal;
			case "SURVIVE_LOW_HP" -> "Defy Death " + s.urgentProg + "/" + s.urgentGoal;
			case "HORDE" -> "Cull Pack " + s.urgentProg + "/" + s.urgentGoal;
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
			DrawContext ctx,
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

	public static void drawCornerBrackets(DrawContext ctx, int x, int y, int w, int h, int len, int color) {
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

	public static void drawHologramCard(DrawContext ctx, int x, int y, int w, int h, int accentColor, boolean hovered) {
		ctx.fill(x, y, x + w, y + h, hovered ? HOLO_BG_CARD_HOVER : HOLO_BG_CARD);
		int bCol = withAlpha(accentColor, hovered ? 0.85F : 0.42F);
		ctx.fill(x, y, x + w, y + 1, bCol);
		ctx.fill(x, y + h - 1, x + w, y + h, withAlpha(accentColor, hovered ? 0.65F : 0.28F));
		ctx.fill(x, y, x + 2, y + h, withAlpha(accentColor, hovered ? 1.0F : 0.72F));
		ctx.fill(x + w - 1, y, x + w, y + h, withAlpha(accentColor, 0.28F));
	}

	public static void drawHologramButton(
			DrawContext ctx,
			TextRenderer tr,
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

		ctx.drawCenteredTextWithShadow(tr, label, x + w / 2, y + (h - 8) / 2, textCol);
	}

	public static void drawHologramBar(DrawContext ctx, int x, int y, int w, int h, float progress, int accentColor) {
		float clamped = MathHelper.clamp(progress, 0.0F, 1.0F);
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
		int outA = MathHelper.clamp(Math.round(baseA * alphaMult), 0, 255);
		return (outA << 24) | (argb & 0x00FFFFFF);
	}
}
