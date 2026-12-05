package com.axell.voidclient.client.gui.dashboard;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.VoidModClient;
import com.axell.voidclient.client.gui.*;
import com.google.gson.JsonObject;

import net.minecraft.client.gui.DrawContext;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/** Dashboard tab #0: Protection. */
final class ProtectionTab extends DashboardTab {
	ProtectionTab(VoidDashboardScreen dash) {
		super(dash);
	}

	// ==================== TAB 0: PROTECTION ====================
	@Override
	int render(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "SURVIVAL SHIELD & VISION");
		y += 18;
		y = drawToggleCard(ctx, x, y, w, "Immortal",
				s.immortal, clipTop, clipBot, mx, my, () -> sendAction("toggle_immortal", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Fullbright",
				s.fullbright, clipTop, clipBot, mx, my, () -> {
					s.fullbright = !s.fullbright;
					JsonObject o = new JsonObject();
					o.addProperty("value", s.fullbright);
					sendAction("toggle_fullbright", o);
				});

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y + 4, w, "AUTO-TOTEM: " + s.totemCount + "");
		y += 22;
		y = drawToggleCard(ctx, x, y, w, "Auto-Totem",
				s.autoTotem, clipTop, clipBot, mx, my, () -> sendAction("toggle_autototem", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Auto-Refill",
				s.autoTotemOffhand, clipTop, clipBot, mx, my, () -> sendAction("toggle_autototem_offhand", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Low-HP Panic Saver",
				s.panicSaver, clipTop, clipBot, mx, my, () -> sendAction("toggle_panic_saver", new JsonObject()));

		y = drawSliderCard(ctx, "panic_hp", x, y, w, "Panic HP Threshold", (s.panicHpThreshold / 2.0F) + " ❤",
				s.panicHpThreshold, 2, 18, clipTop, clipBot, mx, my,
				v -> s.panicHpThreshold = v,
				v -> sendIntAction("set_panic_hp", v));

		String rbdHdr = s.returnByDeathCooldownLeft > 0
				? ("⏪ RETURN BY DEATH COOLDOWN: " + s.returnByDeathCooldownLeft + "S")
				: "⏪ RETURN BY DEATH";
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y + 4, w, rbdHdr);
		y += 22;
		y = drawToggleCard(ctx, x, y, w, "Return by Death",
				s.returnByDeath, clipTop, clipBot, mx, my, () -> sendAction("toggle_rbd", new JsonObject()));

		y = drawSliderCard(ctx, "rbd_sec", x, y, w,
				"Rewind Time Window",
				"-" + s.returnByDeathSeconds + "s",
				s.returnByDeathSeconds, 15, 60, clipTop, clipBot, mx, my,
				v -> s.returnByDeathSeconds = v,
				v -> sendIntAction("set_rbd_seconds", v));

		String cdBadge = s.returnByDeathCooldown == 0 ? "Always Ready" : (s.returnByDeathCooldown + "s");
		y = drawSliderCard(ctx, "rbd_cd", x, y, w,
				"Rewind Cooldown",
				cdBadge,
				s.returnByDeathCooldown, 0, 300, clipTop, clipBot, mx, my,
				v -> s.returnByDeathCooldown = v,
				v -> sendIntAction("set_rbd_cooldown", v));

		String tsKey = VoidModClient.getKeyLabel(VoidModClient.timeStopKey, "V");
		String tsHdr = s.timeStopActive
				? ("⏸ TIME STOP · FROZEN [" + tsKey + "]")
				: ("⏸ TIME STOP · [" + tsKey + "]");
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y + 4, w, tsHdr);
		y += 22;
		y = drawToggleCard(ctx, x, y, w, "Time Stop",
				s.timeStopEnabled, clipTop, clipBot, mx, my,
				() -> sendAction("toggle_timestop_enabled", new JsonObject()));
		return y;
	}
}
