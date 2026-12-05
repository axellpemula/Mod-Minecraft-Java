package com.axell.voidclient.client.gui.dashboard;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.gui.*;
import com.google.gson.JsonObject;

import net.minecraft.client.gui.DrawContext;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/** Dashboard tab #13: Waypoints. */
final class WaypointsTab extends DashboardTab {
	WaypointsTab(VoidDashboardScreen dash) {
		super(dash);
	}

	private static final int[] WAYPOINT_COLORS = {
			0xFFDC1E36, 0xFFFF8822, 0xFFFFCC22, 0xFF23D17B, 0xFF38C9FF, 0xFFA26BFF, 0xFFFF66B8
	};

	// ==================== TAB 10: WAYPOINTS ====================
	@Override
	int render(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		y = drawBackLocationCard(ctx, s, x, y, w, clipTop, clipBot, mx, my);

		CrimsonTheme.drawCard(ctx, x, y, w, 26, false, s.selectedWaypointColor);
		ctx.drawTextWithShadow(textRenderer, "Color:", x + 7, y + 9, CrimsonTheme.TEXT_SECONDARY);
		int swX = x + 42;
		for (int color : WAYPOINT_COLORS) {
			boolean selCol = (s.selectedWaypointColor == color);
			CrimsonTheme.drawRoundedRect(ctx, swX, y + 6, 13, 13, 3.0F, color);
			CrimsonTheme.drawRoundedOutline(ctx, swX, y + 6, 13, 13, 3.0F, selCol ? 0.85F : 0.5F,
					selCol ? 0xFFFFFFFF : CrimsonTheme.BORDER_SUBTLE);
			addClippedClick(swX, y + 6, 13, 13, clipTop, clipBot, () -> s.selectedWaypointColor = color);
			swX += 16;
		}
		drawActionBtn(ctx, x + w - 74, y + 4, 70, 18, "+ Save", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
			if (this.client != null) {
				// Open the dedicated waypoint-name prompt so players can type a custom name & pick a color
				this.client.setScreen(new WaypointNameScreen(dash));
			}
		});
		y += 30;

		int wpHalf = (w - 6) / 2;
		boolean hovBeacon = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, wpHalf, 17);
		boolean hovDeath = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x + wpHalf + 6, y, w - wpHalf - 6, 17);
		CrimsonTheme.drawSubtleButton(ctx, textRenderer, x, y, wpHalf, 17,
				"3D Markers: " + (s.waypointBeacons ? "ON" : "OFF"), s.waypointBeacons, hovBeacon);
		CrimsonTheme.drawSubtleButton(ctx, textRenderer, x + wpHalf + 6, y, w - wpHalf - 6, 17,
				"Death Pin: " + (s.autoDeathWaypoint ? "ON" : "OFF"), s.autoDeathWaypoint, hovDeath);
		addClippedClick(x, y, wpHalf, 17, clipTop, clipBot,
				() -> sendAction("waypoint_toggle_beacons", new JsonObject()));
		addClippedClick(x + wpHalf + 6, y, w - wpHalf - 6, 17, clipTop, clipBot,
				() -> sendAction("waypoint_toggle_death_pin", new JsonObject()));
		y += 23;

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "WAYPOINTS · " + s.waypoints.size());
		y += 16;
		for (ClientStateSnapshot.WaypointItem wp : s.waypoints) {
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, 24);
			CrimsonTheme.drawCard(ctx, x, y, w, 24, hov, wp.color);
			ctx.drawTextWithShadow(textRenderer, trimToWidth(wp.name, w - 98), x + 8, y + 4, CrimsonTheme.TEXT_PRIMARY);
			String sub = wp.dimension.replace("minecraft:", "") + " · " + (int) wp.x + ", " + (int) wp.y + ", " + (int) wp.z;
			ctx.drawTextWithShadow(textRenderer, sub, x + 8, y + 14, CrimsonTheme.TEXT_MUTED);

			drawActionBtn(ctx, x + w - 22, y + 4, 18, 16, "✕", 0xFF5A1D28, clipTop, clipBot, mx, my, () -> {
				JsonObject o = new JsonObject();
				o.addProperty("id", wp.id);
				sendAction("waypoint_delete", o);
			});
			drawActionBtn(ctx, x + w - 68, y + 4, 42, 16, "Warp", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
				JsonObject o = new JsonObject();
				o.addProperty("id", wp.id);
				sendAction("waypoint_tp", o);
			});
			y += 27;
		}
		return y;
	}
}
