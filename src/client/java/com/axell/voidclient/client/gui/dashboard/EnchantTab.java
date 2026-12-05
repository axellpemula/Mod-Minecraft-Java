package com.axell.voidclient.client.gui.dashboard;

import java.util.Locale;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.feature.EnchantFeature;
import com.axell.voidclient.client.gui.*;
import com.google.gson.JsonObject;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/** Dashboard tab #5: Enchants. */
final class EnchantTab extends DashboardTab {
	EnchantTab(VoidDashboardScreen dash) {
		super(dash);
	}

	// ==================== TAB 5: ENCHANTMENTS (NATIVE LV. 25) ====================
	@Override
	int render(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		y = drawTargetEnchantShowcase(ctx, s, x, y, w, clipTop, clipBot, mx, my);

		// Interactive 3D Equipment & Bag Slot Picker (no need to hold items in mainhand!)
		if (!s.gearSlots.isEmpty()) {
			CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "GEAR · " + s.gearSlots.size());
			y += 15;

			int cellW = 24;
			int cellH = 24;
			int gap = 3;
			int cols = Math.max(1, (w + gap) / (cellW + gap));
			int col = 0;
			int rowY = y;

			for (ClientStateSnapshot.GearSlotItem gi : s.gearSlots) {
				int cx = x + col * (cellW + gap);
				boolean selected = (gi.slot == s.selectedEnchantSlot);
				boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, cx, rowY, cellW, cellH);

				drawModernSlotBox(ctx, cx, rowY, cellW, cellH, selected, hov, CrimsonTheme.GOLD);

				ItemStack slotStack = getClientStackAtSlot(gi.slot);
				if (!slotStack.isEmpty()) {
					ctx.drawItem(slotStack, cx + 4, rowY + 4);
					ctx.drawStackOverlay(this.textRenderer, slotStack, cx + 4, rowY + 4);
					if (hov) {
						dash.hoveredTooltipStack = slotStack;
					}
				}
				if (gi.enchantCount > 0) {
					CrimsonTheme.drawCircle(ctx, cx + cellW - 4.0F, rowY + 4.0F, 1.8F, CrimsonTheme.EMERALD);
				}

				final int targetSlot = gi.slot;
				addClippedClick(cx, rowY, cellW, cellH, clipTop, clipBot, () -> {
					s.selectedEnchantSlot = targetSlot;
					JsonObject o = new JsonObject();
					o.addProperty("slot", targetSlot);
					sendAction("select_enchant_slot", o);
				});

				col++;
				if (col >= cols) {
					col = 0;
					rowY += cellH + gap;
				}
			}
			y = (col == 0 ? rowY : rowY + cellH + gap) + 3;
		}

		// Row 1: Selected Item Auto Max (Vanilla vs Over-Enchant Lv. 25) + Clear
		int third = (w - 8) / 3;
		drawActionBtn(ctx, x, y, third, 19, "Max Vanilla", 0xFF2D5B88, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("over25", false);
			o.addProperty("slot", s.selectedEnchantSlot);
			sendAction("enchant_automax", o);
		});
		drawActionBtn(ctx, x + third + 4, y, third, 19, "Max Lv. 25", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("over25", true);
			o.addProperty("slot", s.selectedEnchantSlot);
			sendAction("enchant_automax", o);
		});
		drawActionBtn(ctx, x + (third + 4) * 2, y, w - (third + 4) * 2, 19, "Clear", 0xFF47202B, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("slot", s.selectedEnchantSlot);
			sendAction("enchant_clear", o);
		});
		y += 22;

		// Row 2: 1-Click Batch Auto-Max ALL Gear (Armor + Offhand + Hotbar + Bag!)
		int half = (w - 6) / 2;
		drawActionBtn(ctx, x, y, half, 18, "✦ Max All Vanilla", 0xFF245B42, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("over25", false);
			sendAction("enchant_automax_all", o);
		});
		drawActionBtn(ctx, x + half + 6, y, w - half - 6, 18, "✦ Max All Lv. 25", 0xFF7B2CBF, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("over25", true);
			sendAction("enchant_automax_all", o);
		});
		y += 22;

		y = drawToggleCard(ctx, x, y, w, "God Stack",
				s.bypassEnchantConflicts, clipTop, clipBot, mx, my, () -> sendAction("toggle_bypass_conflicts", new JsonObject()));

		y = drawSliderCard(ctx, "ench_lv", x, y, w, "Enchant Level",
				"Lv. " + s.customEnchantLevel,
				s.customEnchantLevel, 1, 25, clipTop, clipBot, mx, my,
				v -> s.customEnchantLevel = v,
				v -> s.customEnchantLevel = v);

		String q = dash.searchQuery == null ? "" : dash.searchQuery.trim().toLowerCase(Locale.ROOT);
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "ENCHANTMENTS · " + s.enchantCatalog.size());
		y += 16;

		for (ClientStateSnapshot.EnchantItem item : s.enchantCatalog) {
			if (!q.isEmpty() && !item.name.toLowerCase(Locale.ROOT).contains(q) && !item.id.toLowerCase(Locale.ROOT).contains(q)) {
				continue;
			}
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, 22);
			int accent = item.currentLevel > item.maxLevel ? CrimsonTheme.AMETHYST : (item.currentLevel > 0 ? CrimsonTheme.EMERALD : (item.fitsHeld ? CrimsonTheme.CRIMSON : 0));
			CrimsonTheme.drawCard(ctx, x, y, w, 22, hov, accent);

			int nameColor = item.curse ? 0xFFFF6666 : (item.fitsHeld ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_SECONDARY);
			ctx.drawTextWithShadow(textRenderer, trimToWidth(item.name, w - 120), x + 7, y + 4, nameColor);
			String sub = "Max " + EnchantFeature.toRoman(item.maxLevel);
			ctx.drawTextWithShadow(textRenderer, sub, x + 7, y + 13, CrimsonTheme.TEXT_MUTED);

			int rightX = x + w - 4;
			if (item.currentLevel > 0) {
				rightX -= 18;
				drawActionBtn(ctx, rightX, y + 3, 16, 16, "✕", 0xFF5A1D28, clipTop, clipBot, mx, my, () -> {
					JsonObject o = new JsonObject();
					o.addProperty("id", item.id);
					o.addProperty("slot", s.selectedEnchantSlot);
					sendAction("enchant_remove", o);
				});
				rightX -= 4;
			}

			int targetLv = item.maxLevel <= 1 ? 1 : s.customEnchantLevel;
			String applyLabel = "+ " + EnchantFeature.toRoman(targetLv);
			int btnW = Math.max(40, textRenderer.getWidth(applyLabel) + 10);
			rightX -= btnW;
			drawActionBtn(ctx, rightX, y + 3, btnW, 16, applyLabel,
					targetLv > item.maxLevel ? 0xFF7B2CBF : CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
						JsonObject o = new JsonObject();
						o.addProperty("id", item.id);
						o.addProperty("level", targetLv);
						o.addProperty("slot", s.selectedEnchantSlot);
						sendAction("enchant_apply", o);
					});

			if (item.currentLevel > 0) {
				String curTag = item.currentRoman;
				int tagW = textRenderer.getWidth(curTag) + 8;
				CrimsonTheme.drawBadge(ctx, textRenderer, rightX - tagW - 4, y + 5, curTag,
						0x33D86BFF, CrimsonTheme.AMETHYST, CrimsonTheme.AMETHYST);
			}

			y += 25;
		}
		return y;
	}

	private int drawTargetEnchantShowcase(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		ItemStack targetStack = getClientStackAtSlot(s.selectedEnchantSlot);
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, 28);
		CrimsonTheme.drawCard(ctx, x, y, w, 28, hov, targetStack.isEmpty() ? CrimsonTheme.BORDER_SUBTLE : CrimsonTheme.GOLD);

		drawModernSlotBox(ctx, x + 6, y + 4, 20, 20, !targetStack.isEmpty(), hov, CrimsonTheme.GOLD);
		if (!targetStack.isEmpty()) {
			ctx.drawItem(targetStack, x + 8, y + 6);
			ctx.drawStackOverlay(this.textRenderer, targetStack, x + 8, y + 6);

			int slotBadgeW = textRenderer.getWidth(s.targetSlotLabel) + 10;
			CrimsonTheme.drawBadge(ctx, textRenderer, x + w - slotBadgeW - 6, y + 5, s.targetSlotLabel,
					CrimsonTheme.withAlpha(CrimsonTheme.CRIMSON, 64), CrimsonTheme.CRIMSON_BRIGHT, CrimsonTheme.TEXT_SECONDARY);

			ctx.drawTextWithShadow(textRenderer, trimToWidth(targetStack.getName().getString(), w - slotBadgeW - 46), x + 32, y + 5, CrimsonTheme.GOLD);
			if (targetStack.isDamageable()) {
				int rem = targetStack.getMaxDamage() - targetStack.getDamage();
				ctx.drawTextWithShadow(textRenderer, rem + " / " + targetStack.getMaxDamage() + " Durability", x + 32, y + 16, CrimsonTheme.TEXT_SECONDARY);
			} else {
				ctx.drawTextWithShadow(textRenderer, "Selected", x + 32, y + 16, CrimsonTheme.TEXT_MUTED);
			}
			if (hov && inRect(mx, my, x + 6, y + 4, 20, 20)) {
				dash.hoveredTooltipStack = targetStack;
			}
		} else {
			ctx.drawTextWithShadow(textRenderer, "No gear in Armor or Bag",
					x + 32, y + 10, CrimsonTheme.TEXT_MUTED);
		}
		return y + 32;
	}
}
