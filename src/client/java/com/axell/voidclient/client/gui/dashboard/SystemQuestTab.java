package com.axell.voidclient.client.gui.dashboard;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.VoidModClient;
import com.axell.voidclient.client.SystemQuestClientController;
import com.axell.voidclient.feature.SystemQuestFeature;
import com.axell.voidclient.client.gui.*;
import com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.ClickZone;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/** Dashboard tab #16: System Quest. */
final class SystemQuestTab extends DashboardTab {
	SystemQuestTab(VoidDashboardScreen dash) {
		super(dash);
	}

	// ==================== TAB 16: HUNTER SYSTEM QUEST ====================
	@Override
	int render(GuiGraphics ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		String sysKey = VoidModClient.getKeyLabel(VoidModClient.systemQuestKey, "J");
		String ariseKey = VoidModClient.getKeyLabel(VoidModClient.shadowAriseKey, "Z");
		String skillKey = VoidModClient.getKeyLabel(VoidModClient.hunterSkillKey, "X");
		int rankIdx = SystemQuestFeature.getRankIndex(s.systemLevel);
		String rankCode = SystemQuestFeature.RANK_CODES[rankIdx];
		String rankTitle = SystemQuestFeature.RANK_TITLES[rankIdx];

		int heroH = 60;
		int heroAccent = s.systemMasterEnabled
				? SystemQuestClientController.HOLO_CYAN_NEON
				: SystemQuestClientController.HOLO_TEXT_MUTED;
		SystemQuestClientController.drawHologramCard(ctx, x, y, w, heroH, heroAccent, false);
		ctx.blit(RenderPipelines.GUI_TEXTURED, icon("system_quest"), x + 8, y + 12, 0.0F, 0.0F, 34, 34, 64, 64, 64, 64);

		int tx = x + 48;
		ctx.drawString(this.textRenderer,
				s.systemMasterEnabled
						? ("[ ! ] SYSTEM · " + rankCode + " · Lv." + s.systemLevel)
						: "[ SYSTEM OFF ]",
				tx, y + 8, heroAccent);
		String line2;
		if (!s.systemMasterEnabled) {
			line2 = "Disabled — Pure Vanilla gameplay.";
		} else if (s.systemAwakened) {
			line2 = rankTitle + " · " + s.systemCoins + "G · Shadows " + s.shadowArmy.size() + "/" + s.maxShadows + " · " + s.systemStatPoints + " SP";
		} else {
			line2 = "Dormant — Awakens automatically during play.";
		}
		ctx.drawString(this.textRenderer, trimToWidth(line2, w - 56), tx, y + 22, SystemQuestClientController.HOLO_TEXT_WHITE);
		ctx.drawString(this.textRenderer,
				"Keys: [" + sysKey + "] System  ·  [" + ariseKey + "] Arise  ·  [" + skillKey + "] Skill",
				tx, y + 37, SystemQuestClientController.HOLO_TEXT_MUTED);
		y += heroH + 8;

		CrimsonTheme.drawSectionHeader(ctx, this.textRenderer, x, y, w, "SYSTEM SWITCH");
		y += 18;
		y = drawToggleCard(ctx, x, y, w, "Enable System Quest",
				s.systemMasterEnabled, clipTop, clipBot, mx, my,
				() -> sendAction("system_toggle_master", new JsonObject()));
		y += 4;

		int openH = 24;
		boolean canOpenWindow = s.systemMasterEnabled && s.systemAwakened;
		boolean hovOpen = canOpenWindow && inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, openH);
		String openLbl = !s.systemMasterEnabled
				? "[ SYSTEM OFF ]"
				: (s.systemAwakened
						? ("[ ! ] OPEN 3D SYSTEM  [" + sysKey + "]")
						: "[ AWAITING AWAKENING ]");
		SystemQuestClientController.drawHologramButton(ctx, this.textRenderer, x, y, w, openH,
				openLbl, SystemQuestClientController.HOLO_CYAN_NEON, hovOpen, canOpenWindow);
		if (canOpenWindow && inClip(mx, my, clipTop, clipBot)) {
			int fy = Math.max(y, clipTop);
			int fh = Math.min(y + openH, clipBot) - fy;
			if (fh > 0) {
				dash.clickZones.add(new ClickZone(x, fy, w, fh, () -> {
					if (this.client != null) {
						this.client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.32F));
						this.client.setScreen(new SystemQuestScreen());
					}
				}));
			}
		}
		y += openH + 10;

		if (s.systemMasterEnabled) {
			CrimsonTheme.drawSectionHeader(ctx, this.textRenderer, x, y, w, "OPTIONS");
			y += 18;
			if (s.systemAwakened) {
				y = drawToggleCard(ctx, x, y, w, "Active Buffs & Quests",
						s.systemEnabled, clipTop, clipBot, mx, my,
						() -> sendAction("system_toggle_enabled", new JsonObject()));
			}
			y = drawToggleCard(ctx, x, y, w, "Daily Penalty Trial",
					s.systemPenaltyEnabled, clipTop, clipBot, mx, my,
					() -> sendAction("system_toggle_penalty", new JsonObject()));
			y = drawToggleCard(ctx, x, y, w, "3D Quest Pin",
					s.systemPinHud, clipTop, clipBot, mx, my,
					() -> sendAction("system_toggle_pin_hud", new JsonObject()));
		}

		return y + 6;
	}
}
