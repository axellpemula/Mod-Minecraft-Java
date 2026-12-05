package com.axell.voidclient.client.gui.dashboard;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.gui.*;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/** Dashboard tab #7: Repair. */
final class RepairTab extends DashboardTab {
	RepairTab(VoidDashboardScreen dash) {
		super(dash);
	}

	// ==================== TAB 6: REPAIR WORKSHOP ====================
	@Override
	int render(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		y = drawHeldItemShowcase(ctx, s, x, y, w, clipTop, clipBot, mx, my);

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w,
				s.damagedCount > 0 ? ("REPAIR · " + s.damagedCount + " Damaged") : "REPAIR");
		y += 18;

		int half = (w - 6) / 2;
		drawActionBtn(ctx, x, y, half, 22, "Held Item", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> sendRepair("held"));
		drawActionBtn(ctx, x + half + 6, y, half, 22, "Armor", 0xFF2D5B88, clipTop, clipBot, mx, my, () -> sendRepair("armor"));
		y += 26;
		drawActionBtn(ctx, x, y, half, 22, "Hotbar", 0xFF2E6B4E, clipTop, clipBot, mx, my, () -> sendRepair("hotbar"));
		drawActionBtn(ctx, x + half + 6, y, half, 22, "All Inventory", 0xFF8C4A19, clipTop, clipBot, mx, my, () -> sendRepair("all"));
		return y + 26;
	}

	private int drawHeldItemShowcase(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		MinecraftClient mc = MinecraftClient.getInstance();
		ItemStack liveStack = (mc.player != null) ? mc.player.getMainHandStack() : ItemStack.EMPTY;
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, 28);
		CrimsonTheme.drawCard(ctx, x, y, w, 28, hov, liveStack.isEmpty() ? CrimsonTheme.BORDER_SUBTLE : CrimsonTheme.GOLD);

		drawModernSlotBox(ctx, x + 6, y + 4, 20, 20, !liveStack.isEmpty(), hov, CrimsonTheme.GOLD);
		if (!liveStack.isEmpty()) {
			ctx.drawItem(liveStack, x + 8, y + 6);
			ctx.drawStackOverlay(this.textRenderer, liveStack, x + 8, y + 6);
			ctx.drawTextWithShadow(textRenderer, trimToWidth(liveStack.getName().getString(), w - 42), x + 32, y + 5, CrimsonTheme.GOLD);
			if (liveStack.isDamageable()) {
				int rem = liveStack.getMaxDamage() - liveStack.getDamage();
				ctx.drawTextWithShadow(textRenderer, rem + " / " + liveStack.getMaxDamage() + " Durability", x + 32, y + 16, CrimsonTheme.TEXT_SECONDARY);
			} else {
				ctx.drawTextWithShadow(textRenderer, "Ready", x + 32, y + 16, CrimsonTheme.TEXT_MUTED);
			}
			if (hov && inRect(mx, my, x + 6, y + 4, 20, 20)) {
				dash.hoveredTooltipStack = liveStack;
			}
		} else {
			ctx.drawTextWithShadow(textRenderer, "Hold an item in mainhand",
					x + 32, y + 10, CrimsonTheme.TEXT_MUTED);
		}
		return y + 32;
	}
}
