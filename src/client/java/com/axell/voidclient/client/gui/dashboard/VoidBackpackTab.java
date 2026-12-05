package com.axell.voidclient.client.gui.dashboard;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.VoidModClient;
import com.axell.voidclient.client.gui.*;
import com.google.gson.JsonObject;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/** Dashboard tab #18: Void Backpack. */
final class VoidBackpackTab extends DashboardTab {
	VoidBackpackTab(VoidDashboardScreen dash) {
		super(dash);
	}

	// ==================== TAB 18: VOID BACKPACK ====================
	@Override
	int render(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "VOID BACKPACK");
		y += 18;

		String kBp = VoidModClient.getKeyLabel(VoidModClient.voidBackpackKey, "B");
		int heroH = 44;
		CrimsonTheme.drawCard(ctx, x, y, w, heroH, false, 0xFFA855F7);
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, icon("backpack"), x + 9, y + 12,
				0.0F, 0.0F, 20, 20, 64, 64, 64, 64);
		ctx.drawTextWithShadow(textRenderer, s.backpackUsed + " / 270 Slots",
				x + 35, y + 9, CrimsonTheme.TEXT_PRIMARY);
		ctx.drawTextWithShadow(textRenderer, "5 Pages · Key [" + kBp + "]",
				x + 35, y + 20, CrimsonTheme.TEXT_SECONDARY);
		ctx.drawTextWithShadow(textRenderer, s.backpackAutoOverflow ? "Overflow: ON" : "Overflow: OFF",
				x + 35, y + 31, s.backpackAutoOverflow ? CrimsonTheme.EMERALD : CrimsonTheme.TEXT_MUTED);
		y += heroH + 6;

		int half = (w - 6) / 2;
		drawActionBtn(ctx, x, y, half, 20, "Open [" + kBp + "]", 0xFF7E22CE, clipTop, clipBot, mx, my,
				() -> sendAction("backpack_open", new JsonObject()));
		drawActionBtn(ctx, x + half + 6, y, w - half - 6, 20, "Quick-Stack", 0xFF0F766E, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("includeBackpack", true);
			sendAction("backpack_quick_stack", o);
		});
		y += 24;

		drawActionBtn(ctx, x, y, half, 19, "Sort Backpack", 0xFF334155, clipTop, clipBot, mx, my,
				() -> sendAction("backpack_sort", new JsonObject()));
		drawActionBtn(ctx, x + half + 6, y, w - half - 6, 19, "Sort Bag", 0xFF334155, clipTop, clipBot, mx, my,
				() -> sendAction("backpack_sort_bag", new JsonObject()));
		y += 23;

		drawActionBtn(ctx, x, y, half, 19, "Deposit Match", 0xFF4C1D95, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("page", s.backpackActivePage);
			sendAction("backpack_deposit_matching", o);
		});
		drawActionBtn(ctx, x + half + 6, y, w - half - 6, 19, "Deposit Bag", 0xFF312E81, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("page", s.backpackActivePage);
			sendAction("backpack_deposit_bag", o);
		});
		y += 25;

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "OPTIONS");
		y += 18;
		y = drawToggleCard(ctx, x, y, w, "Mining Overflow",
				s.backpackAutoOverflow, clipTop, clipBot, mx, my,
				() -> sendAction("backpack_toggle_overflow", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Hotbar Auto-Refill",
				s.backpackAutoRefill, clipTop, clipBot, mx, my,
				() -> sendAction("backpack_toggle_refill", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Mining Junk Filter",
				s.backpackFilterJunk, clipTop, clipBot, mx, my,
				() -> sendAction("backpack_toggle_junk", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Builder Material Pull",
				s.builderPullContainers, clipTop, clipBot, mx, my,
				() -> sendAction("builder_toggle_pull_containers", new JsonObject()));
		return y + 10;
	}
}
