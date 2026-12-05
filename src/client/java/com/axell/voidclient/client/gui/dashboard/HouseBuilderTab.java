package com.axell.voidclient.client.gui.dashboard;

import com.axell.voidclient.builder.HouseBuilderCatalog;
import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.item.VoidItems;
import com.axell.voidclient.client.gui.*;
import com.google.gson.JsonObject;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/** Dashboard tab #17: House Builder. */
final class HouseBuilderTab extends DashboardTab {
	HouseBuilderTab(VoidDashboardScreen dash) {
		super(dash);
	}

	// ==================== TAB 17: HOUSE BUILDER ====================
	@Override
	int render(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "HOUSE BUILDER");
		y += 18;

		HouseBuilderCatalog.StructureEntry entry = HouseBuilderCatalog.getById(s.builderStructureId);
		String curName = entry != null ? entry.nameEn : s.builderStructureId;
		String curMeta = entry != null
				? (entry.sizeX + "x" + entry.sizeY + "x" + entry.sizeZ + " · " + HouseBuilderCatalog.size() + " Structures")
				: (HouseBuilderCatalog.size() + " Structures");

		int heroH = 44;
		CrimsonTheme.drawCard(ctx, x, y, w, heroH, false, 0xFF38E8B0);
		ItemStack wandStack = new ItemStack(VoidItems.BUILDER_WAND);
		ctx.drawItem(wandStack, x + 10, y + 14);
		ctx.drawTextWithShadow(textRenderer, trimToWidth(curName, w - 40), x + 34, y + 9, CrimsonTheme.TEXT_PRIMARY);
		ctx.drawTextWithShadow(textRenderer, trimToWidth(curMeta, w - 40), x + 34, y + 20, CrimsonTheme.TEXT_SECONDARY);
		String srcSummary = s.builderConsumeInventory ? "Mode: Bag Blocks" : "Mode: Free Blocks";
		ctx.drawTextWithShadow(textRenderer, srcSummary, x + 34, y + 31, s.builderConsumeInventory ? CrimsonTheme.GOLD : CrimsonTheme.EMERALD);
		y += heroH + 6;

		int half = (w - 6) / 2;
		drawActionBtn(ctx, x, y, half, 20, "Builder Studio", 0xFF19A96B, clipTop, clipBot, mx, my, () -> {
			s.builderInspectMode = false;
			if (this.client != null) {
				this.client.setScreen(new BuilderWandScreen());
			}
		});
		drawActionBtn(ctx, x + half + 6, y, w - half - 6, 20, "+ Builder Wand", 0xFF1F7EA8, clipTop, clipBot, mx, my,
				() -> sendAction("builder_claim_wand", new JsonObject()));
		y += 23;

		drawActionBtn(ctx, x, y, half, 20, "Blueprint Scanner", 0xFF0E7490, clipTop, clipBot, mx, my, () -> {
			if (this.client != null) {
				this.client.setScreen(new BlueprintScannerScreen());
			}
		});
		drawActionBtn(ctx, x + half + 6, y, w - half - 6, 20, "+ Scanner", 0xFF6D28D9, clipTop, clipBot, mx, my,
				() -> sendAction("builder_claim_scanner", new JsonObject()));
		y += 26;

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "OPTIONS");
		y += 18;
		y = drawToggleCard(ctx, x, y, w, "Use Bag Blocks",
				s.builderConsumeInventory, clipTop, clipBot, mx, my,
				() -> sendAction("builder_toggle_source", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Auto-Foundation",
				s.builderAutoFoundation, clipTop, clipBot, mx, my,
				() -> sendAction("builder_toggle_foundation", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Pull Backpack & Chests",
				s.builderPullContainers, clipTop, clipBot, mx, my,
				() -> sendAction("builder_toggle_pull_containers", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Build Particles",
				s.builderParticles, clipTop, clipBot, mx, my,
				() -> sendAction("builder_toggle_particles", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Clear Air",
				s.builderClearAir, clipTop, clipBot, mx, my,
				() -> sendAction("builder_toggle_clear_air", new JsonObject()));

		String spdBadge = s.builderSpeed >= 6 ? "Instant" : ("Lv." + s.builderSpeed);
		y = drawSliderCard(ctx, "builder_spd", x, y, w, "Build Speed", spdBadge,
				s.builderSpeed, 1, 6, clipTop, clipBot, mx, my,
				v -> s.builderSpeed = v,
				v -> sendIntAction("builder_set_speed", v));

		y += 2;
		drawActionBtn(ctx, x, y, half, 19, "Snap Preview", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my,
				() -> sendAction("builder_snap_here", new JsonObject()));
		String undoTxt = s.builderUndoCount > 0 ? ("Undo (" + s.builderUndoCount + ")") : "Undo";
		drawActionBtn(ctx, x + half + 6, y, w - half - 6, 19, undoTxt, 0xFF3A2029, clipTop, clipBot, mx, my,
				() -> sendAction("builder_undo", new JsonObject()));
		return y + 24;
	}
}
