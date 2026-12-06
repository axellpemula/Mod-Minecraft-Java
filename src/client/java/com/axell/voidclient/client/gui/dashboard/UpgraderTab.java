package com.axell.voidclient.client.gui.dashboard;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.compat.GuiCompat;
import com.axell.voidclient.client.gui.*;
import com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.ClickZone;
import com.axell.voidclient.feature.ItemUpgraderFeature;
import com.google.gson.JsonObject;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/** Dashboard tab #8: Item Upgrader (incl. ritual gacha modal). */
final class UpgraderTab extends DashboardTab {
	UpgraderTab(VoidDashboardScreen dash) {
		super(dash);
	}

	// ==================== TAB 7: ITEM UPGRADER (ARCANE ALTAR GACHA) ====================
	@Override
	int render(GuiGraphics ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		var clientPlayer = Minecraft.getInstance().player;
		List<ItemUpgraderFeature.BagOfferSlot> bagOffers = clientPlayer == null
				? List.of()
				: ItemUpgraderFeature.collectPlayerOffers(clientPlayer.getInventory());

		// Auto-resolve selected bag offer (prefer exact slot, then matching item ID if previous stack was consumed)
		ItemUpgraderFeature.BagOfferSlot activeOffer = resolveActiveOffer(bagOffers, s);

		Identifier targetIdent = Identifier.tryParse(s.upgraderTargetId);
		Item targetItem = (targetIdent != null && BuiltInRegistries.ITEM.containsKey(targetIdent))
				? BuiltInRegistries.ITEM.getValue(targetIdent)
				: Items.NETHERITE_INGOT;
		if (!ItemUpgraderFeature.isAllowedTarget(targetItem)) {
			targetItem = Items.NETHERITE_INGOT;
			s.upgraderTargetId = "minecraft:netherite_ingot";
		}
		ItemStack targetPreview = new ItemStack(targetItem, 1);

		int maxOwned = activeOffer == null ? 0 : activeOffer.totalCount();
		if (maxOwned > 0) {
			s.upgraderAmount = Math.max(1, Math.min(maxOwned, s.upgraderAmount));
		} else {
			s.upgraderAmount = 1;
		}

		ItemStack offerSample = activeOffer == null ? ItemStack.EMPTY : activeOffer.sample();
		double baseChance = activeOffer == null ? 0.0 : ItemUpgraderFeature.calculateWinChance(offerSample, s.upgraderAmount, targetItem);
		double pityBonus = ItemUpgraderFeature.calculatePityBonusChance(s.upgraderPity);
		double liveChance = activeOffer == null ? 0.0 : ItemUpgraderFeature.calculateEffectiveWinChance(offerSample, s.upgraderAmount, targetItem, s.upgraderPity);
		double estPityGain = activeOffer == null ? 0.0 : ItemUpgraderFeature.calculateFailPityGain(offerSample, s.upgraderAmount, targetItem);
		boolean fullPityReady = s.upgraderPity >= ItemUpgraderFeature.MAX_PITY;
		boolean softPityActive = !fullPityReady && s.upgraderPity >= ItemUpgraderFeature.SOFT_PITY_THRESHOLD;
		int failXp = activeOffer == null ? 0 : ItemUpgraderFeature.calculateFailXp(offerSample, s.upgraderAmount);
		boolean hasEnchantsToInherit = activeOffer != null && activeOffer.enchantCount() > 0
				&& (targetPreview.isDamageableItem() || targetPreview.isEnchantable() || targetPreview.is(Items.ENCHANTED_BOOK));

		long now = System.currentTimeMillis();
		boolean spinning = now < s.upgraderSpinEndMs;
		processRitualRevealIfReady(s, now);

		// 1. Top Arcane Altar Pedestal Preview Card
		boolean hasLastRecap = s.upgraderHasResult && s.upgraderResultRevealed;
		int cardH = hasLastRecap ? 56 : 40;
		int accentColor = fullPityReady ? CrimsonTheme.GOLD
				: (spinning ? CrimsonTheme.AMETHYST
						: (s.upgraderHasResult ? (s.upgraderWon ? CrimsonTheme.EMERALD : CrimsonTheme.CRIMSON_BRIGHT) : CrimsonTheme.AMETHYST));
		CrimsonTheme.drawCard(ctx, x, y, w, cardH, false, accentColor);

		// Left Pedestal: Sacrifice Item
		int leftBoxX = x + 8;
		int boxY = y + 6;
		drawModernSlotBox(ctx, leftBoxX, boxY, 28, 28, activeOffer != null, false, CrimsonTheme.GOLD);
		if (!offerSample.isEmpty()) {
			ItemStack displayIn = offerSample.copyWithCount(Math.min(99, s.upgraderAmount));
			ctx.renderItem(displayIn, leftBoxX + 6, boxY + 6);
			ctx.renderItemDecorations(textRenderer, displayIn, leftBoxX + 6, boxY + 6);
			if (inClip(mx, my, clipTop, clipBot) && inRect(mx, my, leftBoxX, boxY, 28, 28)) {
				dash.hoveredTooltipStack = offerSample;
			}
		}

		// Right Pedestal: Target Reward Item
		int rightBoxX = x + w - 36;
		drawModernSlotBox(ctx, rightBoxX, boxY, 28, 28, true, false, fullPityReady ? CrimsonTheme.GOLD : CrimsonTheme.EMERALD);
		ctx.renderItem(targetPreview, rightBoxX + 6, boxY + 6);
		if (inClip(mx, my, clipTop, clipBot) && inRect(mx, my, rightBoxX, boxY, 28, 28)) {
			dash.hoveredTooltipStack = targetPreview;
		}

		// Center Altar Conduit & Chance Readout
		int midX = leftBoxX + 34;
		int midW = rightBoxX - midX - 6;
		int chanceColor = fullPityReady ? CrimsonTheme.GOLD
				: (liveChance >= 70.0 ? CrimsonTheme.EMERALD : (liveChance >= 30.0 ? CrimsonTheme.GOLD : CrimsonTheme.CRIMSON_BRIGHT));
		String inLabel = activeOffer == null ? "Empty Bag" : (s.upgraderAmount + "x " + offerSample.getHoverName().getString());
		String matchupLine = inLabel + "  ➔  " + targetPreview.getHoverName().getString();
		ctx.drawString(textRenderer, trimToWidth(matchupLine, midW), midX, y + 6, CrimsonTheme.TEXT_PRIMARY);

		int pulseAlpha = 155 + (int) (100 * (0.5 + 0.5 * Math.sin(now * 0.006)));
		drawRuneDiamond(ctx, midX + 3, y + 20, 3,
				withAlpha(fullPityReady ? CrimsonTheme.GOLD : CrimsonTheme.AMETHYST, pulseAlpha), CrimsonTheme.GOLD);
		String chanceHeadline = fullPityReady ? "☀ Win Rate: 100%" : ("Win Rate: " + liveChance + "%");
		ctx.drawString(textRenderer, trimToWidth(chanceHeadline, midW - 10), midX + 10, y + 16, chanceColor);

		String bonusLine = hasEnchantsToInherit
				? "✦ Keeps Enchantments"
				: ("Fail: +" + failXp + " XP · +" + estPityGain + "% Pity");
		ctx.drawString(textRenderer, trimToWidth(bonusLine, midW), midX, y + 26,
				hasEnchantsToInherit ? CrimsonTheme.EMERALD : CrimsonTheme.TEXT_SECONDARY);

		if (hasLastRecap) {
			int pillX = x + 8;
			int pillY = y + 38;
			int pillW = w - 16;
			CrimsonTheme.drawRoundedRect(ctx, pillX, pillY, pillW, 14, 4.0F, CrimsonTheme.BG_INPUT);
			CrimsonTheme.drawRoundedOutline(ctx, pillX, pillY, pillW, 14, 4.0F, 0.5F, CrimsonTheme.BORDER_SUBTLE);
			String footerTxt = s.upgraderWon
					? ("✦ Forged " + s.upgraderTargetName)
					: ("✖ Failed · +" + s.upgraderXpRefund + " XP · +" + s.upgraderPityGain + "% Pity");
			int footerColor = s.upgraderWon
					? (s.upgraderPityTriggered ? CrimsonTheme.GOLD : CrimsonTheme.EMERALD)
					: CrimsonTheme.CRIMSON_BRIGHT;
			ctx.drawString(textRenderer, trimToWidth(footerTxt, pillW - 10), pillX + 5, pillY + 3, footerColor);
		}
		y += cardH + 5;

		// 1b. Arcane Pity Meter Card
		int pityCardH = 30;
		int pityAccent = fullPityReady ? CrimsonTheme.GOLD : (softPityActive ? 0xFFFF8C38 : CrimsonTheme.AMETHYST);
		CrimsonTheme.drawCard(ctx, x, y, w, pityCardH, fullPityReady, pityAccent);

		String pityLeftLabel = fullPityReady
				? "☀ PITY READY · 100%"
				: (softPityActive ? ("🔥 SOFT PITY · " + s.upgraderPity + "%") : ("✦ PITY · " + s.upgraderPity + "%"));
		ctx.drawString(textRenderer, pityLeftLabel, x + 8, y + 5,
				fullPityReady ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_PRIMARY);

		String pityRightTag;
		int pityRightCol;
		if (fullPityReady) {
			pityRightTag = "Guaranteed";
			pityRightCol = CrimsonTheme.GOLD;
		} else if (pityBonus > 0.0) {
			pityRightTag = "+" + pityBonus + "% Rate";
			pityRightCol = softPityActive ? 0xFFFFB84D : CrimsonTheme.AMETHYST;
		} else {
			pityRightTag = "";
			pityRightCol = CrimsonTheme.TEXT_MUTED;
		}
		int prw = textRenderer.width(pityRightTag);
		if (!pityRightTag.isEmpty() && x + w - prw - 8 > x + textRenderer.width(pityLeftLabel) + 14) {
			ctx.drawString(textRenderer, pityRightTag, x + w - prw - 8, y + 5, pityRightCol);
		}

		drawArcanePityBar(ctx, x + 8, y + 17, w - 16, 8, s.upgraderPity, now);
		y += pityCardH + 5;

		// 2. Quantity Slider (when stackable count > 1)
		if (maxOwned > 1) {
			y = drawSliderCard(ctx, "upg_qty", x, y, w,
					"Quantity",
					s.upgraderAmount + " / " + maxOwned,
					s.upgraderAmount, 1, maxOwned, clipTop, clipBot, mx, my,
					v -> s.upgraderAmount = v,
					v -> s.upgraderAmount = v);
		}

		// 3. Smart 95% Fill + Roll Action Row
		int smartW = 78;
		int rollW = w - smartW - 6;
		final Item finalTargetItem = targetItem;
		final int finalMaxOwned = maxOwned;
		drawActionBtn(ctx, x, y, smartW, 21, "Max 95%", 0xFF2D4F6E, clipTop, clipBot, mx, my, () -> {
			if (!offerSample.isEmpty() && finalMaxOwned > 0) {
				s.upgraderAmount = ItemUpgraderFeature.calculateSmartAmountForMaxChance(offerSample, finalMaxOwned, finalTargetItem);
			}
		});

		String rollBtnLabel;
		int rollBtnColor;
		if (spinning) {
			rollBtnLabel = "✦ Rolling...";
			rollBtnColor = 0xFF3E1F47;
		} else if (fullPityReady) {
			rollBtnLabel = "☀ ROLL 100% PITY";
			rollBtnColor = 0xFFB87414;
		} else if (softPityActive) {
			rollBtnLabel = "🔥 ROLL · " + liveChance + "%";
			rollBtnColor = 0xFFA3264E;
		} else {
			rollBtnLabel = "✦ ROLL · " + liveChance + "%";
			rollBtnColor = 0xFF8C1D58;
		}
		final ItemUpgraderFeature.BagOfferSlot chosenOffer = activeOffer;
		drawActionBtn(ctx, x + smartW + 6, y, rollW, 21, rollBtnLabel, rollBtnColor, clipTop, clipBot, mx, my, () -> {
			triggerRitualRoll(s, chosenOffer, finalTargetItem);
		});
		y += 26;

		// 4. Bag Sacrifice Item Picker (3D Grid)
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "OFFERING · " + bagOffers.size());
		y += 15;
		int cell = 22;
		int gap = 3;
		int cols = Math.max(1, (w + gap) / (cell + gap));

		if (bagOffers.isEmpty()) {
			ctx.drawString(textRenderer, "Inventory empty.", x + 4, y + 4, CrimsonTheme.TEXT_MUTED);
			y += 18;
		} else {
			int col = 0;
			for (ItemUpgraderFeature.BagOfferSlot bo : bagOffers) {
				int gx = x + col * (cell + gap);
				int gy = y;
				boolean sel = (activeOffer != null && bo.slot() == activeOffer.slot());
				boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, gx, gy, cell, cell);

				drawModernSlotBox(ctx, gx, gy, cell, cell, sel, hov, CrimsonTheme.GOLD);

				ItemStack iconStack = bo.sample().copyWithCount(Math.min(99, bo.totalCount()));
				ctx.renderItem(iconStack, gx + 3, gy + 3);
				if (bo.totalCount() > 1) {
					String cntStr = bo.totalCount() > 99 ? "99+" : String.valueOf(bo.totalCount());
					ctx.drawString(textRenderer, cntStr, gx + cell - textRenderer.width(cntStr) - 1, gy + cell - 9, 0xFFFFFFFF);
				}
				if (bo.enchantCount() > 0) {
					CrimsonTheme.drawCircle(ctx, gx + cell - 3.5F, gy + 3.5F, 1.7F, CrimsonTheme.EMERALD);
				}
				if (hov) {
					dash.hoveredTooltipStack = bo.sample();
				}
				addClippedClick(gx, gy, cell, cell, clipTop, clipBot, () -> {
					s.upgraderSelectedSlot = bo.slot();
					s.upgraderLastSacrificeItemId = BuiltInRegistries.ITEM.getKey(bo.sample().getItem()).toString();
					s.upgraderAmount = Math.min(s.upgraderAmount, Math.max(1, bo.totalCount()));
				});

				col++;
				if (col >= cols) {
					col = 0;
					y += cell + gap;
				}
			}
			if (col > 0) {
				y += cell + gap;
			}
			y += 4;
		}

		// 5. Target Reward Item Catalog (Featured + Full Survival Registry Search)
		String q = dash.searchQuery == null ? "" : dash.searchQuery.trim().toLowerCase(Locale.ROOT);
		List<Item> targetCatalog = buildUpgraderTargetCatalog(q);
		String targetHdr = q.isEmpty()
				? "TARGET ITEM"
				: ("RESULTS · " + targetCatalog.size());
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, targetHdr);
		y += 15;

		int col = 0;
		for (Item item : targetCatalog) {
			Identifier id = BuiltInRegistries.ITEM.getKey(item);
			String idStr = id.toString();
			int gx = x + col * (cell + gap);
			int gy = y;
			boolean sel = idStr.equals(s.upgraderTargetId);
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, gx, gy, cell, cell);

			drawModernSlotBox(ctx, gx, gy, cell, cell, sel, hov, CrimsonTheme.EMERALD);

			ItemStack st = new ItemStack(item, 1);
			ctx.renderItem(st, gx + 3, gy + 3);
			if (hov) {
				dash.hoveredTooltipStack = st;
			}
			addClippedClick(gx, gy, cell, cell, clipTop, clipBot, () -> {
				s.upgraderTargetId = idStr;
			});

			col++;
			if (col >= cols) {
				col = 0;
				y += cell + gap;
			}
		}
		if (col > 0) {
			y += cell + gap;
		}
		return y + 6;
	}

	private static List<Item> buildUpgraderTargetCatalog(String query) {
		List<Item> list = new ArrayList<>();
		if (query.isEmpty()) {
			for (String idStr : ItemUpgraderFeature.FEATURED_TARGETS) {
				Identifier id = Identifier.tryParse(idStr);
				if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
					Item it = BuiltInRegistries.ITEM.getValue(id);
					if (ItemUpgraderFeature.isAllowedTarget(it)) {
						list.add(it);
					}
				}
			}
			return list;
		}

		for (Item item : BuiltInRegistries.ITEM) {
			if (!ItemUpgraderFeature.isAllowedTarget(item)) continue;
			Identifier id = BuiltInRegistries.ITEM.getKey(item);
			String name = Component.translatable(item.getDescriptionId()).getString().toLowerCase(Locale.ROOT);
			if (id.getPath().contains(query) || name.contains(query)) {
				list.add(item);
				if (list.size() >= 64) {
					break;
				}
			}
		}
		return list;
	}

	// ==================== ARCANE ALTAR & ENERGY BURST GACHA STAGE ====================
	private static ItemUpgraderFeature.BagOfferSlot resolveActiveOffer(List<ItemUpgraderFeature.BagOfferSlot> bagOffers, ClientStateSnapshot s) {
		for (ItemUpgraderFeature.BagOfferSlot bo : bagOffers) {
			if (bo.slot() == s.upgraderSelectedSlot) {
				return bo;
			}
		}
		if (s.upgraderLastSacrificeItemId != null && !s.upgraderLastSacrificeItemId.isEmpty()) {
			for (ItemUpgraderFeature.BagOfferSlot bo : bagOffers) {
				String idStr = BuiltInRegistries.ITEM.getKey(bo.sample().getItem()).toString();
				if (idStr.equals(s.upgraderLastSacrificeItemId)) {
					s.upgraderSelectedSlot = bo.slot();
					return bo;
				}
			}
		}
		if (!bagOffers.isEmpty()) {
			ItemUpgraderFeature.BagOfferSlot first = bagOffers.get(0);
			s.upgraderSelectedSlot = first.slot();
			return first;
		}
		return null;
	}

	private static ItemUpgraderFeature.BagOfferSlot findMatchingRerollOffer(List<ItemUpgraderFeature.BagOfferSlot> bagOffers, ClientStateSnapshot s) {
		if (s.upgraderLastSacrificeItemId == null || s.upgraderLastSacrificeItemId.isEmpty()) {
			return null;
		}
		for (ItemUpgraderFeature.BagOfferSlot bo : bagOffers) {
			if (bo.slot() == s.upgraderSelectedSlot
					&& BuiltInRegistries.ITEM.getKey(bo.sample().getItem()).toString().equals(s.upgraderLastSacrificeItemId)) {
				return bo;
			}
		}
		for (ItemUpgraderFeature.BagOfferSlot bo : bagOffers) {
			if (BuiltInRegistries.ITEM.getKey(bo.sample().getItem()).toString().equals(s.upgraderLastSacrificeItemId)) {
				return bo;
			}
		}
		return null;
	}

	private void triggerRitualRoll(ClientStateSnapshot s, ItemUpgraderFeature.BagOfferSlot chosenOffer, Item targetItem) {
		long clickNow = System.currentTimeMillis();
		if (clickNow < s.upgraderSpinEndMs) {
			return;
		}
		if (chosenOffer == null || chosenOffer.totalCount() <= 0) {
			s.toastText = "Your inventory has no items to sacrifice!";
			s.toastOk = false;
			s.toastExpireMs = clickNow + 2600L;
			return;
		}
		ItemStack sample = chosenOffer.sample();
		if (sample.getItem() == targetItem && chosenOffer.enchantCount() == 0) {
			s.toastText = "Pick a different Target Reward item below!";
			s.toastOk = false;
			s.toastExpireMs = clickNow + 2600L;
			return;
		}

		int useAmt = Math.max(1, Math.min(chosenOffer.totalCount(), s.upgraderAmount));
		boolean fullPityPull = s.upgraderPity >= ItemUpgraderFeature.MAX_PITY;
		s.upgraderSelectedSlot = chosenOffer.slot();
		s.upgraderAmount = useAmt;
		s.upgraderSacrificedAmount = useAmt;
		s.upgraderLastSacrificeItemId = BuiltInRegistries.ITEM.getKey(sample.getItem()).toString();
		s.upgraderSacrificeName = sample.getHoverName().getString();
		s.upgraderSacrificeStack = sample.copyWithCount(1);
		s.upgraderRewardStack = ItemStack.EMPTY;
		s.upgraderStartedWithFullPity = fullPityPull;
		s.upgraderChance = ItemUpgraderFeature.calculateEffectiveWinChance(sample, useAmt, targetItem, s.upgraderPity);
		s.upgraderResultTargetId = s.upgraderTargetId;
		s.upgraderTargetName = new ItemStack(targetItem, 1).getHoverName().getString();

		s.upgraderModalOpen = true;
		s.upgraderSkipRequested = false;
		s.upgraderHasResult = false;
		s.upgraderResultRevealed = false;
		s.upgraderSpinStartMs = clickNow;
		s.upgraderSpinEndMs = clickNow + ClientStateSnapshot.RITUAL_DURATION_MS;
		s.upgraderRevealStartMs = 0L;
		s.upgraderLastTickBucket = -1;

		var sm = Minecraft.getInstance().getSoundManager();
		sm.play(SimpleSoundInstance.forUI(SoundEvents.ENCHANTMENT_TABLE_USE, fullPityPull ? 0.95F : 0.76F));
		sm.play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, fullPityPull ? 1.05F : 0.68F));
		if (fullPityPull) {
			sm.play(SimpleSoundInstance.forUI(SoundEvents.BEACON_ACTIVATE, 1.15F));
		}

		JsonObject o = new JsonObject();
		o.addProperty("slot", chosenOffer.slot());
		o.addProperty("amount", useAmt);
		o.addProperty("targetId", s.upgraderTargetId);
		sendAction("upgrader_roll", o);
	}

	static void closeRitualModal(ClientStateSnapshot s) {
		s.upgraderModalOpen = false;
		if (s.upgraderPendingPity >= 0.0) {
			s.upgraderPity = s.upgraderPendingPity;
			s.upgraderPendingPity = -1.0;
		}
		if (s.upgraderPendingFailStreak >= 0) {
			s.upgraderFailStreak = s.upgraderPendingFailStreak;
			s.upgraderPendingFailStreak = -1;
		}
	}

	static void skipRitualToReveal(ClientStateSnapshot s) {
		long now = System.currentTimeMillis();
		s.upgraderSkipRequested = true;
		if (s.upgraderHasResult) {
			s.upgraderSpinEndMs = now;
		}
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.38F));
	}

	private static void processRitualRevealIfReady(ClientStateSnapshot s, long now) {
		if (now < s.upgraderSpinEndMs || !s.upgraderHasResult || s.upgraderResultRevealed) {
			return;
		}
		s.upgraderResultRevealed = true;
		s.upgraderRevealStartMs = now;

		// Commit buffered server Pity at exact explosion moment (never earlier!)
		s.upgraderPity = s.upgraderPityAfter;
		if (s.upgraderPendingPity >= 0.0) {
			s.upgraderPity = s.upgraderPendingPity;
			s.upgraderPendingPity = -1.0;
		}
		if (s.upgraderPendingFailStreak >= 0) {
			s.upgraderFailStreak = s.upgraderPendingFailStreak;
			s.upgraderPendingFailStreak = -1;
		} else if (s.upgraderWon) {
			s.upgraderFailStreak = 0;
		}

		Identifier resId = Identifier.tryParse(s.upgraderResultTargetId);
		Item rewardItem = (resId != null && BuiltInRegistries.ITEM.containsKey(resId))
				? BuiltInRegistries.ITEM.getValue(resId)
				: Items.NETHERITE_INGOT;
		s.upgraderRewardStack = ItemUpgraderFeature.createRewardPreview(
				s.upgraderSacrificeStack,
				rewardItem,
				s.upgraderInheritedEnchants > 0,
				s.bypassEnchantConflicts
		);

		var sm = Minecraft.getInstance().getSoundManager();
		if (s.upgraderWon) {
			sm.play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.12F));
			sm.play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_CLUSTER_BREAK, 1.25F));
			sm.play(SimpleSoundInstance.forUI(SoundEvents.ENCHANTMENT_TABLE_USE, 1.18F));
			if (s.upgraderPityTriggered) {
				sm.play(SimpleSoundInstance.forUI(SoundEvents.TOTEM_USE, 1.15F));
			}
			String enchTag = s.upgraderInheritedEnchants > 0 ? (" · +" + s.upgraderInheritedEnchants + " Enchants") : "";
			String pityTag = s.upgraderPityTriggered ? " · 100% Pity" : "";
			s.toastText = "✦ Forged " + s.upgraderTargetName + enchTag + pityTag;
			s.toastOk = true;
			s.toastExpireMs = now + 4200L;
		} else {
			sm.play(SimpleSoundInstance.forUI(SoundEvents.GLASS_BREAK, 0.82F));
			sm.play(SimpleSoundInstance.forUI(SoundEvents.RESPAWN_ANCHOR_DEPLETE, 1.12F));
			sm.play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.95F));
			if (s.upgraderPityAfter >= ItemUpgraderFeature.MAX_PITY) {
				sm.play(SimpleSoundInstance.forUI(SoundEvents.BEACON_POWER_SELECT, 1.22F));
			}
			s.toastText = "✖ Failed · +" + s.upgraderXpRefund + " XP · Pity " + s.upgraderPityAfter + "%";
			s.toastOk = false;
			s.toastExpireMs = now + 4200L;
		}
	}

	private static long mixGachaSeed(long baseSeed, long salt) {
		long z = baseSeed + salt * 0x9E3779B97F4A7C15L;
		z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
		z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
		return z ^ (z >>> 31);
	}

	private static boolean isGachaWinSlot(int slotIdx, int landIdx, long spinSeed, ClientStateSnapshot s) {
		if (s.upgraderStartedWithFullPity) {
			return true;
		}
		if (slotIdx == landIdx) {
			if (s.upgraderHasResult) {
				return s.upgraderWon;
			}
			long roll = Math.floorMod(mixGachaSeed(spinSeed, slotIdx), 10000L);
			return roll < Math.round(s.upgraderChance * 100.0);
		}
		// Exciting near-miss jackpot card occasionally next to landing slot on failed pulls
		if (slotIdx == landIdx - 1 && s.upgraderHasResult && !s.upgraderWon
				&& Math.floorMod(mixGachaSeed(spinSeed, 777L), 3L) == 0L) {
			return true;
		}
		double visualRate = Math.max(0.16, Math.min(0.86, s.upgraderChance / 100.0));
		long roll = Math.floorMod(mixGachaSeed(spinSeed, slotIdx * 31L + 7L), 10000L);
		return roll < Math.round(visualRate * 10000.0);
	}

	void renderRitualGachaModal(GuiGraphics ctx, ClientStateSnapshot s, int mx, int my) {
		long now = System.currentTimeMillis();
		long elapsedMs = Math.max(0L, now - s.upgraderSpinStartMs);
		boolean spinning = now < s.upgraderSpinEndMs || !s.upgraderHasResult;
		processRitualRevealIfReady(s, now);

		int stageW = Math.min(368, Math.max(288, dash.width - 24));
		int stageH = Math.min(224, Math.max(198, dash.height - 16));
		int stageX = (dash.width - stageW) / 2;
		int stageY = (dash.height - stageH) / 2;

		double chargeT = Math.max(0.0, Math.min(1.0,
				elapsedMs / (double) Math.max(1L, ClientStateSnapshot.RITUAL_DURATION_MS)));
		double revSec = (!spinning && s.upgraderRevealStartMs > 0L)
				? Math.max(0.0, (now - s.upgraderRevealStartMs) / 1000.0)
				: 0.0;

		boolean goldenPitySpin = s.upgraderStartedWithFullPity;

		// 1. Clean Translucent Backdrop Dim + Sleek Rounded Void Client Modal Panel
		ctx.fill(0, 0, dash.width, dash.height, 0x92040308);
		CrimsonTheme.drawPanel(ctx, stageX, stageY, stageW, stageH);

		int accentBorder = spinning
				? (goldenPitySpin ? CrimsonTheme.GOLD : CrimsonTheme.AMETHYST)
				: (s.upgraderWon ? (s.upgraderPityTriggered ? CrimsonTheme.GOLD : CrimsonTheme.EMERALD) : CrimsonTheme.CRIMSON_BRIGHT);
		CrimsonTheme.drawRoundedOutline(ctx, stageX, stageY, stageW, stageH, 8.0F, 0.65F, CrimsonTheme.withAlpha(accentBorder, 185));

		// Resolve Target Preview Stack for Roulette Cards
		Identifier resTargetId = Identifier.tryParse(
				(s.upgraderResultTargetId != null && !s.upgraderResultTargetId.isEmpty()) ? s.upgraderResultTargetId : s.upgraderTargetId);
		Item targetItemObj = (resTargetId != null && BuiltInRegistries.ITEM.containsKey(resTargetId))
				? BuiltInRegistries.ITEM.getValue(resTargetId)
				: Items.NETHERITE_INGOT;
		ItemStack targetCardStack = ItemUpgraderFeature.createRewardPreview(
				s.upgraderSacrificeStack,
				targetItemObj,
				!s.upgraderSacrificeStack.isEmpty() && !s.upgraderSacrificeStack.getEnchantments().isEmpty(),
				s.bypassEnchantConflicts
		);
		ItemStack essenceCardStack = new ItemStack(Items.EXPERIENCE_BOTTLE);

		// 2. Clean Header + Top-Right Close Button
		String stageTitle;
		int titleColor;
		String stageSub;
		if (spinning) {
			if (goldenPitySpin) {
				stageTitle = "☀ DIVINE PITY GACHA SPIN";
				titleColor = CrimsonTheme.GOLD;
				stageSub = "100% Guaranteed Jackpot  ·  " + s.upgraderSacrificedAmount + "x " + s.upgraderSacrificeName + " ➔ " + s.upgraderTargetName;
			} else {
				stageTitle = "✦ ARCANE GACHA ROULETTE";
				titleColor = CrimsonTheme.TEXT_PRIMARY;
				stageSub = s.upgraderSacrificedAmount + "x " + s.upgraderSacrificeName + " ➔ " + s.upgraderTargetName + "  ·  Win Rate: " + s.upgraderChance + "%";
			}
		} else if (s.upgraderWon) {
			stageTitle = s.upgraderPityTriggered ? "☀ DIVINE PITY JACKPOT!" : "✦ JACKPOT FORGED!";
			titleColor = CrimsonTheme.GOLD;
			String enchTag = s.upgraderInheritedEnchants > 0 ? (" · +" + s.upgraderInheritedEnchants + " Enchants Inherited") : "";
			stageSub = "Obtained " + s.upgraderTargetName + enchTag;
		} else {
			boolean maxed = s.upgraderPityAfter >= ItemUpgraderFeature.MAX_PITY;
			stageTitle = maxed ? "☀ PITY MAXED — 100% READY!" : "✖ ESSENCE EXTRACTED";
			titleColor = maxed ? CrimsonTheme.GOLD : CrimsonTheme.CRIMSON_BRIGHT;
			stageSub = "Converted into +" + s.upgraderXpRefund + " XP & +" + s.upgraderPityGain + "% Arcane Pity";
		}

		drawCenteredText(ctx, stageTitle, stageX + stageW / 2, stageY + 7, titleColor);
		drawCenteredText(ctx, trimToWidth(stageSub, stageW - 48), stageX + stageW / 2, stageY + 19, CrimsonTheme.TEXT_SECONDARY);

		if (!spinning) {
			int xBtnX = stageX + stageW - 23;
			int xBtnY = stageY + 6;
			boolean hovX = inRect(mx, my, xBtnX, xBtnY, 16, 16);
			CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, xBtnX, xBtnY, 16, 16, "✕", false, hovX);
			dash.clickZones.add(new ClickZone(xBtnX, xBtnY, 16, 16, () -> closeRitualModal(s)));
		}

		ctx.fill(stageX + 12, stageY + 32, stageX + stageW - 12, stageY + 33, CrimsonTheme.withAlpha(CrimsonTheme.BORDER_SUBTLE, 115));

		// 3. Strictly Clipped Center Viewport (Gacha Spin Reel while spinning; Contained Pedestal on reveal)
		int viewX = stageX + 14;
		int viewY = stageY + 39;
		int viewW = stageW - 28;
		int viewH = Math.max(74, stageH - 136);
		float viewCx = viewX + viewW * 0.5F;
		float viewCy = viewY + viewH * 0.5F;

		CrimsonTheme.drawRoundedGradient(ctx, viewX, viewY, viewW, viewH, 6.0F, 0xF408060E, 0xF60C0814);
		CrimsonTheme.drawRoundedOutline(ctx, viewX, viewY, viewW, viewH, 6.0F, 0.6F,
				CrimsonTheme.withAlpha(accentBorder, spinning ? 145 : 195));

		if (spinning) {
			final int totalCards = 44;
			final int landIndex = 34;
			final int cardW = 50;
			final int cardH = Math.min(64, viewH - 14);
			final int cardGap = 6;
			final int stride = cardW + cardGap;

			long spinSeed = s.upgraderSpinStartMs ^ (Double.doubleToLongBits(s.upgraderChance) * 0x5DEECE66DL);
			double subCardJitter = (((Math.floorMod(mixGachaSeed(spinSeed, 999L), 10000L) / 10000.0) - 0.5) * 24.0);

			double startPx = 2.0 * stride;
			double endPx = landIndex * stride + subCardJitter;
			double ease = 1.0 - Math.pow(1.0 - chargeT, 4.25);
			double scrollPx = startPx + (endPx - startPx) * ease;

			// Mechanical Roulette Tick Sound each time a new card crosses the center needle
			int needleCardIdx = (int) Math.round(scrollPx / stride);
			if (needleCardIdx != s.upgraderLastTickBucket && needleCardIdx >= 2 && needleCardIdx <= landIndex) {
				s.upgraderLastTickBucket = needleCardIdx;
				boolean winPassing = isGachaWinSlot(needleCardIdx, landIndex, spinSeed, s);
				var sm = Minecraft.getInstance().getSoundManager();
				float tickPitch = 0.92F + (float) (chargeT * 0.52F);
				SoundEvent clickEv = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.withDefaultNamespace("ui.button.click"));
				if (clickEv != null) {
					sm.play(SimpleSoundInstance.forUI(clickEv, tickPitch, 0.26F));
				}
				if (winPassing) {
					SoundEvent chimeEv = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.withDefaultNamespace("block.amethyst_block.chime"));
					if (chimeEv != null) {
						sm.play(SimpleSoundInstance.forUI(chimeEv, 1.05F + (float) (chargeT * 0.35F), 0.22F));
					}
				}
			}

			ctx.enableScissor(viewX + 1, viewY + 1, viewX + viewW - 1, viewY + viewH - 1);

			// Subtle center rail line behind scrolling cards
			int railY = Math.round(viewCy);
			ctx.fill(viewX + 4, railY, viewX + viewW - 4, railY + 1, 0x24FFFFFF);

			int cardTop = Math.round(viewCy - cardH * 0.5F);
			for (int i = 0; i < totalCards; i++) {
				float cardCx = viewCx + (float) (i * stride - scrollPx);
				if (cardCx + cardW * 0.5F < viewX - 4 || cardCx - cardW * 0.5F > viewX + viewW + 4) {
					continue;
				}
				boolean winCard = isGachaWinSlot(i, landIndex, spinSeed, s);
				float distNorm = Math.min(1.0F, Math.abs(cardCx - viewCx) / (float) stride);
				float focus = 1.0F - distNorm;

				int cx0 = Math.round(cardCx - cardW * 0.5F);
				int cy0 = Math.round(cardTop - focus * 2.0F);

				int topBg = winCard
						? CrimsonTheme.lerpColor(0xEE22190A, 0xF636260C, focus)
						: CrimsonTheme.lerpColor(0xEE120F1A, 0xF21B1626, focus);
				int botBg = winCard ? 0xF4110D06 : 0xF40A0810;
				int rimCol = winCard
						? CrimsonTheme.withAlpha(CrimsonTheme.GOLD, (int) (145 + 105 * focus))
						: CrimsonTheme.withAlpha(focus > 0.55F ? CrimsonTheme.AMETHYST : CrimsonTheme.BORDER_SUBTLE, (int) (130 + 90 * focus));
				int stripCol = winCard ? CrimsonTheme.GOLD : 0xFF7B5EA7;

				CrimsonTheme.drawRoundedGradient(ctx, cx0, cy0, cardW, cardH, 4.5F, topBg, botBg);
				CrimsonTheme.drawRoundedOutline(ctx, cx0, cy0, cardW, cardH, 4.5F, 0.55F, rimCol);
				CrimsonTheme.drawRoundedRect(ctx, cx0 + 4, cy0 + cardH - 3.2F, cardW - 8, 1.6F, 0.8F, CrimsonTheme.withAlpha(stripCol, 220));

				if (winCard) {
					CrimsonTheme.drawCircle(ctx, cardCx, cy0 + cardH * 0.42F, 14.0F + focus * 2.5F,
							CrimsonTheme.withAlpha(CrimsonTheme.GOLD, (int) (26 + 34 * focus)));
				}

				float iconScale = (winCard ? 1.32F : 1.18F) + focus * 0.12F;
				drawScaledItemCentered(ctx, winCard ? targetCardStack : essenceCardStack,
						cardCx, cy0 + cardH * 0.41F, iconScale, 0.0F);

				String tag = winCard ? "JACKPOT" : "+XP";
				int tagCol = winCard ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_MUTED;
				GuiCompat.push(ctx);
				float tagScale = 0.66F;
				float tw = this.textRenderer.width(tag) * tagScale;
				GuiCompat.translate(ctx, cardCx - tw * 0.5F, cy0 + cardH - 11.0F);
				GuiCompat.scale(ctx, tagScale, tagScale);
				ctx.drawString(this.textRenderer, tag, 0, 0, tagCol);
				GuiCompat.pop(ctx);
			}

			// Soft Left & Right Edge Vignettes inside Scissored Reel
			int vigW = 28;
			for (int vx = 0; vx < vigW; vx++) {
				int a = (int) Math.round(215 * Math.pow(1.0 - (vx / (double) vigW), 1.7));
				int col = (a << 24) | 0x07050C;
				ctx.fill(viewX + 1 + vx, viewY + 1, viewX + 2 + vx, viewY + viewH - 1, col);
				ctx.fill(viewX + viewW - 2 - vx, viewY + 1, viewX + viewW - 1 - vx, viewY + viewH - 1, col);
			}

			ctx.disableScissor();

			// Crisp Center Laser Needle & Pointer Caps
			int needleCol = goldenPitySpin ? CrimsonTheme.GOLD : 0xFFFFDF75;
			int needleX = Math.round(viewCx);
			ctx.fill(needleX - 2, viewY + 2, needleX + 3, viewY + viewH - 2, CrimsonTheme.withAlpha(needleCol, 34));
			ctx.fill(needleX, viewY + 1, needleX + 1, viewY + viewH - 1, CrimsonTheme.withAlpha(needleCol, 235));
			CrimsonTheme.drawRoundedRect(ctx, viewCx - 4.5F, viewY - 1.5F, 9.0F, 3.5F, 1.5F, needleCol);
			CrimsonTheme.drawRoundedRect(ctx, viewCx - 4.5F, viewY + viewH - 2.0F, 9.0F, 3.5F, 1.5F, needleCol);
		} else {
			// ==================== STRICTLY CLIPPED REVEAL PEDESTAL ====================
			ctx.enableScissor(viewX + 1, viewY + 1, viewX + viewW - 1, viewY + viewH - 1);

			float auraR = Math.min(36.0F, viewH * 0.44F);
			double slowRot = now * 0.0008;

			if (s.upgraderWon) {
				drawSmoothRadialGlow(ctx, viewCx, viewCy - 2.0F, auraR + 10.0F, 0x4423D17B, 0x000A3822);
				drawSmoothRadialGlow(ctx, viewCx, viewCy - 2.0F, auraR * 0.82F, 0x78FFD859, 0x0023D17B);
				drawSmoothGlowRing(ctx, viewCx, viewCy - 2.0F, auraR * 0.78F, 0.55F, 2.2F, 0x99FFE074);

				if (revSec < 0.65) {
					double p = revSec / 0.65;
					float swR = (float) (8.0 + easeOutCubic(p) * (auraR + 24.0));
					int swAlpha = (int) Math.round(190 * Math.pow(1.0 - p, 1.7));
					drawSmoothGlowRing(ctx, viewCx, viewCy - 2.0F, swR, 0.75F, 3.0F, withAlpha(0xFFE680, swAlpha));
				}

				for (int i = 0; i < 6; i++) {
					double orbAng = slowRot * 1.6 + i * (Math.PI * 2.0 / 6.0);
					float orbR = auraR * 0.76F + (float) Math.sin(now * 0.003 + i) * 3.0F;
					float ox = viewCx + (float) (Math.cos(orbAng) * orbR);
					float oy = (viewCy - 2.0F) + (float) (Math.sin(orbAng) * orbR * 0.72);
					drawSmoothRadialGlow(ctx, ox, oy, 3.6F, (i % 2 == 0) ? 0xCCFFE885 : 0xCC4DFFAA, 0x00000000);
				}

				float popScale;
				if (revSec < 0.45) {
					double u = revSec / 0.45;
					double c1 = 1.70158;
					double c3 = c1 + 1.0;
					double easeBack = 1.0 + c3 * Math.pow(u - 1.0, 3.0) + c1 * Math.pow(u - 1.0, 2.0);
					popScale = (float) Math.max(0.1, 2.05 * easeBack);
				} else {
					popScale = 2.05F;
				}
				float bobY = (float) (Math.sin(now * 0.0036) * 2.0);
				ItemStack displayReward = s.upgraderRewardStack.isEmpty() ? targetCardStack : s.upgraderRewardStack;
				drawScaledItemCentered(ctx, displayReward, viewCx, viewCy - 4.0F + bobY, popScale, 0.0F);

				if (inRect(mx, my, Math.round(viewCx - 22), Math.round(viewCy - 26), 44, 44)) {
					dash.hoveredTooltipStack = displayReward;
				}
			} else {
				drawSmoothRadialGlow(ctx, viewCx, viewCy - 2.0F, auraR + 6.0F, 0x38FF2E4C, 0x0020040A);
				drawSmoothGlowRing(ctx, viewCx, viewCy - 2.0F, auraR * 0.72F, 0.5F, 2.0F, 0x77FF5268);

				if (revSec < 0.55) {
					double p = revSec / 0.55;
					float swR = (float) (8.0 + easeOutCubic(p) * (auraR + 18.0));
					int swAlpha = (int) Math.round(175 * Math.pow(1.0 - p, 1.8));
					drawSmoothGlowRing(ctx, viewCx, viewCy - 2.0F, swR, 0.65F, 2.6F, withAlpha(0xFF425E, swAlpha));
				}

				for (int i = 0; i < 5; i++) {
					double xpAng = slowRot * 1.9 + i * (Math.PI * 2.0 / 5.0);
					float ox = viewCx + (float) (Math.cos(xpAng) * (auraR * 0.68F));
					float oy = (viewCy - 2.0F) + (float) (Math.sin(xpAng) * (auraR * 0.52F));
					drawSmoothRadialGlow(ctx, ox, oy, 4.2F, 0xAA9EFF4D, 0x00000000);
				}

				float xpScale = (float) (1.82 * Math.min(1.0, easeOutCubic(Math.min(1.0, revSec / 0.35))));
				float bobY = (float) (Math.sin(now * 0.0036) * 1.8);
				drawScaledItemCentered(ctx, essenceCardStack, viewCx, viewCy - 4.0F + bobY, xpScale, 0.0F);
			}

			ctx.disableScissor();
		}

		// 4. Neat Info, Spin Progress & Rounded Arcane Pity Section (Zero Overlap)
		int infoY = viewY + viewH + 7;
		if (spinning) {
			String phaseTxt = chargeT < 0.68
					? (goldenPitySpin ? "☀ Spinning Golden Guarantee Reel..." : "✦ Rolling Arcane Gacha Reel...")
					: "✦ Decelerating — Locking Fate Under Needle...";
			drawCenteredText(ctx, phaseTxt, stageX + stageW / 2, infoY, goldenPitySpin ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_PRIMARY);

			// Smooth Thin Spin Deceleration Bar
			int progY = infoY + 13;
			CrimsonTheme.drawRoundedRect(ctx, viewX, progY, viewW, 5.0F, 2.5F, CrimsonTheme.BG_INPUT);
			CrimsonTheme.drawRoundedOutline(ctx, viewX, progY, viewW, 5.0F, 2.5F, 0.5F, CrimsonTheme.BORDER_SUBTLE);
			float progW = (float) (viewW * easeOutCubic(chargeT));
			if (progW > 2.0F) {
				CrimsonTheme.drawRoundedGradient(ctx, viewX, progY, progW, 5.0F, 2.5F,
						goldenPitySpin ? CrimsonTheme.GOLD : CrimsonTheme.AMETHYST,
						goldenPitySpin ? 0xFFD98218 : CrimsonTheme.CRIMSON_BRIGHT);
			}

			int skipW = 132;
			int skipH = 18;
			int skipX = stageX + (stageW - skipW) / 2;
			int skipY = stageY + stageH - 25;
			boolean canSkipNow = elapsedMs >= 250L;
			boolean hovSkip = canSkipNow && inRect(mx, my, skipX, skipY, skipW, skipH);
			CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, skipX, skipY, skipW, skipH, "⏭ Skip Spin [Space]", false, hovSkip);
			if (canSkipNow) {
				dash.clickZones.add(new ClickZone(skipX, skipY, skipW, skipH, () -> skipRitualToReveal(s)));
			}
		} else {
			String rollSummary;
			int rollCol;
			double displayPity;
			if (s.upgraderWon) {
				rollSummary = s.upgraderPityTriggered
						? "☀ 100% Divine Pity Consumed  ·  Arcane Pity Reset to 0%"
						: ("Rolled " + s.upgraderRolled + "% ≤ " + s.upgraderChance + "% Needed  ·  JACKPOT!");
				rollCol = s.upgraderPityTriggered ? CrimsonTheme.GOLD : CrimsonTheme.EMERALD;
				displayPity = s.upgraderPity;
			} else {
				double fillAnim = easeOutCubic(Math.min(1.0, revSec / 0.75));
				displayPity = s.upgraderPityBefore + (s.upgraderPityAfter - s.upgraderPityBefore) * fillAnim;
				rollSummary = "Rolled " + s.upgraderRolled + "% > " + s.upgraderChance + "% Needed  ·  Pity +" + s.upgraderPityGain + "%";
				rollCol = CrimsonTheme.TEXT_SECONDARY;
			}
			drawCenteredText(ctx, trimToWidth(rollSummary, viewW), stageX + stageW / 2, infoY, rollCol);

			int pityLblY = infoY + 12;
			boolean maxPityNow = displayPity >= ItemUpgraderFeature.MAX_PITY - 0.01;
			String pityLeft = maxPityNow
					? "☀ Pity: 100% READY"
					: String.format(Locale.ROOT, "✦ Pity: %.1f%%", displayPity);
			String pityRight = maxPityNow ? "Guaranteed" : ("Streak " + s.upgraderFailStreak);
			ctx.drawString(this.textRenderer, pityLeft, viewX, pityLblY,
					maxPityNow ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_SECONDARY);
			ctx.drawString(this.textRenderer, pityRight,
					viewX + viewW - this.textRenderer.width(pityRight), pityLblY,
					maxPityNow ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_MUTED);

			drawArcanePityBar(ctx, viewX, pityLblY + 11, viewW, 7, displayPity, now);

			// Action Buttons
			var clientPlayer = Minecraft.getInstance().player;
			List<ItemUpgraderFeature.BagOfferSlot> liveOffers = clientPlayer == null
					? List.of()
					: ItemUpgraderFeature.collectPlayerOffers(clientPlayer.getInventory());
			ItemUpgraderFeature.BagOfferSlot rerollOffer = findMatchingRerollOffer(liveOffers, s);

			Identifier tIdent = Identifier.tryParse(s.upgraderTargetId);
			Item tItem = (tIdent != null && BuiltInRegistries.ITEM.containsKey(tIdent)) ? BuiltInRegistries.ITEM.getValue(tIdent) : Items.NETHERITE_INGOT;
			boolean canRerollSameItem = rerollOffer != null
					&& rerollOffer.totalCount() > 0
					&& (rerollOffer.sample().getItem() != tItem || rerollOffer.enchantCount() > 0);

			int btnY = stageY + stageH - 25;
			int btnH = 18;
			if (canRerollSameItem) {
				int nextAmt = Math.max(1, Math.min(rerollOffer.totalCount(), s.upgraderAmount));
				double nextChance = ItemUpgraderFeature.calculateEffectiveWinChance(rerollOffer.sample(), nextAmt, tItem, s.upgraderPity);
				boolean nextIsFullPity = s.upgraderPity >= ItemUpgraderFeature.MAX_PITY;
				int btnW = (viewW - 8) / 2;
				int leftBtnX = viewX;
				int rightBtnX = viewX + btnW + 8;

				String rerollLabel = nextIsFullPity
						? "☀ Roll 100% Pity"
						: ("↻ Roll Again · " + nextChance + "%");
				int rerollCol = nextIsFullPity ? 0xFFB87414 : 0xFF7D1D58;
				boolean hovReroll = inRect(mx, my, leftBtnX, btnY, btnW, btnH);
				CrimsonTheme.drawButton(ctx, this.textRenderer, leftBtnX, btnY, btnW, btnH,
						trimToWidth(rerollLabel, btnW - 8), rerollCol, hovReroll);
				final ItemUpgraderFeature.BagOfferSlot finalReroll = rerollOffer;
				final Item finalTItem = tItem;
				dash.clickZones.add(new ClickZone(leftBtnX, btnY, btnW, btnH, () -> triggerRitualRoll(s, finalReroll, finalTItem)));

				String closeLabel = s.upgraderWon ? "✦ Claim" : "Done";
				int closeColor = s.upgraderWon ? 0xFF1B7A4C : 0xFF352230;
				boolean hovClose = inRect(mx, my, rightBtnX, btnY, btnW, btnH);
				CrimsonTheme.drawButton(ctx, this.textRenderer, rightBtnX, btnY, btnW, btnH, closeLabel, closeColor, hovClose);
				dash.clickZones.add(new ClickZone(rightBtnX, btnY, btnW, btnH, () -> closeRitualModal(s)));
			} else {
				int btnW = Math.min(180, viewW);
				int btnX = stageX + (stageW - btnW) / 2;
				String closeLabel = s.upgraderWon ? "✦ Claim" : "Done";
				int closeColor = s.upgraderWon ? 0xFF1B7A4C : CrimsonTheme.CRIMSON;
				boolean hovClose = inRect(mx, my, btnX, btnY, btnW, btnH);
				CrimsonTheme.drawButton(ctx, this.textRenderer, btnX, btnY, btnW, btnH, closeLabel, closeColor, hovClose);
				dash.clickZones.add(new ClickZone(btnX, btnY, btnW, btnH, () -> closeRitualModal(s)));
			}
		}
	}

	private static void drawArcanePityBar(GuiGraphics ctx, int x, int y, int w, int h, double pityPct, long now) {
		double clamped = Math.max(0.0, Math.min(100.0, pityPct));
		boolean full = clamped >= 100.0;
		boolean soft = !full && clamped >= ItemUpgraderFeature.SOFT_PITY_THRESHOLD;

		float r = h * 0.5F;
		int borderCol = full ? CrimsonTheme.GOLD : (soft ? 0xFFFF8C38 : CrimsonTheme.BORDER_SUBTLE);
		CrimsonTheme.drawRoundedRect(ctx, x, y, w, h, r, CrimsonTheme.BG_INPUT);
		CrimsonTheme.drawRoundedOutline(ctx, x, y, w, h, r, 0.55F, CrimsonTheme.withAlpha(borderCol, 195));

		float fillW = (float) ((clamped / 100.0) * w);
		if (fillW > 1.5F) {
			int topCol;
			int botCol;
			if (full) {
				int pulse = (int) (35 * (0.5 + 0.5 * Math.sin(now * 0.008)));
				topCol = (0xFF << 24) | (255 << 16) | (Math.min(255, 210 + pulse) << 8) | 90;
				botCol = 0xFFD98218;
			} else if (soft) {
				topCol = 0xFFFFA040;
				botCol = 0xFFC8286E;
			} else {
				topCol = 0xFFC86BFF;
				botCol = 0xFF5D2BB8;
			}
			CrimsonTheme.drawRoundedGradient(ctx, x, y, fillW, h, Math.min(r, fillW * 0.5F), topCol, botCol);
		}

		int softX = x + (int) Math.round(w * (ItemUpgraderFeature.SOFT_PITY_THRESHOLD / 100.0));
		ctx.fill(softX, y + 1, softX + 1, y + h - 1, full ? 0x77FFFFFF : 0x88FFBC3B);
	}

	// ==================== SMOOTH OPENGL VECTOR & EASING PRIMITIVES ====================
	private static double easeOutCubic(double t) {
		double clamped = Math.max(0.0, Math.min(1.0, t));
		return 1.0 - Math.pow(1.0 - clamped, 3.0);
	}

	private static double easeInCubic(double t) {
		double clamped = Math.max(0.0, Math.min(1.0, t));
		return clamped * clamped * clamped;
	}

	private static double easeInQuad(double t) {
		double clamped = Math.max(0.0, Math.min(1.0, t));
		return clamped * clamped;
	}

	private static double easeInOutCubic(double t) {
		double c = Math.max(0.0, Math.min(1.0, t));
		return c < 0.5 ? 4.0 * c * c * c : 1.0 - Math.pow(-2.0 * c + 2.0, 3.0) / 2.0;
	}

	private static double easeInOutSine(double t) {
		double c = Math.max(0.0, Math.min(1.0, t));
		return -(Math.cos(Math.PI * c) - 1.0) / 2.0;
	}

	private static void drawSmoothRadialGlow(GuiGraphics ctx, float cx, float cy, float radius, int centerColor, int edgeColor) {
		if (radius <= 0.4F || ((centerColor >>> 24) & 0xFF) == 0) {
			return;
		}
		GuiVectorRenderer.drawRadialDisc(ctx, true, cx, cy, radius, 48, centerColor, edgeColor);
	}

	private static void drawSmoothGlowRing(GuiGraphics ctx, float cx, float cy, float radius, float coreHalfW, float featherW, int color) {
		int baseAlpha = (color >>> 24) & 0xFF;
		if (radius <= 0.8F || baseAlpha <= 0) {
			return;
		}
		int softColor = withAlpha(color, Math.max(1, (int) (baseAlpha * 0.42F)));
		int zeroColor = withAlpha(color, 0);
		float rInnerEdge = Math.max(0.2F, radius - coreHalfW - featherW);
		float rOuterEdge = radius + coreHalfW + featherW;
		float rCoreIn = Math.max(0.2F, radius - coreHalfW);
		float rCoreOut = radius + coreHalfW;
		GuiVectorRenderer.drawAnnulusRing(ctx, true, cx, cy, rInnerEdge, radius, 64, zeroColor, softColor);
		GuiVectorRenderer.drawAnnulusRing(ctx, true, cx, cy, radius, rOuterEdge, 64, softColor, zeroColor);
		GuiVectorRenderer.drawAnnulusRing(ctx, true, cx, cy, rCoreIn, rCoreOut, 64, color, color);
	}

	private static int lerpColorRgb(int c1, int c2, float t, int alpha) {
		int r1 = (c1 >>> 16) & 0xFF;
		int g1 = (c1 >>> 8) & 0xFF;
		int b1 = c1 & 0xFF;
		int r2 = (c2 >>> 16) & 0xFF;
		int g2 = (c2 >>> 8) & 0xFF;
		int b2 = c2 & 0xFF;
		int r = Math.round(r1 + (r2 - r1) * t);
		int g = Math.round(g1 + (g2 - g1) * t);
		int b = Math.round(b1 + (b2 - b1) * t);
		return (Math.max(0, Math.min(255, alpha)) << 24) | (r << 16) | (g << 8) | b;
	}

	private void drawCenteredText(GuiGraphics ctx, String text, int centerX, int y, int color) {
		ctx.drawString(this.textRenderer, text, centerX - this.textRenderer.width(text) / 2, y, color);
	}

	private static void drawRuneDiamond(GuiGraphics ctx, int cx, int cy, int radius, int coreColor, int glowColor) {
		ctx.fill(cx - radius, cy, cx + radius + 1, cy + 1, glowColor);
		ctx.fill(cx, cy - radius, cx + 1, cy + radius + 1, glowColor);
		if (radius >= 2) {
			ctx.fill(cx - 1, cy - 1, cx + 2, cy + 2, coreColor);
		} else {
			ctx.fill(cx, cy, cx + 1, cy + 1, coreColor);
		}
	}

	private static void drawScaledItemCentered(GuiGraphics ctx, ItemStack stack, float cx, float cy, float scale, float tiltDeg) {
		if (stack == null || stack.isEmpty() || scale <= 0.04F) {
			return;
		}
		GuiCompat.push(ctx);
		GuiCompat.translate(ctx, cx, cy);
		if (Math.abs(tiltDeg) > 0.01F) {
			GuiCompat.rotate(ctx, (float) Math.toRadians(tiltDeg));
		}
		GuiCompat.scale(ctx, scale, scale);
		ctx.renderItem(stack, -8, -8);
		GuiCompat.pop(ctx);
	}
}
