package com.axell.voidclient.client.gui.dashboard;

import java.util.Locale;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.feature.EnchantFeature;
import com.axell.voidclient.client.gui.*;
import com.google.gson.JsonObject;

import net.minecraft.client.gui.DrawContext;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/** Dashboard tab #6: Ench. Books. */
final class EnchantBooksTab extends DashboardTab {
	EnchantBooksTab(VoidDashboardScreen dash) {
		super(dash);
	}

	// ==================== TAB 5: ENCHANTED BOOKS ====================
	@Override
	int render(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		y = drawSliderCard(ctx, "book_lv", x, y, w, "Book Level",
				"Lv. " + s.customBookLevel,
				s.customBookLevel, 1, 25, clipTop, clipBot, mx, my,
				v -> s.customBookLevel = v,
				v -> s.customBookLevel = v);

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "ENCHANTED BOOKS");
		y += 16;
		String q = dash.searchQuery == null ? "" : dash.searchQuery.trim().toLowerCase(Locale.ROOT);

		for (ClientStateSnapshot.EnchantItem item : s.enchantCatalog) {
			if (!q.isEmpty() && !item.name.toLowerCase(Locale.ROOT).contains(q) && !item.id.toLowerCase(Locale.ROOT).contains(q)) {
				continue;
			}
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, 20);
			CrimsonTheme.drawCard(ctx, x, y, w, 20, hov, CrimsonTheme.GOLD);
			ctx.drawTextWithShadow(textRenderer, trimToWidth(item.name, w - 116), x + 7, y + 6, CrimsonTheme.TEXT_PRIMARY);

			int customLv = item.maxLevel <= 1 ? 1 : s.customBookLevel;
			String giveCustom = "Lv. " + EnchantFeature.toRoman(customLv);
			int bw = Math.max(46, textRenderer.getWidth(giveCustom) + 10);
			drawActionBtn(ctx, x + w - bw - 4, y + 2, bw, 16, giveCustom, CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
				JsonObject o = new JsonObject();
				o.addProperty("id", item.id);
				o.addProperty("level", customLv);
				sendAction("give_book", o);
			});

			if (item.maxLevel > 1) {
				String vanLabel = "Max " + EnchantFeature.toRoman(item.maxLevel);
				int vw = textRenderer.getWidth(vanLabel) + 10;
				drawActionBtn(ctx, x + w - bw - vw - 8, y + 2, vw, 16, vanLabel, 0xFF2D5B88, clipTop, clipBot, mx, my, () -> {
					JsonObject o = new JsonObject();
					o.addProperty("id", item.id);
					o.addProperty("level", item.maxLevel);
					sendAction("give_book", o);
				});
			}
			y += 23;
		}
		return y;
	}
}
