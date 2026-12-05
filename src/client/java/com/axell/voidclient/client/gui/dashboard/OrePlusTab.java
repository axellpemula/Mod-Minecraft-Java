package com.axell.voidclient.client.gui.dashboard;

import java.util.List;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.state.VoidStateManager;
import com.axell.voidclient.client.gui.*;
import com.google.gson.JsonObject;

import net.minecraft.client.gui.DrawContext;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/** Dashboard tab #3: Ore Plus+. */
final class OrePlusTab extends DashboardTab {
	OrePlusTab(VoidDashboardScreen dash) {
		super(dash);
	}

	// ==================== TAB 3: ORE PLUS+ ====================
	@Override
	int render(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "ORE PLUS+");
		y += 18;
		y = drawToggleCard(ctx, x, y, w, "Ore Plus+",
				s.orePlusEnabled, clipTop, clipBot, mx, my, () -> sendAction("toggle_oreplus", new JsonObject()));

		y = drawSliderCard(ctx, "ore_mult", x, y, w, "Drop Multiplier", "x" + s.orePlusMultiplier,
				s.orePlusMultiplier, 2, 4, clipTop, clipBot, mx, my,
				v -> s.orePlusMultiplier = v,
				v -> sendIntAction("set_ore_multiplier", v));

		int half = (w - 6) / 2;
		drawActionBtn(ctx, x, y, half, 18, "Enable All", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("enable", true);
			sendAction("set_all_ores", o);
		});
		drawActionBtn(ctx, x + half + 6, y, half, 18, "Disable All", 0xFF3A2029, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("enable", false);
			sendAction("set_all_ores", o);
		});
		y += 24;

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "ORES");
		y += 16;
		List<String> keys = VoidStateManager.ALL_ORE_KEYS;
		for (int i = 0; i < keys.size(); i += 2) {
			for (int col = 0; col < 2 && (i + col) < keys.size(); col++) {
				String key = keys.get(i + col);
				int cx = x + col * (half + 6);
				boolean on = Boolean.TRUE.equals(s.ores.getOrDefault(key, true));
				boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, cx, y, half, 20);
				CrimsonTheme.drawCard(ctx, cx, y, half, 20, hov, on ? CrimsonTheme.CRIMSON : 0);
				ctx.drawTextWithShadow(textRenderer, formatIdLabel(key), cx + 7, y + 6, on ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_MUTED);
				CrimsonTheme.drawPillSwitch(ctx, cx + half - 34, y + 3, on, hov);
				addClippedClick(cx, y, half, 20, clipTop, clipBot, () -> {
					JsonObject o = new JsonObject();
					o.addProperty("ore", key);
					sendAction("toggle_single_ore", o);
				});
			}
			y += 23;
		}
		return y;
	}
}
