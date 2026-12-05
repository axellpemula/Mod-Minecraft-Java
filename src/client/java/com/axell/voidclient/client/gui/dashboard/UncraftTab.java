package com.axell.voidclient.client.gui.dashboard;

import java.util.List;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.feature.UncraftFeature;
import com.axell.voidclient.client.gui.*;
import com.google.gson.JsonObject;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/** Dashboard tab #9: Uncraft. */
final class UncraftTab extends DashboardTab {
	UncraftTab(VoidDashboardScreen dash) {
		super(dash);
	}

	// ==================== TAB 8: UNCRAFTER & ENCHANT BOOK EXTRACTOR ====================
	@Override
	int render(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		var mc = MinecraftClient.getInstance();
		var clientPlayer = mc.player;
		var clientWorld = mc.world;
		List<UncraftFeature.UncraftCandidate> candidates = (clientPlayer == null || clientWorld == null)
				? List.of()
				: UncraftFeature.collectUncraftableSlots(clientWorld, clientPlayer.getInventory());

		UncraftFeature.UncraftCandidate active = null;
		for (UncraftFeature.UncraftCandidate c : candidates) {
			if (c.slot() == s.uncraftSelectedSlot) {
				active = c;
				break;
			}
		}
		if (active == null && !candidates.isEmpty()) {
			active = candidates.get(0);
			s.uncraftSelectedSlot = active.slot();
		}

		int maxBatches = active == null ? 1 : Math.max(1, active.maxBatches());
		s.uncraftBatches = Math.max(1, Math.min(maxBatches, s.uncraftBatches));

		UncraftFeature.UncraftPlan plan = (active == null || clientPlayer == null || clientWorld == null)
				? new UncraftFeature.UncraftPlan(false, "No craftable or enchanted items.", 0, 0, List.of(), List.of(), false)
				: UncraftFeature.buildPlan(clientWorld, clientPlayer.getInventory(), active.slot(), s.uncraftBatches, s.uncraftSplitBooks);

		// 1. Top Deconstruction & Enchanted Book Preview Card
		List<ItemStack> allOutputs = plan.allOutputs();
		int outCell = 22;
		int outGap = 3;
		int outAreaX = x + 48;
		int outAreaW = Math.max(44, w - 56);
		int outCols = Math.max(1, (outAreaW + outGap) / (outCell + outGap));
		int outRows = allOutputs.isEmpty() ? 1 : ((allOutputs.size() + outCols - 1) / outCols);
		int previewCardH = Math.max(54, 24 + outRows * (outCell + outGap) + 4);

		CrimsonTheme.drawCard(ctx, x, y, w, previewCardH, false, plan.canUncraft() ? CrimsonTheme.EMERALD : CrimsonTheme.BORDER_SUBTLE);
		String cardHdr = active == null
				? "PREVIEW"
				: (Math.max(1, plan.requiredInputCount()) + "x " + active.sample().getName().getString());
		ctx.drawTextWithShadow(textRenderer, trimToWidth(cardHdr, w - 14), x + 8, y + 6, CrimsonTheme.GOLD);

		// Source Item 3D Slot
		int srcX = x + 8;
		int srcY = y + 20;
		drawModernSlotBox(ctx, srcX, srcY, 24, 24, active != null, false, CrimsonTheme.GOLD);
		if (active != null) {
			ItemStack inDisp = active.sample().copyWithCount(Math.min(99, Math.max(1, plan.requiredInputCount())));
			ctx.drawItem(inDisp, srcX + 4, srcY + 4);
			ctx.drawStackOverlay(textRenderer, inDisp, srcX + 4, srcY + 4);
			if (inClip(mx, my, clipTop, clipBot) && inRect(mx, my, srcX, srcY, 24, 24)) {
				dash.hoveredTooltipStack = active.sample();
			}
		}
		ctx.drawTextWithShadow(textRenderer, "➔", x + 36, srcY + 8, CrimsonTheme.EMERALD);

		// Returned Raw Materials + Enchanted Books 3D Slots
		if (!plan.canUncraft()) {
			ctx.drawTextWithShadow(textRenderer, trimToWidth(plan.reason(), outAreaW), outAreaX, srcY + 8, CrimsonTheme.TEXT_MUTED);
		} else {
			for (int i = 0; i < allOutputs.size(); i++) {
				ItemStack outStack = allOutputs.get(i);
				int c = i % outCols;
				int r = i / outCols;
				int ox = outAreaX + c * (outCell + outGap);
				int oy = srcY + r * (outCell + outGap);
				boolean isBook = outStack.isOf(Items.ENCHANTED_BOOK);
				boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, ox, oy, outCell, outCell);

				drawModernSlotBox(ctx, ox, oy, outCell, outCell, true, hov, isBook ? CrimsonTheme.AMETHYST : CrimsonTheme.EMERALD);
				ctx.drawItem(outStack, ox + 3, oy + 3);
				ctx.drawStackOverlay(textRenderer, outStack, ox + 3, oy + 3);
				if (hov) {
					dash.hoveredTooltipStack = outStack;
				}
			}
		}
		y += previewCardH + 5;

		// 2. Split Enchanted Books Toggle
		y = drawToggleCard(ctx, x, y, w, "Split Books",
				s.uncraftSplitBooks, clipTop, clipBot, mx, my,
				() -> s.uncraftSplitBooks = !s.uncraftSplitBooks);

		// 3. Batch Count Slider (when stackable craftable items allow >1 batch)
		if (maxBatches > 1 && active != null) {
			int perBatch = Math.max(1, active.requiredPerBatch());
			y = drawSliderCard(ctx, "uncraft_batch", x, y, w,
					"Batches",
					s.uncraftBatches + "x · " + (s.uncraftBatches * perBatch) + " items",
					s.uncraftBatches, 1, maxBatches, clipTop, clipBot, mx, my,
					v -> s.uncraftBatches = v,
					v -> s.uncraftBatches = v);
		}

		// 4. Primary Uncraft Action Button
		String btnLabel;
		if (!plan.canUncraft()) {
			btnLabel = "Select an Item";
		} else if (!plan.enchantBooks().isEmpty() && plan.disenchantOnlyKeepBase()) {
			btnLabel = "✦ Extract Books · " + plan.enchantBooks().size();
		} else if (!plan.enchantBooks().isEmpty()) {
			btnLabel = "✦ Uncraft + Extract Books";
		} else {
			btnLabel = "✦ Uncraft Item";
		}
		final UncraftFeature.UncraftCandidate chosen = active;
		drawActionBtn(ctx, x, y, w, 21, btnLabel, plan.canUncraft() ? CrimsonTheme.CRIMSON : 0xFF3A2029, clipTop, clipBot, mx, my, () -> {
			if (chosen == null || !plan.canUncraft()) return;
			JsonObject o = new JsonObject();
			o.addProperty("slot", chosen.slot());
			o.addProperty("batches", s.uncraftBatches);
			o.addProperty("splitBooks", s.uncraftSplitBooks);
			sendAction("uncraft_execute", o);
		});
		y += 26;

		// 5. 3D Uncraftable Gear / Bag Picker Grid
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "ITEMS · " + candidates.size());
		y += 15;
		int cell = 22;
		int gap = 3;
		int cols = Math.max(1, (w + gap) / (cell + gap));

		if (candidates.isEmpty()) {
			ctx.drawTextWithShadow(textRenderer, "No craftable or enchanted items.", x + 4, y + 4, CrimsonTheme.TEXT_MUTED);
			return y + 18;
		}

		int col = 0;
		for (UncraftFeature.UncraftCandidate cand : candidates) {
			int gx = x + col * (cell + gap);
			int gy = y;
			boolean sel = (active != null && cand.slot() == active.slot());
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, gx, gy, cell, cell);

			drawModernSlotBox(ctx, gx, gy, cell, cell, sel, hov, CrimsonTheme.GOLD);

			ItemStack iconSt = cand.sample().copyWithCount(Math.min(99, cand.availableCount()));
			ctx.drawItem(iconSt, gx + 3, gy + 3);
			if (cand.availableCount() > 1) {
				String cntStr = cand.availableCount() > 99 ? "99+" : String.valueOf(cand.availableCount());
				ctx.drawTextWithShadow(textRenderer, cntStr, gx + cell - textRenderer.getWidth(cntStr) - 1, gy + cell - 9, 0xFFFFFFFF);
			} else if (!cand.slotTag().isEmpty()) {
				ctx.drawTextWithShadow(textRenderer, cand.slotTag(), gx + 2, gy + 2, sel ? CrimsonTheme.GOLD : 0xFFB8A8B0);
			}
			if (cand.enchantCount() > 0) {
				ctx.fill(gx + cell - 4, gy + 2, gx + cell - 2, gy + 4, 0xFFB86BFF);
			}
			if (hov) {
				dash.hoveredTooltipStack = cand.sample();
			}
			addClippedClick(gx, gy, cell, cell, clipTop, clipBot, () -> {
				s.uncraftSelectedSlot = cand.slot();
				s.uncraftBatches = 1;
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
}
