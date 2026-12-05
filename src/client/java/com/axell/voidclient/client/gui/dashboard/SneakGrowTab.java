package com.axell.voidclient.client.gui.dashboard;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.gui.*;
import com.google.gson.JsonObject;

import net.minecraft.client.gui.DrawContext;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/** Dashboard tab #2: Sneak Grow. */
final class SneakGrowTab extends DashboardTab {
	SneakGrowTab(VoidDashboardScreen dash) {
		super(dash);
	}

	// ==================== TAB 2: SNEAK GROW ====================
	@Override
	int render(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "SNEAK GROW");
		y += 18;
		y = drawToggleCard(ctx, x, y, w, "Sneak Grow",
				s.sneakGrow, clipTop, clipBot, mx, my, () -> sendAction("toggle_sneakgrow", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Instant Maturity",
				s.sneakGrowInstant, clipTop, clipBot, mx, my, () -> sendAction("toggle_sneak_instant", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Particles",
				s.sneakGrowParticles, clipTop, clipBot, mx, my, () -> sendAction("toggle_sneak_particles", new JsonObject()));

		y = drawSliderCard(ctx, "sneak_rad", x, y, w, "Radius", s.sneakGrowRadius + "m",
				s.sneakGrowRadius, 1, 10, clipTop, clipBot, mx, my,
				v -> s.sneakGrowRadius = v,
				v -> sendIntAction("set_sneak_radius", v));
		y = drawSliderCard(ctx, "sneak_spd", x, y, w, "Growth Speed", "x" + s.sneakGrowSpeed,
				s.sneakGrowSpeed, 1, 20, clipTop, clipBot, mx, my,
				v -> s.sneakGrowSpeed = v,
				v -> sendIntAction("set_sneak_speed", v));
		return y;
	}
}
