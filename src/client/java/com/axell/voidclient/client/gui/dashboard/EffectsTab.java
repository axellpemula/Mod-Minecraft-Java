package com.axell.voidclient.client.gui.dashboard;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.feature.EnchantFeature;
import com.axell.voidclient.client.gui.*;
import com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.NamedEntry;
import com.google.gson.JsonObject;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/** Dashboard tab #10: Effects. */
final class EffectsTab extends DashboardTab {
	EffectsTab(VoidDashboardScreen dash) {
		super(dash);
	}

	private static final List<NamedEntry> EFFECTS = List.of(
			new NamedEntry("minecraft:night_vision", "Night Vision"),
			new NamedEntry("minecraft:speed", "Speed"),
			new NamedEntry("minecraft:haste", "Haste"),
			new NamedEntry("minecraft:strength", "Strength"),
			new NamedEntry("minecraft:regeneration", "Regeneration"),
			new NamedEntry("minecraft:resistance", "Resistance"),
			new NamedEntry("minecraft:fire_resistance", "Fire Resistance"),
			new NamedEntry("minecraft:water_breathing", "Water Breathing"),
			new NamedEntry("minecraft:jump_boost", "Jump Boost"),
			new NamedEntry("minecraft:absorption", "Absorption"),
			new NamedEntry("minecraft:health_boost", "Health Boost"),
			new NamedEntry("minecraft:saturation", "Saturation"),
			new NamedEntry("minecraft:slow_falling", "Slow Falling"),
			new NamedEntry("minecraft:conduit_power", "Conduit Power"),
			new NamedEntry("minecraft:dolphins_grace", "Dolphin's Grace"),
			new NamedEntry("minecraft:hero_of_the_village", "Hero of the Village")
	);

	// ==================== TAB 9: POTION EFFECTS ====================
	@Override
	int render(GuiGraphics ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		y = drawToggleCard(ctx, x, y, w, "Fullbright",
				s.fullbright, clipTop, clipBot, mx, my, () -> {
					s.fullbright = !s.fullbright;
					JsonObject o = new JsonObject();
					o.addProperty("value", s.fullbright);
					sendAction("toggle_fullbright", o);
				});
		y = drawToggleCard(ctx, x, y, w, "Infinite Duration",
				s.effectInfinite, clipTop, clipBot, mx, my, () -> s.effectInfinite = !s.effectInfinite);

		if (!s.effectInfinite) {
			y = drawSliderCard(ctx, "eff_sec", x, y, w, "Duration", s.effectSeconds + "s",
					s.effectSeconds, 30, 1800, clipTop, clipBot, mx, my,
					v -> s.effectSeconds = v, v -> s.effectSeconds = v);
		}
		y = drawSliderCard(ctx, "eff_amp", x, y, w, "Amplifier",
				"Tier " + EnchantFeature.toRoman(s.effectAmplifier + 1),
				s.effectAmplifier + 1, 1, 10, clipTop, clipBot, mx, my,
				v -> s.effectAmplifier = v - 1, v -> s.effectAmplifier = v - 1);

		int half = (w - 6) / 2;
		drawActionBtn(ctx, x, y, half, 18, "Cure Negative", 0xFF2E6B4E, clipTop, clipBot, mx, my,
				() -> sendAction("effect_clear_negative", new JsonObject()));
		drawActionBtn(ctx, x + half + 6, y, half, 18, "Clear All", 0xFF5A1D28, clipTop, clipBot, mx, my,
				() -> sendAction("effect_clear_all", new JsonObject()));
		y += 24;

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "EFFECTS");
		y += 16;
		for (int i = 0; i < EFFECTS.size(); i += 2) {
			for (int col = 0; col < 2 && (i + col) < EFFECTS.size(); col++) {
				NamedEntry eff = EFFECTS.get(i + col);
				int cx = x + col * (half + 6);
				drawActionBtn(ctx, cx, y, half, 19, eff.label() + " " + EnchantFeature.toRoman(s.effectAmplifier + 1),
						0xFF2A1822, clipTop, clipBot, mx, my, () -> {
							JsonObject o = new JsonObject();
							o.addProperty("id", eff.id());
							o.addProperty("seconds", s.effectSeconds);
							o.addProperty("amplifier", s.effectAmplifier);
							o.addProperty("infinite", s.effectInfinite);
							sendAction("effect_apply", o);
						});
			}
			y += 22;
		}
		return y;
	}
}
