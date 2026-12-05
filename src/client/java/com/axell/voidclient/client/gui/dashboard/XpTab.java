package com.axell.voidclient.client.gui.dashboard;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.gui.*;

import net.minecraft.client.gui.DrawContext;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/** Dashboard tab #11: XP Manager. */
final class XpTab extends DashboardTab {
	XpTab(VoidDashboardScreen dash) {
		super(dash);
	}

	// ==================== TAB 8: XP MANAGER ====================
	@Override
	int render(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		CrimsonTheme.drawCard(ctx, x, y, w, 28, false, CrimsonTheme.EMERALD);
		ctx.drawTextWithShadow(textRenderer, "Level: " + s.xpLevel, x + 8, y + 6, CrimsonTheme.EMERALD);
		ctx.drawTextWithShadow(textRenderer, "Total XP: " + s.xpTotal, x + 8, y + 16, CrimsonTheme.TEXT_SECONDARY);
		drawActionBtn(ctx, x + w - 78, y + 5, 72, 18, "Set Level", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
			try {
				int lv = Integer.parseInt(dash.primaryInput.getText().trim());
				sendXp("set_level", lv);
			} catch (NumberFormatException e) {
				s.toastText = "Enter a valid number.";
				s.toastOk = false;
				s.toastExpireMs = System.currentTimeMillis() + 2500L;
			}
		});
		y += 34;

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "QUICK XP");
		y += 16;
		int third = (w - 8) / 3;
		drawActionBtn(ctx, x, y, third, 20, "+1", 0xFF245B42, clipTop, clipBot, mx, my, () -> sendXp("add_levels", 1));
		drawActionBtn(ctx, x + third + 4, y, third, 20, "+10", 0xFF245B42, clipTop, clipBot, mx, my, () -> sendXp("add_levels", 10));
		drawActionBtn(ctx, x + (third + 4) * 2, y, w - (third + 4) * 2, 20, "+50", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> sendXp("add_levels", 50));
		y += 24;
		drawActionBtn(ctx, x, y, third, 20, "+100", 0xFF7B2CBF, clipTop, clipBot, mx, my, () -> sendXp("add_levels", 100));
		drawActionBtn(ctx, x + third + 4, y, third, 20, "-10", 0xFF47202B, clipTop, clipBot, mx, my, () -> sendXp("add_levels", -10));
		drawActionBtn(ctx, x + (third + 4) * 2, y, w - (third + 4) * 2, 20, "Reset", 0xFF6B1D2A, clipTop, clipBot, mx, my, () -> sendXp("reset", 0));
		return y + 24;
	}
}
