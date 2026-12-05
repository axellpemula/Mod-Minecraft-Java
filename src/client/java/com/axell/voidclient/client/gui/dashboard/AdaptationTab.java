package com.axell.voidclient.client.gui.dashboard;

import java.util.Locale;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.VoidModClient;
import com.axell.voidclient.client.WheelClientController;
import com.axell.voidclient.feature.AdaptationFeature;
import com.axell.voidclient.item.VoidItems;
import com.axell.voidclient.client.gui.*;
import com.google.gson.JsonObject;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/** Dashboard tab #15: Adaptation. */
final class AdaptationTab extends DashboardTab {
	AdaptationTab(VoidDashboardScreen dash) {
		super(dash);
	}

	// ==================== TAB 15: WHEEL OF ADAPTATION & HEAD SUB-SLOT ====================
	@Override
	int render(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		MinecraftClient mc = MinecraftClient.getInstance();
		int localId = (mc.player != null) ? mc.player.getId() : -1;
		WheelClientController.ComputedPose pose = (localId >= 0)
				? WheelClientController.computePose(localId)
				: new WheelClientController.ComputedPose(s.wheelEquipped, s.adaptationMode, 0, 0, 0, 0, 0, 1.0F);

		// 1. Hero Head Sub-Slot & Wheel Status Card
		int heroH = 44;
		CrimsonTheme.drawCard(ctx, x, y, w, heroH, false, s.wheelEquipped ? CrimsonTheme.GOLD : CrimsonTheme.BORDER_SUBTLE);

		int slotX = x + 8;
		int slotY = y + 8;
		boolean slotHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, slotX, slotY, 28, 28);
		drawModernSlotBox(ctx, slotX, slotY, 28, 28, s.wheelEquipped, slotHov, CrimsonTheme.GOLD);
		if (s.wheelEquipped && pose.glowIntensity() > 0.1F) {
			int ga = Math.min(95, Math.round(pose.glowIntensity() * 95.0F));
			CrimsonTheme.drawCircle(ctx, slotX + 14.0F, slotY + 14.0F, 12.0F, CrimsonTheme.withAlpha(CrimsonTheme.GOLD, ga));
		}
		ItemStack wheelStack = new ItemStack(VoidItems.WHEEL_OF_ADAPTATION);
		ctx.drawItem(wheelStack, slotX + 6, slotY + 6);
		if (slotHov) {
			dash.hoveredTooltipStack = wheelStack;
		}
		addClippedClick(slotX, slotY, 28, 28, clipTop, clipBot, () -> sendAction("wheel_toggle_equip", new JsonObject()));

		int claimW = 66;
		int equipW = 64;
		int rightBtnsW = claimW + equipW + 6;
		int btnBaseX = x + w - rightBtnsW - 6;

		String invKey = VoidModClient.getInventoryKeyLabel();
		String statusTitle = s.wheelEquipped ? "☼ EQUIPPED" : "UNEQUIPPED";
		ctx.drawTextWithShadow(this.textRenderer, trimToWidth(statusTitle, Math.max(40, btnBaseX - (slotX + 36))),
				slotX + 34, y + 8, s.wheelEquipped ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_SECONDARY);

		long adaptedCount = s.adaptations.stream().filter(a -> a.adapted).count();
		long evolvedCount = s.adaptations.stream().filter(a -> a.evolved).count();
		String subStats = "Slots: " + s.adaptations.size() + "/" + s.adaptationMaxSlots
				+ " · Adapted: " + adaptedCount
				+ (evolvedCount > 0 ? (" · ★" + evolvedCount) : "");
		ctx.drawTextWithShadow(this.textRenderer, trimToWidth(subStats, Math.max(40, btnBaseX - (slotX + 36))),
				slotX + 34, y + 20, CrimsonTheme.TEXT_MUTED);
		ctx.drawTextWithShadow(this.textRenderer, trimToWidth("Helmet Sub-Slot [" + invKey + "]", Math.max(40, btnBaseX - (slotX + 36))),
				slotX + 34, y + 30, CrimsonTheme.withAlpha(CrimsonTheme.TEXT_MUTED, 190));

		drawActionBtn(ctx, btnBaseX, y + 13, equipW, 18,
				s.wheelEquipped ? "Unequip" : "Equip",
				s.wheelEquipped ? 0xFF7D5A18 : 0xFF1F7A4C,
				clipTop, clipBot, mx, my,
				() -> sendAction("wheel_toggle_equip", new JsonObject()));
		drawActionBtn(ctx, btnBaseX + equipW + 6, y + 13, claimW, 18,
				"+ Give Wheel", 0xFF8C5319,
				clipTop, clipBot, mx, my,
				() -> sendAction("wheel_claim_item", new JsonObject()));
		y += heroH + 6;

		// 2. Three-Mode Selector (Defense / Balance / Attack)
		CrimsonTheme.drawSectionHeader(ctx, this.textRenderer, x, y, w, "STANCE");
		y += 16;
		int gap = 4;
		int modeW = (w - gap * 2) / 3;
		String[] modeLabels = {"🛡 Defense", "⚖ Balance", "⚔ Attack"};
		int[] modeColors = {0xFF38C9FF, CrimsonTheme.GOLD, CrimsonTheme.CRIMSON_BRIGHT};
		for (int m = 0; m < 3; m++) {
			final int modeVal = m;
			int mxBox = x + m * (modeW + gap);
			int curW = (m == 2) ? (x + w - mxBox) : modeW;
			boolean sel = (s.adaptationMode == m);
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, mxBox, y, curW, 19);
			int bg = sel ? CrimsonTheme.withAlpha(modeColors[m], 58) : (hov ? CrimsonTheme.BG_CARD_HOVER : CrimsonTheme.BG_CARD);
			int brd = sel ? modeColors[m] : (hov ? CrimsonTheme.BORDER_HOVER : CrimsonTheme.BORDER_SUBTLE);
			CrimsonTheme.drawRoundedRect(ctx, mxBox, y, curW, 19, 4.5F, bg);
			CrimsonTheme.drawRoundedOutline(ctx, mxBox, y, curW, 19, 4.5F, sel ? 0.85F : 0.5F, brd);
			String ml = trimToWidth(modeLabels[m], curW - 8);
			ctx.drawTextWithShadow(this.textRenderer, ml,
					mxBox + (curW - this.textRenderer.getWidth(ml)) / 2, y + 6,
					sel ? modeColors[m] : CrimsonTheme.TEXT_SECONDARY);
			addClippedClick(mxBox, y, curW, 19, clipTop, clipBot, () -> {
				s.adaptationMode = modeVal;
				sendIntAction("wheel_set_mode", modeVal);
			});
		}
		y += 23;

		String modeDesc = switch (s.adaptationMode) {
			case AdaptationFeature.MODE_DEFENSE -> "-40% DMG · No Knockback · +3 Hearts";
			case AdaptationFeature.MODE_ATTACK -> "+30% Melee DMG · Speed I · Fast Pierce";
			default -> "1.0x Adapt Speed · Tier II Counter · Pierce";
		};
		ctx.drawTextWithShadow(this.textRenderer, trimToWidth(modeDesc, w - 4), x + 2, y, CrimsonTheme.TEXT_MUTED);
		y += 13;

		// 3. Wheel Rules & Slot Capacity
		CrimsonTheme.drawSectionHeader(ctx, this.textRenderer, x, y, w, "SETTINGS");
		y += 16;
		y = drawToggleCard(ctx, x, y, w, "Keep on Death",
				s.wheelKeepOnDeath, clipTop, clipBot, mx, my,
				() -> sendAction("wheel_toggle_keep_death", new JsonObject()));

		String undyingTitle = s.wheelUndyingCooldownLeft > 0
				? ("Undying Spin · " + s.wheelUndyingCooldownLeft + "s")
				: "Undying Spin";
		y = drawToggleCard(ctx, x, y, w, undyingTitle,
				s.wheelUndyingEnabled, clipTop, clipBot, mx, my,
				() -> sendAction("wheel_toggle_undying", new JsonObject()));

		y = drawSliderCard(ctx, "wheel_slots", x, y, w,
				"Max Slots",
				s.adaptationMaxSlots + "",
				s.adaptationMaxSlots, 4, 24, clipTop, clipBot, mx, my,
				v -> s.adaptationMaxSlots = v,
				v -> sendIntAction("wheel_set_max_slots", v));

		// 4. Phenomenon Registry & Sub-Filter Bar
		int clearW = 64;
		CrimsonTheme.drawSectionHeader(ctx, this.textRenderer, x, y + 2, w - clearW - 6,
				"ADAPTATIONS · " + (s.adaptations.size() + s.attackAdaptations.size()));
		drawActionBtn(ctx, x + w - clearW, y, clearW, 15, "Clear", 0xFF6E2232,
				clipTop, clipBot, mx, my, () -> sendAction("wheel_clear_unlocked", new JsonObject()));
		y += 19;

		String[] filters = {"All", "Adapted", "Active", "Pierce · " + s.attackAdaptations.size()};
		int fGap = 4;
		int fW = (w - fGap * 3) / 4;
		for (int fi = 0; fi < filters.length; fi++) {
			final int fIdx = fi;
			int fx = x + fi * (fW + fGap);
			int curFw = (fi == filters.length - 1) ? (x + w - fx) : fW;
			boolean sel = (s.adaptationSubFilter == fi);
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, fx, y, curFw, 16);
			CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, fx, y, curFw, 16, trimToWidth(filters[fi], curFw - 6), sel, hov);
			addClippedClick(fx, y, curFw, 16, clipTop, clipBot, () -> {
				s.adaptationSubFilter = fIdx;
				dash.contentScroll = 0;
				dash.targetContentScroll = 0;
			});
		}
		y += 20;

		String q = (dash.searchQuery == null) ? "" : dash.searchQuery.trim().toLowerCase(Locale.ROOT);
		int renderedRows = 0;

		// Defensive / Universal Phenomena rows
		if (s.adaptationSubFilter != 3) {
			for (ClientStateSnapshot.AdaptationItem item : s.adaptations) {
				if (s.adaptationSubFilter == 1 && !item.adapted) continue;
				if (s.adaptationSubFilter == 2 && item.adapted) continue;
				if (!q.isEmpty() && !item.label.toLowerCase(Locale.ROOT).contains(q)
						&& !item.key.toLowerCase(Locale.ROOT).contains(q)
						&& !item.tierName.toLowerCase(Locale.ROOT).contains(q)) {
					continue;
				}
				y = renderAdaptationEntryRow(ctx, item, x, y, w, clipTop, clipBot, mx, my);
				renderedRows++;
			}
		}

		// Offensive Attack Pierce rows
		if (s.adaptationSubFilter == 0 || s.adaptationSubFilter == 3) {
			for (ClientStateSnapshot.AttackAdaptItem atk : s.attackAdaptations) {
				if (!q.isEmpty() && !atk.label.toLowerCase(Locale.ROOT).contains(q)
						&& !atk.key.toLowerCase(Locale.ROOT).contains(q)) {
					continue;
				}
				y = renderAttackPierceEntryRow(ctx, s, atk, x, y, w, clipTop, clipBot, mx, my);
				renderedRows++;
			}
		}

		if (renderedRows == 0) {
			CrimsonTheme.drawCard(ctx, x, y, w, 30, false, 0);
			String emptyMsg = s.wheelEquipped
					? "No adaptations recorded yet."
					: ("Equip via Inventory [" + invKey + "] or click Equip.");
			ctx.drawTextWithShadow(this.textRenderer, trimToWidth(emptyMsg, w - 16), x + 8, y + 11, CrimsonTheme.TEXT_MUTED);
			y += 34;
		}

		return y;
	}

	private int renderAdaptationEntryRow(
			DrawContext ctx,
			ClientStateSnapshot.AdaptationItem item,
			int x,
			int y,
			int w,
			int clipTop,
			int clipBot,
			int mx,
			int my
	) {
		int rowH = 32;
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, rowH);
		int accent = item.evolved ? CrimsonTheme.AMETHYST : (item.adapted ? CrimsonTheme.GOLD : 0xFF38C9FF);
		CrimsonTheme.drawCard(ctx, x, y, w, rowH, hov, item.locked ? CrimsonTheme.GOLD : (item.adapted ? accent : 0));

		String catTag = switch (item.category) {
			case "proj" -> "PROJ";
			case "effect" -> "BUFF/FX";
			case "env" -> "DMG";
			default -> "MOB";
		};
		int catW = this.textRenderer.getWidth(catTag) + 8;
		CrimsonTheme.drawBadge(ctx, this.textRenderer, x + 6, y + 5, catTag,
				CrimsonTheme.withAlpha(accent, 42), accent, accent);

		int btnRightStart = x + w - 44;
		String title = item.label + " · " + item.tierName;
		ctx.drawTextWithShadow(this.textRenderer,
				trimToWidth(title, Math.max(36, btnRightStart - (x + 10 + catW))),
				x + 10 + catW, y + 6,
				item.adapted ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_SECONDARY);

		// Lock button & Forget button
		boolean lockHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x + w - 40, y + 4, 17, 15);
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, x + w - 40, y + 4, 17, 15,
				item.locked ? "🔒" : "🔓", item.locked, lockHov);
		final String entryKey = item.key;
		addClippedClick(x + w - 40, y + 4, 17, 15, clipTop, clipBot, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("key", entryKey);
			o.addProperty("attack", false);
			sendAction("wheel_toggle_lock", o);
		});

		boolean delHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x + w - 21, y + 4, 16, 15);
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, x + w - 21, y + 4, 16, 15, "✕", false, delHov);
		addClippedClick(x + w - 21, y + 4, 16, 15, clipTop, clipBot, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("key", entryKey);
			o.addProperty("attack", false);
			sendAction("wheel_forget_entry", o);
		});

		// Progress bar & status text (combines completed spins + live pending points toward next spin!)
		float subTurn = (float) Math.min(1.0, item.points / Math.max(1.0, item.needPoints));
		float subEvo = (float) Math.min(1.0, item.evoPoints / Math.max(1.0, item.needEvoPoints));
		float ratio = item.evolved
				? 1.0F
				: (item.adapted
						? Math.min(1.0F, (item.evoTurns + subEvo) / Math.max(1, item.evoNeeded))
						: Math.min(1.0F, (item.turns + subTurn) / Math.max(1, item.needed)));
		String stateText;
		if (item.evolved) {
			stateText = "★ TIER II · Nullify + Counter";
		} else if (item.adapted) {
			stateText = "ADAPTED · Evo " + item.evoTurns + "/" + item.evoNeeded;
		} else {
			int mitPct = Math.round(((float) item.turns / Math.max(1, item.needed)) * 100.0F);
			String tagState = item.spinning ? "☼ Spinning" : (item.active ? "Active" : "Paused");
			stateText = tagState + " " + item.turns + "/" + item.needed
					+ (mitPct > 0 ? (" · -" + mitPct + "% DMG") : "");
		}

		int barX = x + 6;
		int barY = y + 22;
		int barW = Math.max(40, Math.min(96, w / 3));
		CrimsonTheme.drawRoundedRect(ctx, barX, barY, barW, 4.5F, 2.0F, CrimsonTheme.BG_INPUT);
		if (ratio > 0.01F) {
			CrimsonTheme.drawRoundedRect(ctx, barX, barY, Math.max(4.0F, barW * ratio), 4.5F, 2.0F, accent);
		}
		ctx.drawTextWithShadow(this.textRenderer,
				trimToWidth(stateText, w - barW - 18),
				barX + barW + 6, y + 20,
				item.evolved ? CrimsonTheme.AMETHYST : (item.adapted ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_MUTED));

		return y + rowH + 4;
	}

	private int renderAttackPierceEntryRow(
			DrawContext ctx,
			ClientStateSnapshot s,
			ClientStateSnapshot.AttackAdaptItem atk,
			int x,
			int y,
			int w,
			int clipTop,
			int clipBot,
			int mx,
			int my
	) {
		int rowH = 30;
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, rowH);
		int accent = CrimsonTheme.CRIMSON_BRIGHT;
		CrimsonTheme.drawCard(ctx, x, y, w, rowH, hov, atk.locked ? CrimsonTheme.GOLD : 0);

		String tag = "PIERCE";
		int tagW = this.textRenderer.getWidth(tag) + 8;
		CrimsonTheme.drawBadge(ctx, this.textRenderer, x + 6, y + 5, tag,
				CrimsonTheme.withAlpha(accent, 44), accent, accent);

		ctx.drawTextWithShadow(this.textRenderer,
				trimToWidth(atk.label, Math.max(36, (x + w - 44) - (x + 10 + tagW))),
				x + 10 + tagW, y + 6, CrimsonTheme.TEXT_PRIMARY);

		final String atkKey = atk.key;
		boolean lockHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x + w - 40, y + 4, 17, 15);
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, x + w - 40, y + 4, 17, 15,
				atk.locked ? "🔒" : "🔓", atk.locked, lockHov);
		addClippedClick(x + w - 40, y + 4, 17, 15, clipTop, clipBot, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("key", atkKey);
			o.addProperty("attack", true);
			sendAction("wheel_toggle_lock", o);
		});

		boolean delHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x + w - 21, y + 4, 16, 15);
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, x + w - 21, y + 4, 16, 15, "✕", false, delHov);
		addClippedClick(x + w - 21, y + 4, 16, 15, clipTop, clipBot, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("key", atkKey);
			o.addProperty("attack", true);
			sendAction("wheel_forget_entry", o);
		});

		int needed = Math.max(1, atk.needed);
		float ratio = Math.min(1.0F, (atk.turns + (atk.subHits / 4.0F)) / needed);
		int bonusPct = Math.round(Math.min(1.0F, (float) atk.turns / needed) * 30.0F);
		int woundPct = Math.round(Math.min(1.0F, (float) atk.turns / needed) * 75.0F);
		int barX = x + 6;
		int barY = y + 21;
		int barW = Math.max(40, Math.min(96, w / 3));
		CrimsonTheme.drawRoundedRect(ctx, barX, barY, barW, 4.5F, 2.0F, CrimsonTheme.BG_INPUT);
		if (ratio > 0.01F) {
			CrimsonTheme.drawRoundedRect(ctx, barX, barY, Math.max(4.0F, barW * ratio), 4.5F, 2.0F, accent);
		}
		String pierceLabel = (atk.turns >= needed)
				? "MAX · +30% DMG · Armor Pierce"
				: (atk.turns + "/" + needed + " · +" + bonusPct + "% DMG · -" + woundPct + "% Heal");
		ctx.drawTextWithShadow(this.textRenderer, trimToWidth(pierceLabel, w - barW - 18),
				barX + barW + 6, y + 19, (atk.turns >= needed) ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_SECONDARY);

		return y + rowH + 4;
	}
}
