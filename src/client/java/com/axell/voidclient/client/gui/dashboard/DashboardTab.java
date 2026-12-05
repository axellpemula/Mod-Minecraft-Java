package com.axell.voidclient.client.gui.dashboard;

import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.gui.*;

/**
 * One page of the Void Client dashboard. The screen ({@link VoidDashboardScreen}) owns layout, scrolling,
 * the sidebar and input routing; a tab only draws its own content and registers click/slider zones
 * through the shared widget toolkit below.
 */
abstract class DashboardTab {
	protected final VoidDashboardScreen dash;
	protected final Minecraft client;
	protected final Font textRenderer;

	DashboardTab(VoidDashboardScreen dash) {
		this.dash = dash;
		this.client = Minecraft.getInstance();
		this.textRenderer = this.client.font;
	}

	/** Draws the tab content starting at {@code y} and returns the y below the last element (content height). */
	abstract int render(GuiGraphics ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my);

	// ------------------------------------------------------------------ shared widget toolkit

	protected final int drawToggleCard(GuiGraphics ctx, int x, int y, int w, String title, boolean state, int clipTop, int clipBot, int mx, int my, Runnable onClick) {
		return dash.drawToggleCard(ctx, x, y, w, title, state, clipTop, clipBot, mx, my, onClick);
	}

	protected final int drawSliderCard(GuiGraphics ctx, String id, int x, int y, int w, String label, String badge, int value, int min, int max, int clipTop, int clipBot, int mx, int my, IntConsumer onPreview, IntConsumer onRelease) {
		return dash.drawSliderCard(ctx, id, x, y, w, label, badge, value, min, max, clipTop, clipBot, mx, my, onPreview, onRelease);
	}

	protected final void drawActionBtn(GuiGraphics ctx, int x, int y, int w, int h, String label, int color, int clipTop, int clipBot, int mx, int my, Runnable onClick) {
		dash.drawActionBtn(ctx, x, y, w, h, label, color, clipTop, clipBot, mx, my, onClick);
	}

	protected final void addClippedClick(int x, int y, int w, int h, int clipTop, int clipBot, Runnable action) {
		dash.addClippedClick(x, y, w, h, clipTop, clipBot, action);
	}

	protected final String trimToWidth(String text, int maxW) {
		return dash.trimToWidth(text, maxW);
	}

	protected final int drawBackLocationCard(GuiGraphics ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		return dash.drawBackLocationCard(ctx, s, x, y, w, clipTop, clipBot, mx, my);
	}
}
