package com.axell.voidclient.client.gui.dashboard;

import java.util.Locale;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.gui.*;
import com.google.gson.JsonObject;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/** Dashboard tab #4: Weapons (All-Weapons / Bag Forge / Aim & FOV). */
final class WeaponsTab extends DashboardTab {
	WeaponsTab(VoidDashboardScreen dash) {
		super(dash);
	}

	// ==================== TAB 4: LIVE WEAPON DAMAGE & COMBAT AIM STUDIO ====================
	@Override
	int render(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		// Top Mode Switcher: [ ⚔ All-Weapons ] | [ 🎒 Bag Forge ] | [ 🎯 Aim & FOV ]
		int gap = 4;
		int thirdW = (w - gap * 2) / 3;
		int lastW = w - (thirdW + gap) * 2;
		String[] subLabels = { "⚔ All-Weapons", "🎒 Bag Forge", "🎯 Aim & FOV" };
		int[] subWidths = { thirdW, thirdW, lastW };

		int sx = x;
		for (int i = 0; i < 3; i++) {
			int bw = subWidths[i];
			boolean active = (s.weaponStudioSubMode == i);
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, sx, y, bw, 19);
			CrimsonTheme.drawSubtleButton(ctx, textRenderer, sx, y, bw, 19,
					trimToWidth(subLabels[i], bw - 6), active, hov);
			if (i == 2 && (s.aimbotEnabled || s.aimSilentEnabled)) {
				CrimsonTheme.drawCircle(ctx, sx + bw - 5.0F, y + 5.0F, 1.9F, CrimsonTheme.EMERALD);
			}
			final int targetSub = i;
			addClippedClick(sx, y, bw, 19, clipTop, clipBot, () -> {
				if (s.weaponStudioSubMode != targetSub) {
					s.weaponStudioSubMode = targetSub;
					dash.contentScroll = 0;
					dash.targetContentScroll = 0;
					dash.configureInputForActiveTab();
				}
			});
			sx += bw + gap;
		}
		y += 23;

		return switch (s.weaponStudioSubMode) {
			case 1 -> renderBagWeaponForgeSubMode(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 2 -> renderCombatAimSubMode(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			default -> renderWeaponCatalogSubMode(ctx, s, x, y, w, clipTop, clipBot, mx, my);
		};
	}

	private int renderWeaponCatalogSubMode(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		int activeOverrides = 0;
		for (ClientStateSnapshot.WeaponCatalogItem wc : s.weaponCatalog) {
			if (wc.overridden) activeOverrides++;
		}

		// 1. Master Live Toggle
		y = drawToggleCard(ctx, x, y, w,
				activeOverrides > 0 ? ("Weapon Overrides · " + activeOverrides + " Active") : "Weapon Overrides",
				s.weaponStudioEnabled, clipTop, clipBot, mx, my,
				() -> sendAction("toggle_weapon_studio", new JsonObject()));

		// 2. Global Weapon Multiplier Strip
		boolean multChanged = Math.abs(s.globalWeaponMultiplier - 1.0) > 1e-4;
		CrimsonTheme.drawCard(ctx, x, y, w, 34, false, multChanged ? CrimsonTheme.GOLD : CrimsonTheme.BORDER_SUBTLE);
		ctx.drawTextWithShadow(textRenderer, "Global Multiplier", x + 8, y + 5, CrimsonTheme.TEXT_PRIMARY);
		String multBadge = String.format(Locale.US, "%.2fx", s.globalWeaponMultiplier).replaceAll("0+x$", "x").replaceAll("\\.x$", ".0x");
		int mbW = textRenderer.getWidth(multBadge) + 10;
		CrimsonTheme.drawBadge(ctx, textRenderer, x + w - mbW - 6, y + 4, multBadge,
				CrimsonTheme.withAlpha(multChanged ? CrimsonTheme.GOLD : CrimsonTheme.CRIMSON, 48),
				multChanged ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_SECONDARY,
				multChanged ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_PRIMARY);

		double[] multPresets = { 0.5, 1.0, 1.5, 2.0, 5.0, 10.0 };
		int mpGap = 3;
		int resetBtnW = 52;
		int availMultW = w - 16 - resetBtnW - mpGap;
		int mpW = Math.max(24, (availMultW - mpGap * (multPresets.length - 1)) / multPresets.length);
		int mpX = x + 8;
		for (double mp : multPresets) {
			boolean sel = Math.abs(s.globalWeaponMultiplier - mp) < 1e-3;
			String lbl = (mp == Math.rint(mp)) ? ((int) mp + "x") : (mp + "x");
			boolean mHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, mpX, y + 17, mpW, 14);
			CrimsonTheme.drawSubtleButton(ctx, textRenderer, mpX, y + 17, mpW, 14, lbl, sel, mHov);
			final double targetMult = mp;
			addClippedClick(mpX, y + 17, mpW, 14, clipTop, clipBot, () -> {
				s.globalWeaponMultiplier = targetMult;
				JsonObject o = new JsonObject();
				o.addProperty("value", targetMult);
				sendAction("set_global_weapon_mult", o);
			});
			mpX += mpW + mpGap;
		}
		drawActionBtn(ctx, x + w - resetBtnW - 6, y + 17, resetBtnW, 14, "Reset All", 0xFF5A1D28, clipTop, clipBot, mx, my, () -> {
			s.globalWeaponMultiplier = 1.0;
			sendAction("reset_all_catalog_weapons", new JsonObject());
		});
		y += 38;

		// 3. Target Live Damage Slider + 1-Click Power Presets
		int sliderVal = Math.max(1, Math.min(500, (int) Math.round(s.pendingCatalogDamage)));
		y = drawSliderCard(ctx, "cat_wpn_dmg", x, y, w, "Target Damage",
				formatWeaponStat(s.pendingCatalogDamage) + " DMG",
				sliderVal, 1, 500, clipTop, clipBot, mx, my,
				v -> s.pendingCatalogDamage = v,
				v -> s.pendingCatalogDamage = v);

		int[] dmgPresets = { 10, 25, 50, 100, 250, 500, 1000, 9999 };
		int dpGap = 3;
		int dpCount = dmgPresets.length + 1; // + "×2"
		int dpW = Math.max(22, (w - dpGap * (dpCount - 1)) / dpCount);
		int dpX = x;
		for (int dp : dmgPresets) {
			boolean sel = Math.abs(s.pendingCatalogDamage - dp) < 1e-3;
			String lbl = dp >= 1000 ? (dp == 1000 ? "1K" : "9999") : Integer.toString(dp);
			boolean dHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, dpX, y, dpW, 15);
			CrimsonTheme.drawSubtleButton(ctx, textRenderer, dpX, y, dpW, 15, lbl, sel, dHov);
			final double chosen = dp;
			addClippedClick(dpX, y, dpW, 15, clipTop, clipBot, () -> s.pendingCatalogDamage = chosen);
			dpX += dpW + dpGap;
		}
		int lastW = Math.max(22, (x + w) - dpX);
		boolean x2Hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, dpX, y, lastW, 15);
		CrimsonTheme.drawSubtleButton(ctx, textRenderer, dpX, y, lastW, 15, "×2", false, x2Hov);
		addClippedClick(dpX, y, lastW, 15, clipTop, clipBot, () ->
				s.pendingCatalogDamage = Math.min(1_000_000.0, Math.max(1.0, Math.round(s.pendingCatalogDamage * 2.0 * 100.0) / 100.0)));
		y += 19;

		// 4. Category Filter Pills: All | Swords | Axes & Mace | Ranged | Tools
		String[] catLabels = { "All", "Swords", "Axes & Mace", "Ranged", "Tools" };
		int cGap = 3;
		int cW = (w - cGap * (catLabels.length - 1)) / catLabels.length;
		for (int ci = 0; ci < catLabels.length; ci++) {
			int cx = x + ci * (cW + cGap);
			int btnW = (ci == catLabels.length - 1) ? (x + w - cx) : cW;
			boolean cAct = (s.weaponCategoryFilter == ci);
			boolean cHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, cx, y, btnW, 16);
			CrimsonTheme.drawSubtleButton(ctx, textRenderer, cx, y, btnW, 16,
					trimToWidth(catLabels[ci], btnW - 6), cAct, cHov);
			final int chosenCat = ci;
			addClippedClick(cx, y, btnW, 16, clipTop, clipBot, () -> {
				s.weaponCategoryFilter = chosenCat;
				dash.contentScroll = 0;
				dash.targetContentScroll = 0;
			});
		}
		y += 20;

		// 5. Filtered Live All-Weapons Catalog Rows
		String q = dash.searchQuery == null ? "" : dash.searchQuery.trim().toLowerCase(Locale.ROOT);
		String reqCat = switch (s.weaponCategoryFilter) {
			case 1 -> "sword";
			case 2 -> "axe_mace";
			case 3 -> "ranged";
			case 4 -> "tool";
			default -> "";
		};

		int shown = 0;
		for (ClientStateSnapshot.WeaponCatalogItem item : s.weaponCatalog) {
			if (!reqCat.isEmpty() && !reqCat.equals(item.category)) continue;
			if (!q.isEmpty() && !item.name.toLowerCase(Locale.ROOT).contains(q) && !item.id.toLowerCase(Locale.ROOT).contains(q)) {
				continue;
			}
			shown++;

			int rowH = 26;
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, rowH);
			int accent = item.overridden ? (s.weaponStudioEnabled ? CrimsonTheme.EMERALD : CrimsonTheme.GOLD) : 0;
			CrimsonTheme.drawCard(ctx, x, y, w, rowH, hov, accent);

			// 3D Weapon Icon
			drawModernSlotBox(ctx, x + 4, y + 3, 20, 20, item.overridden, hov, CrimsonTheme.GOLD);
			Identifier ident = Identifier.tryParse(item.id);
			if (ident != null && Registries.ITEM.containsId(ident)) {
				ItemStack preview = new ItemStack(Registries.ITEM.get(ident));
				ctx.drawItem(preview, x + 6, y + 5);
				if (hov && inRect(mx, my, x + 4, y + 3, 20, 20)) {
					dash.hoveredTooltipStack = preview;
				}
			}

			// Right-side Controls: [↺] (if overridden) | [-] | [+] | [Set <val>]
			int rightX = x + w - 4;
			String setLabel = "Set " + formatWeaponStat(s.pendingCatalogDamage);
			int setBtnW = Math.max(44, textRenderer.getWidth(setLabel) + 10);
			rightX -= setBtnW;
			drawActionBtn(ctx, rightX, y + 5, setBtnW, 16, setLabel, CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
				JsonObject o = new JsonObject();
				o.addProperty("id", item.id);
				o.addProperty("damage", s.pendingCatalogDamage);
				sendAction("set_catalog_weapon", o);
			});

			rightX -= 18;
			drawActionBtn(ctx, rightX, y + 5, 15, 16, "+", 0xFF245B42, clipTop, clipBot, mx, my, () -> {
				JsonObject o = new JsonObject();
				o.addProperty("id", item.id);
				o.addProperty("damage", Math.min(1_000_000.0, item.activeDamage + 1.0));
				sendAction("set_catalog_weapon", o);
			});

			rightX -= 17;
			drawActionBtn(ctx, rightX, y + 5, 15, 16, "-", 0xFF2D3A4B, clipTop, clipBot, mx, my, () -> {
				JsonObject o = new JsonObject();
				o.addProperty("id", item.id);
				o.addProperty("damage", Math.max(0.0, item.activeDamage - 1.0));
				sendAction("set_catalog_weapon", o);
			});

			if (item.overridden) {
				rightX -= 19;
				drawActionBtn(ctx, rightX, y + 5, 16, 16, "↺", 0xFF5A1D28, clipTop, clipBot, mx, my, () -> {
					JsonObject o = new JsonObject();
					o.addProperty("id", item.id);
					sendAction("reset_catalog_weapon", o);
				});
			}

			int availTextW = Math.max(40, rightX - (x + 29) - 4);
			ctx.drawTextWithShadow(textRenderer, trimToWidth(item.name, availTextW), x + 28, y + 4, CrimsonTheme.TEXT_PRIMARY);

			String statLine = item.overridden
					? (formatWeaponStat(item.vanillaDamage) + " → " + formatWeaponStat(item.activeDamage) + " DMG")
					: ("ranged".equals(item.category) && !item.id.endsWith("trident")
							? (formatWeaponStat(item.vanillaDamage) + " DMG")
							: (formatWeaponStat(item.vanillaDamage) + " DMG · " + formatWeaponStat(item.vanillaSpeed) + " SPD"));
			int subCol = item.overridden
					? (s.weaponStudioEnabled ? CrimsonTheme.EMERALD : CrimsonTheme.GOLD)
					: CrimsonTheme.TEXT_MUTED;
			ctx.drawTextWithShadow(textRenderer, trimToWidth(statLine, availTextW), x + 28, y + 15, subCol);

			y += rowH + 3;
		}

		if (shown == 0) {
			CrimsonTheme.drawCard(ctx, x, y, w, 24, false, 0);
			ctx.drawTextWithShadow(textRenderer, "No matching weapons found.", x + 10, y + 8, CrimsonTheme.TEXT_MUTED);
			y += 28;
		}
		return y;
	}

	private int renderBagWeaponForgeSubMode(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		ClientStateSnapshot.BagWeaponItem selected = null;
		for (ClientStateSnapshot.BagWeaponItem bw : s.bagWeapons) {
			if (bw.slot == s.selectedWeaponSlot) {
				selected = bw;
				break;
			}
		}
		if (selected == null && !s.bagWeapons.isEmpty()) {
			selected = s.bagWeapons.get(0);
			s.selectedWeaponSlot = selected.slot;
		}

		// 1. Selected Bag Weapon Showcase Card
		ItemStack targetStack = selected != null ? getClientStackAtSlot(selected.slot) : ItemStack.EMPTY;
		int showH = 34;
		boolean showHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, showH);
		int showAccent = selected == null ? CrimsonTheme.BORDER_SUBTLE
				: (selected.customItem ? CrimsonTheme.AMETHYST : (selected.catalogOverridden ? CrimsonTheme.EMERALD : CrimsonTheme.GOLD));
		CrimsonTheme.drawCard(ctx, x, y, w, showH, showHov, showAccent);
		drawModernSlotBox(ctx, x + 6, y + 7, 20, 20, !targetStack.isEmpty(), showHov, CrimsonTheme.GOLD);

		if (selected != null && !targetStack.isEmpty()) {
			ctx.drawItem(targetStack, x + 8, y + 9);
			ctx.drawStackOverlay(this.textRenderer, targetStack, x + 8, y + 9);
			if (showHov && inRect(mx, my, x + 6, y + 7, 20, 20)) {
				dash.hoveredTooltipStack = targetStack;
			}

			String badgeTxt = selected.customItem ? "CUSTOM FORGED" : (selected.catalogOverridden ? "CATALOG LIVE" : s.selectedWeaponSlotLabel);
			int badgeCol = selected.customItem ? CrimsonTheme.AMETHYST : (selected.catalogOverridden ? CrimsonTheme.EMERALD : CrimsonTheme.CRIMSON_BRIGHT);
			int bw = textRenderer.getWidth(badgeTxt) + 10;
			CrimsonTheme.drawBadge(ctx, textRenderer, x + w - bw - 6, y + 5, badgeTxt,
					CrimsonTheme.withAlpha(badgeCol, 48), badgeCol, badgeCol);

			ctx.drawTextWithShadow(textRenderer, trimToWidth(selected.name, w - bw - 44), x + 32, y + 6, CrimsonTheme.GOLD);
			String statsSub = formatWeaponStat(selected.vanillaDamage) + " → " + formatWeaponStat(selected.currentDamage)
					+ " DMG  ·  " + formatWeaponStat(selected.currentSpeed) + " SPD";
			ctx.drawTextWithShadow(textRenderer, trimToWidth(statsSub, w - 40), x + 32, y + 19,
					selected.customItem ? CrimsonTheme.AMETHYST : CrimsonTheme.TEXT_SECONDARY);
		} else {
			ctx.drawTextWithShadow(textRenderer, "No item in Hotbar or Bag", x + 32, y + 13, CrimsonTheme.TEXT_MUTED);
		}
		y += showH + 5;

		// 2. Interactive 3D Bag & Hand Weapon Picker Strip
		if (!s.bagWeapons.isEmpty()) {
			CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "BAG & HAND · " + s.bagWeapons.size());
			y += 15;

			int cellW = 24;
			int cellH = 24;
			int gap = 3;
			int cols = Math.max(1, (w + gap) / (cellW + gap));
			int col = 0;
			int rowY = y;

			for (ClientStateSnapshot.BagWeaponItem bw : s.bagWeapons) {
				int cx = x + col * (cellW + gap);
				boolean isSel = (bw.slot == s.selectedWeaponSlot);
				boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, cx, rowY, cellW, cellH);

				drawModernSlotBox(ctx, cx, rowY, cellW, cellH, isSel, hov, CrimsonTheme.GOLD);
				ItemStack slotStack = getClientStackAtSlot(bw.slot);
				if (!slotStack.isEmpty()) {
					ctx.drawItem(slotStack, cx + 4, rowY + 4);
					ctx.drawStackOverlay(this.textRenderer, slotStack, cx + 4, rowY + 4);
					if (hov) {
						dash.hoveredTooltipStack = slotStack;
					}
				}
				if (bw.customItem) {
					CrimsonTheme.drawCircle(ctx, cx + cellW - 4.0F, rowY + 4.0F, 1.9F, CrimsonTheme.AMETHYST);
				} else if (bw.catalogOverridden) {
					CrimsonTheme.drawCircle(ctx, cx + cellW - 4.0F, rowY + 4.0F, 1.8F, CrimsonTheme.EMERALD);
				}

				final ClientStateSnapshot.BagWeaponItem clickedItem = bw;
				addClippedClick(cx, rowY, cellW, cellH, clipTop, clipBot, () -> {
					s.selectedWeaponSlot = clickedItem.slot;
					s.pendingBagDamage = clickedItem.currentDamage;
					s.pendingBagSpeed = clickedItem.currentSpeed;
					s.lastLoadedBagWeaponSlot = clickedItem.slot;
					if (dash.primaryInput != null && s.activeTab == 4 && s.weaponStudioSubMode == 1) {
						dash.primaryInput.setText(formatWeaponStat(s.pendingBagDamage));
					}
					JsonObject o = new JsonObject();
					o.addProperty("slot", clickedItem.slot);
					sendAction("select_weapon_slot", o);
				});

				col++;
				if (col >= cols) {
					col = 0;
					rowY += cellH + gap;
				}
			}
			y = (col == 0 ? rowY : rowY + cellH + gap) + 4;
		}

		// 3. Custom Attack Damage Slider + 1-Click Presets (synced with top Exact Damage input!)
		int dmgSliderVal = Math.max(1, Math.min(500, (int) Math.round(s.pendingBagDamage)));
		y = drawSliderCard(ctx, "bag_wpn_dmg", x, y, w, "Attack Damage",
				formatWeaponStat(s.pendingBagDamage) + " DMG",
				dmgSliderVal, 1, 500, clipTop, clipBot, mx, my,
				v -> {
					s.pendingBagDamage = v;
					if (dash.primaryInput != null && !dash.primaryInput.isFocused()) {
						dash.primaryInput.setText(formatWeaponStat(v));
					}
				},
				v -> {
					s.pendingBagDamage = v;
					if (dash.primaryInput != null && !dash.primaryInput.isFocused()) {
						dash.primaryInput.setText(formatWeaponStat(v));
					}
				});

		int[] bagDmgPresets = { 10, 25, 50, 100, 250, 500, 1000, 9999 };
		int pGap = 3;
		int pW = Math.max(24, (w - pGap * (bagDmgPresets.length - 1)) / bagDmgPresets.length);
		for (int i = 0; i < bagDmgPresets.length; i++) {
			int px = x + i * (pW + pGap);
			int bw = (i == bagDmgPresets.length - 1) ? (x + w - px) : pW;
			int val = bagDmgPresets[i];
			String lbl = val == 1000 ? "1K" : Integer.toString(val);
			boolean pSel = Math.abs(s.pendingBagDamage - val) < 1e-3;
			boolean pHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, px, y, bw, 15);
			CrimsonTheme.drawSubtleButton(ctx, textRenderer, px, y, bw, 15, lbl, pSel, pHov);
			addClippedClick(px, y, bw, 15, clipTop, clipBot, () -> {
				s.pendingBagDamage = val;
				if (dash.primaryInput != null) {
					dash.primaryInput.setText(formatWeaponStat(val));
				}
			});
		}
		y += 19;

		// 4. Custom Attack Speed Slider + Presets
		int spdTenths = Math.max(4, Math.min(200, (int) Math.round(s.pendingBagSpeed * 10.0)));
		y = drawSliderCard(ctx, "bag_wpn_spd", x, y, w, "Attack Speed",
				formatWeaponStat(s.pendingBagSpeed) + " SPD",
				spdTenths, 4, 200, clipTop, clipBot, mx, my,
				v -> s.pendingBagSpeed = Math.round(v * 10.0) / 100.0,
				v -> s.pendingBagSpeed = Math.round(v * 10.0) / 100.0);

		double[] spdValues = { 0.8, 1.6, 2.5, 4.0, 10.0, 20.0 };
		String[] spdLabels = { "0.8 Slow", "1.6 Sword", "2.5 Fast", "4.0 NoCD", "10 Hyper", "20 Inst" };
		int sGap = 3;
		int sW = (w - sGap * (spdValues.length - 1)) / spdValues.length;
		for (int i = 0; i < spdValues.length; i++) {
			int sx = x + i * (sW + sGap);
			int bw = (i == spdValues.length - 1) ? (x + w - sx) : sW;
			double sv = spdValues[i];
			boolean sSel = Math.abs(s.pendingBagSpeed - sv) < 1e-2;
			boolean sHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, sx, y, bw, 15);
			CrimsonTheme.drawSubtleButton(ctx, textRenderer, sx, y, bw, 15,
					trimToWidth(spdLabels[i], bw - 4), sSel, sHov);
			addClippedClick(sx, y, bw, 15, clipTop, clipBot, () -> s.pendingBagSpeed = sv);
		}
		y += 20;

		// 5. Primary Forge & Reset Actions
		final ClientStateSnapshot.BagWeaponItem activeTarget = selected;
		int applyW = (w - 6) * 2 / 3;
		int resetW = w - applyW - 6;
		drawActionBtn(ctx, x, y, applyW, 21, "⚔ Apply Stats", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
			if (activeTarget == null) return;
			JsonObject o = new JsonObject();
			o.addProperty("slot", activeTarget.slot);
			o.addProperty("damage", s.pendingBagDamage);
			o.addProperty("speed", s.pendingBagSpeed);
			sendAction("apply_bag_weapon", o);
		});
		drawActionBtn(ctx, x + applyW + 6, y, resetW, 21, "↺ Reset", 0xFF5A1D28, clipTop, clipBot, mx, my, () -> {
			if (activeTarget == null) return;
			JsonObject o = new JsonObject();
			o.addProperty("slot", activeTarget.slot);
			sendAction("reset_bag_weapon", o);
		});
		y += 25;

		if (activeTarget != null && !activeTarget.itemId.isEmpty()) {
			String globalLbl = trimToWidth("🌐 Apply " + formatWeaponStat(s.pendingBagDamage) + " DMG to All " + activeTarget.name, w - 12);
			drawActionBtn(ctx, x, y, w, 18, globalLbl, 0xFF2D5B88, clipTop, clipBot, mx, my, () -> {
				JsonObject o = new JsonObject();
				o.addProperty("id", activeTarget.itemId);
				o.addProperty("damage", s.pendingBagDamage);
				o.addProperty("speed", s.pendingBagSpeed);
				sendAction("set_catalog_weapon", o);
			});
			y += 22;
		}

		return y;
	}

	private int renderCombatAimSubMode(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "AIM ASSIST");
		y += 16;

		y = drawToggleCard(ctx, x, y, w, "Aimbot",
				s.aimbotEnabled, clipTop, clipBot, mx, my, () -> sendAction("toggle_aimbot", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Silent Aim",
				s.aimSilentEnabled, clipTop, clipBot, mx, my, () -> sendAction("toggle_aim_silent", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Show FOV Circle",
				s.aimShowFovCircle, clipTop, clipBot, mx, my, () -> sendAction("toggle_aim_fov_circle", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Visible Targets Only",
				s.aimVisibleOnly, clipTop, clipBot, mx, my, () -> sendAction("toggle_aim_visible", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Weapons & Tools Only",
				s.aimWeaponOnly, clipTop, clipBot, mx, my, () -> sendAction("toggle_aim_weapon_only", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Auto Critical",
				s.autoCritEnabled, clipTop, clipBot, mx, my, () -> sendAction("toggle_auto_crit", new JsonObject()));

		y += 3;
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "TUNING");
		y += 16;

		y = drawSliderCard(ctx, "aim_fov_deg", x, y, w, "FOV Radius",
				s.aimFovDegrees + "°", s.aimFovDegrees, 5, 90, clipTop, clipBot, mx, my,
				v -> s.aimFovDegrees = v,
				v -> {
					s.aimFovDegrees = v;
					sendIntAction("set_aim_fov", v);
				});

		y = drawSliderCard(ctx, "aim_reach_blk", x, y, w, "Melee Reach",
				s.aimMaxReach + "m", s.aimMaxReach, 3, 16, clipTop, clipBot, mx, my,
				v -> s.aimMaxReach = v,
				v -> {
					s.aimMaxReach = v;
					sendIntAction("set_aim_reach", v);
				});

		String spdBadge = s.aimSmoothSpeed >= 98 ? "Instant" : (s.aimSmoothSpeed + "%");
		y = drawSliderCard(ctx, "aim_smooth_spd", x, y, w, "Lock Speed",
				spdBadge, s.aimSmoothSpeed, 5, 100, clipTop, clipBot, mx, my,
				v -> s.aimSmoothSpeed = v,
				v -> {
					s.aimSmoothSpeed = v;
					sendIntAction("set_aim_speed", v);
				});

		y += 3;
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "TARGET PROTECTION");
		y += 16;

		y = drawToggleCard(ctx, x, y, w, "Ignore Tamed Pets",
				s.aimProtectPets, clipTop, clipBot, mx, my, () -> sendAimProtectToggle("pets"));
		y = drawToggleCard(ctx, x, y, w, "Ignore Villagers & Golems",
				s.aimProtectVillagers, clipTop, clipBot, mx, my, () -> sendAimProtectToggle("villagers"));
		y = drawToggleCard(ctx, x, y, w, "Ignore Passive Animals",
				s.aimProtectPassive, clipTop, clipBot, mx, my, () -> sendAimProtectToggle("passive"));
		y = drawToggleCard(ctx, x, y, w, "Ignore Neutral Mobs",
				s.aimProtectNeutral, clipTop, clipBot, mx, my, () -> sendAimProtectToggle("neutral"));
		y = drawToggleCard(ctx, x, y, w, "Ignore Named Mobs",
				s.aimProtectNamed, clipTop, clipBot, mx, my, () -> sendAimProtectToggle("named"));
		y = drawToggleCard(ctx, x, y, w, "Ignore Players",
				s.aimProtectPlayers, clipTop, clipBot, mx, my, () -> sendAimProtectToggle("players"));

		y += 4;
		int customExclCount = s.aimExcludedMobs == null ? 0 : s.aimExcludedMobs.size();
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w,
				customExclCount > 0 ? ("MOB FILTER · " + customExclCount + " Protected") : "MOB FILTER");
		y += 16;

		// Filter bar: [All] | [Protected] | [Friendly/Neutral] | [Hostile] + [Clear]
		String[] grpLabels = { "All", "Protected", "Neutral", "Hostile" };
		int clearW = 46;
		int gGap = 3;
		int availW = w - clearW - gGap;
		int gW = (availW - gGap * (grpLabels.length - 1)) / grpLabels.length;
		int gx = x;
		for (int gi = 0; gi < grpLabels.length; gi++) {
			int bw = (gi == grpLabels.length - 1) ? (x + availW - gx) : gW;
			boolean act = (s.aimMobGroupFilter == gi);
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, gx, y, bw, 15);
			CrimsonTheme.drawSubtleButton(ctx, textRenderer, gx, y, bw, 15,
					trimToWidth(grpLabels[gi], bw - 4), act, hov);
			final int chosen = gi;
			addClippedClick(gx, y, bw, 15, clipTop, clipBot, () -> s.aimMobGroupFilter = chosen);
			gx += bw + gGap;
		}
		drawActionBtn(ctx, x + w - clearW, y, clearW, 15, "Clear", 0xFF5A1D28, clipTop, clipBot, mx, my,
				() -> sendAction("clear_aim_mob_excludes", new JsonObject()));
		y += 19;

		String q = dash.searchQuery == null ? "" : dash.searchQuery.trim().toLowerCase(Locale.ROOT);
		int shown = 0;
		for (ClientStateSnapshot.AimMobItem mob : s.aimMobCatalog) {
			if (s.aimMobGroupFilter == 1 && !mob.excluded) continue;
			if (s.aimMobGroupFilter == 2 && !"friendly".equals(mob.group) && !"neutral".equals(mob.group) && !"passive".equals(mob.group)) {
				continue;
			}
			if (s.aimMobGroupFilter == 3 && !"hostile".equals(mob.group)) continue;
			if (!q.isEmpty() && !mob.name.toLowerCase(Locale.ROOT).contains(q) && !mob.id.toLowerCase(Locale.ROOT).contains(q)) {
				continue;
			}
			shown++;

			int rowH = 22;
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, rowH);
			int accent = mob.excluded ? CrimsonTheme.EMERALD : 0;
			CrimsonTheme.drawCard(ctx, x, y, w, rowH, hov, accent);

			String btnLbl = mob.excluded ? "Allow" : "Protect";
			int btnCol = mob.excluded ? 0xFF2D5B88 : 0xFF245B42;
			int btnW = Math.max(46, textRenderer.getWidth(btnLbl) + 10);
			drawActionBtn(ctx, x + w - btnW - 4, y + 3, btnW, 16, btnLbl, btnCol, clipTop, clipBot, mx, my, () -> {
				JsonObject o = new JsonObject();
				o.addProperty("id", mob.id);
				sendAction("toggle_aim_mob_exclude", o);
			});

			String statusTag = mob.excluded ? "PROTECTED" : mob.group.toUpperCase(Locale.ROOT);
			int tagCol = mob.excluded ? CrimsonTheme.EMERALD
					: ("hostile".equals(mob.group) ? CrimsonTheme.CRIMSON_BRIGHT
							: ("neutral".equals(mob.group) ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_SECONDARY));
			int tagW = textRenderer.getWidth(statusTag) + 8;
			int tagX = x + w - btnW - tagW - 9;
			CrimsonTheme.drawBadge(ctx, textRenderer, tagX, y + 5, statusTag,
					CrimsonTheme.withAlpha(tagCol, 40), tagCol, tagCol);

			int nameMaxW = Math.max(40, tagX - (x + 8) - 4);
			ctx.drawTextWithShadow(textRenderer, trimToWidth(mob.name, nameMaxW), x + 8, y + 7,
					mob.excluded ? CrimsonTheme.EMERALD : CrimsonTheme.TEXT_PRIMARY);

			y += rowH + 3;
		}

		if (shown == 0) {
			CrimsonTheme.drawCard(ctx, x, y, w, 22, false, 0);
			ctx.drawTextWithShadow(textRenderer, "No matching mobs in filter.", x + 8, y + 7, CrimsonTheme.TEXT_MUTED);
			y += 25;
		}
		return y;
	}

	private static void sendAimProtectToggle(String key) {
		JsonObject o = new JsonObject();
		o.addProperty("key", key);
		sendAction("toggle_aim_protect", o);
	}
}
