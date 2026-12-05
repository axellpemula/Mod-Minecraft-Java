package com.axell.voidclient.client.gui.dashboard;

import java.util.Locale;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.gui.*;
import com.google.gson.JsonObject;

import net.minecraft.client.gui.DrawContext;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/** Dashboard tab #14: Console. */
final class ConsoleTab extends DashboardTab {
	ConsoleTab(VoidDashboardScreen dash) {
		super(dash);
	}

	// ==================== TAB 13: COMMAND CONSOLE & GAMEMODE SWITCHER ====================
	@Override
	int render(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		drawActionBtn(ctx, x, y, w, 19, "Run Command", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("command", dash.primaryInput.getText().trim());
			sendAction("console_run", o);
		});
		y += 25;

		String activeGmLabel = formatIdLabel(s.gameMode == null || s.gameMode.isEmpty() ? "survival" : s.gameMode);
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "GAMEMODE · " + activeGmLabel.toUpperCase(Locale.ROOT));
		y += 16;

		int third = (w - 8) / 3;
		drawGameModeBtn(ctx, s, x, y, third, 20, "Creative", "creative", 0xFF7B2D9E, clipTop, clipBot, mx, my);
		drawGameModeBtn(ctx, s, x + third + 4, y, third, 20, "Survival", "survival", 0xFF1F7D50, clipTop, clipBot, mx, my);
		drawGameModeBtn(ctx, s, x + (third + 4) * 2, y, w - (third + 4) * 2, 20, "Hardcore", "hardcore", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my);
		y += 23;

		int half = (w - 6) / 2;
		drawGameModeBtn(ctx, s, x, y, half, 20, "Spectator", "spectator", 0xFF236685, clipTop, clipBot, mx, my);
		drawGameModeBtn(ctx, s, x + half + 6, y, w - half - 6, 20, "Adventure", "adventure", 0xFF8F571B, clipTop, clipBot, mx, my);
		y += 26;

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "WORLD");
		y += 16;
		drawActionBtn(ctx, x, y, third, 18, "Day", 0xFF2D5B88, clipTop, clipBot, mx, my, () -> sendQuick("day"));
		drawActionBtn(ctx, x + third + 4, y, third, 18, "Night", 0xFF29224F, clipTop, clipBot, mx, my, () -> sendQuick("night"));
		drawActionBtn(ctx, x + (third + 4) * 2, y, w - (third + 4) * 2, 18, "Heal & Feed", 0xFF245B42, clipTop, clipBot, mx, my, () -> sendQuick("heal_feed"));
		y += 21;
		drawActionBtn(ctx, x, y, third, 18, "Clear Sky", 0xFF2D5B88, clipTop, clipBot, mx, my, () -> sendQuick("weather_clear"));
		drawActionBtn(ctx, x + third + 4, y, third, 18, "Thunder", 0xFF47335E, clipTop, clipBot, mx, my, () -> sendQuick("weather_thunder"));
		drawActionBtn(ctx, x + (third + 4) * 2, y, w - (third + 4) * 2, 18, "Clear Drops", 0xFF6B2D1D, clipTop, clipBot, mx, my, () -> sendQuick("clear_lag"));
		y += 25;

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "GAMERULES");
		y += 16;
		String[][] rules = {
				{"keepInventory", "Keep Inventory"},
				{"mobGriefing", "Mob Griefing"},
				{"daylightCycle", "Daylight Cycle"},
				{"weatherCycle", "Weather Cycle"},
				{"immediateRespawn", "Immediate Respawn"},
				{"pvp", "Player vs Player"}
		};
		for (String[] rule : rules) {
			String key = rule[0];
			boolean val = Boolean.TRUE.equals(s.gamerules.getOrDefault(key, false));
			y = drawToggleCard(ctx, x, y, w, rule[1], val, clipTop, clipBot, mx, my, () -> {
				JsonObject o = new JsonObject();
				o.addProperty("rule", key);
				sendAction("console_gamerule", o);
			});
		}
		return y;
	}

	private void drawGameModeBtn(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int h,
								 String label, String modeKey, int activeColor, int clipTop, int clipBot, int mx, int my) {
		boolean active = modeKey.equalsIgnoreCase(s.gameMode);
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, h);

		if (active) {
			CrimsonTheme.drawButton(ctx, this.textRenderer, x, y, w, h, trimToWidth("✦ " + label, w - 6), activeColor, hov);
			CrimsonTheme.drawRoundedOutline(ctx, x, y, w, h, 4.5F, 0.65F, CrimsonTheme.GOLD);
		} else {
			int bg = hov ? CrimsonTheme.BG_CARD_HOVER : CrimsonTheme.BG_CARD;
			CrimsonTheme.drawRoundedRect(ctx, x, y, w, h, 4.5F, bg);
			CrimsonTheme.drawRoundedOutline(ctx, x, y, w, h, 4.5F, 0.55F, hov ? activeColor : CrimsonTheme.BORDER_SUBTLE);
			CrimsonTheme.drawRoundedRect(ctx, x + 2.0F, y + 4.0F, 1.2F, h - 8.0F, 0.6F, CrimsonTheme.withAlpha(activeColor, 220));
			String txt = trimToWidth(label, w - 8);
			int tx = x + 3 + (w - 3 - this.textRenderer.getWidth(txt)) / 2;
			int ty = y + (h - 8) / 2;
			ctx.drawTextWithShadow(this.textRenderer, txt, tx, ty, hov ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_SECONDARY);
		}

		addClippedClick(x, y, w, h, clipTop, clipBot, () -> {
			s.gameMode = modeKey;
			if ("hardcore".equals(modeKey)) {
				s.worldHardcore = true;
				s.hasSyncedWorldHardcore = true;
			} else if ("survival".equals(modeKey)) {
				s.worldHardcore = false;
				s.hasSyncedWorldHardcore = true;
			}
			JsonObject o = new JsonObject();
			o.addProperty("mode", modeKey);
			sendAction("set_gamemode", o);
		});
	}
}
