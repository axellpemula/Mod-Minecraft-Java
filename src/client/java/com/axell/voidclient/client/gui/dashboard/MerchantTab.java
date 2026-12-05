package com.axell.voidclient.client.gui.dashboard;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.feature.MerchantFeature;
import com.axell.voidclient.client.gui.*;
import com.google.gson.JsonObject;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/** Dashboard tab #19: Merchant. */
final class MerchantTab extends DashboardTab {
	MerchantTab(VoidDashboardScreen dash) {
		super(dash);
	}

	// ==================== TAB 19: MERCHANT DECREE (VILLAGER TRADE & BREEDING MASTER) ====================
	@Override
	int render(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "MERCHANT DECREE");
		y += 18;

		int heroH = 42;
		CrimsonTheme.drawCard(ctx, x, y, w, heroH, false, CrimsonTheme.EMERALD);
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, icon("merchant"), x + 9, y + 11,
				0.0F, 0.0F, 20, 20, 64, 64, 64, 64);
		ctx.drawTextWithShadow(textRenderer, s.nearbyVillagers.size() + " Villagers Nearby",
				x + 35, y + 8, CrimsonTheme.TEXT_PRIMARY);
		ctx.drawTextWithShadow(textRenderer, "Side dock also active inside any Villager trade window",
				x + 35, y + 21, CrimsonTheme.TEXT_SECONDARY);
		y += heroH + 6;

		int half = (w - 6) / 2;
		drawActionBtn(ctx, x, y, half, 20, "Restock All", 0xFF0F766E, clipTop, clipBot, mx, my,
				() -> sendAction("merchant_village_restock", new JsonObject()));
		drawActionBtn(ctx, x + half + 6, y, w - half - 6, 20, "1-Emerald All", 0xFF059669, clipTop, clipBot, mx, my,
				() -> sendAction("merchant_village_discount", new JsonObject()));
		y += 24;

		drawActionBtn(ctx, x, y, half, 19, "Master Lv.5 All", 0xFFB45309, clipTop, clipBot, mx, my,
				() -> sendAction("merchant_village_max_level", new JsonObject()));
		drawActionBtn(ctx, x + half + 6, y, w - half - 6, 19, "Instant Breed", 0xFFBE185D, clipTop, clipBot, mx, my,
				() -> sendAction("merchant_village_breed", new JsonObject()));
		y += 23;

		int bookIdx = Math.floorMod(s.merchantBookIdx, MerchantTradeOverlay.BOOK_PRESETS.length);
		MerchantTradeOverlay.BookPreset preset = MerchantTradeOverlay.BOOK_PRESETS[bookIdx];
		drawActionBtn(ctx, x, y, half, 19, "Book: " + preset.shortLabel() + " ↻", 0xFF334155, clipTop, clipBot, mx, my,
				() -> s.merchantBookIdx = Math.floorMod(s.merchantBookIdx + 1, MerchantTradeOverlay.BOOK_PRESETS.length));
		drawActionBtn(ctx, x + half + 6, y, w - half - 6, 19, "Grow Babies", 0xFF475569, clipTop, clipBot, mx, my,
				() -> sendAction("merchant_village_grow_babies", new JsonObject()));
		y += 24;

		int profIdx = Math.floorMod(s.merchantProfIdx, MerchantFeature.PROFESSIONS.length);
		String selectedProf = MerchantFeature.PROFESSIONS[profIdx];
		String selectedProfLabel = MerchantFeature.formatProfessionName(selectedProf);
		drawActionBtn(ctx, x, y, w, 18, "Target Job: " + selectedProfLabel + "", 0xFF1E293B, clipTop, clipBot, mx, my,
				() -> s.merchantProfIdx = Math.floorMod(s.merchantProfIdx + 1, MerchantFeature.PROFESSIONS.length));
		y += 24;

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "VILLAGE AURAS");
		y += 18;
		y = drawToggleCard(ctx, x, y, w, "Infinite Restock",
				s.merchantInfiniteRestock, clipTop, clipBot, mx, my,
				() -> sendAction("merchant_toggle_restock_aura", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "1-Emerald Discount",
				s.merchantDiscountAura, clipTop, clipBot, mx, my,
				() -> sendAction("merchant_toggle_discount_aura", new JsonObject()));
		y += 6;

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "NEARBY VILLAGERS · " + s.nearbyVillagers.size());
		y += 16;
		if (s.nearbyVillagers.isEmpty()) {
			CrimsonTheme.drawCard(ctx, x, y, w, 24, false, CrimsonTheme.BORDER_SUBTLE);
			ctx.drawTextWithShadow(textRenderer, "Stand near Villagers to inspect & customize",
					x + 8, y + 8, CrimsonTheme.TEXT_MUTED);
			return y + 30;
		}

		for (ClientStateSnapshot.NearbyVillagerItem vil : s.nearbyVillagers) {
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, 28);
			CrimsonTheme.drawCard(ctx, x, y, w, 28, hov, vil.baby ? CrimsonTheme.AMETHYST : CrimsonTheme.EMERALD);

			String header = vil.baby
					? ("Baby Villager · " + vil.dist + "m")
					: (vil.profName + " Lv." + vil.level + " · " + vil.dist + "m");
			ctx.drawTextWithShadow(textRenderer, trimToWidth(header, w - 134), x + 8, y + 5, CrimsonTheme.TEXT_PRIMARY);
			ctx.drawTextWithShadow(textRenderer, trimToWidth(vil.trade, w - 134), x + 8, y + 16, CrimsonTheme.TEXT_SECONDARY);

			if (!vil.baby) {
				final int targetId = vil.id;
				drawActionBtn(ctx, x + w - 124, y + 6, 38, 16, "Reroll", 0xFF6D28D9, clipTop, clipBot, mx, my, () -> {
					JsonObject o = new JsonObject();
					o.addProperty("entityId", targetId);
					sendAction("merchant_reroll", o);
				});
				drawActionBtn(ctx, x + w - 83, y + 6, 40, 16, "Snipe", 0xFF2563EB, clipTop, clipBot, mx, my, () -> {
					JsonObject o = new JsonObject();
					o.addProperty("entityId", targetId);
					o.addProperty("enchantId", preset.id());
					sendAction("merchant_snipe_book", o);
				});
				drawActionBtn(ctx, x + w - 40, y + 6, 36, 16, "Job", 0xFF0F766E, clipTop, clipBot, mx, my, () -> {
					JsonObject o = new JsonObject();
					o.addProperty("entityId", targetId);
					o.addProperty("profession", selectedProf);
					sendAction("merchant_set_profession", o);
				});
			}
			y += 31;
		}
		return y + 8;
	}
}
