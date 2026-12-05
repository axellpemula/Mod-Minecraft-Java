package com.axell.voidclient.client.gui.dashboard;

import com.axell.voidclient.autopilot.AutoPilotOre;
import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.gui.*;
import com.google.gson.JsonObject;

import net.minecraft.client.gui.DrawContext;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/** Dashboard tab #1: Vein & Tree (incl. Auto Pilot). */
final class VeinTreeTab extends DashboardTab {
	VeinTreeTab(VoidDashboardScreen dash) {
		super(dash);
	}

	// ==================== TAB 1: VEIN MINER & TREE ====================
	@Override
	int render(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "VEIN MINER & TREE");
		y += 18;
		y = drawToggleCard(ctx, x, y, w, "Vein Miner",
				s.veinMiner, clipTop, clipBot, mx, my, () -> sendAction("toggle_vein", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Tree Capitator",
				s.treeCapitator, clipTop, clipBot, mx, my, () -> sendAction("toggle_tree", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Auto-Collect",
				s.veinAutoCollect, clipTop, clipBot, mx, my, () -> sendAction("toggle_autocollect", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Instant Smelt",
				s.instantSmelt, clipTop, clipBot, mx, my, () -> sendAction("toggle_instant_smelt", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Fast Leaf Decay",
				s.fastLeafDecay, clipTop, clipBot, mx, my, () -> sendAction("toggle_leafdecay", new JsonObject()));

		y = drawSliderCard(ctx, "vein_max", x, y, w, "Max Blocks", s.veinMaxBlocks + "",
				s.veinMaxBlocks, 4, 128, clipTop, clipBot, mx, my,
				v -> s.veinMaxBlocks = v,
				v -> sendIntAction("set_vein_max", v));

		return renderAutoPilotSection(ctx, s, x, y, w, clipTop, clipBot, mx, my);
	}

	// ---- Auto Pilot (AI miner) — lives in the Vein & Tree tab
	private int renderAutoPilotSection(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y + 4, w, s.autoPilot ? "AUTO PILOT · RUNNING" : "AUTO PILOT");
		y += 22;
		y = drawToggleCard(ctx, x, y, w, "Auto Pilot",
				s.autoPilot, clipTop, clipBot, mx, my, () -> sendAction("ap_toggle", new JsonObject()));

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y + 4, w, "ORES · TAP AGAIN = ★ PRIORITY");
		y += 20;
		int half = (w - 6) / 2;
		AutoPilotOre[] ores = AutoPilotOre.values();
		for (int i = 0; i < ores.length; i += 2) {
			for (int col = 0; col < 2 && (i + col) < ores.length; col++) {
				AutoPilotOre ore = ores[i + col];
				int cx = x + col * (half + 6);
				boolean on = ore.in(s.apOreMask);
				boolean star = on && ore.in(s.apPriorityMask);
				boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, cx, y, half, 20);
				CrimsonTheme.drawCard(ctx, cx, y, half, 20, hov, star ? CrimsonTheme.GOLD : (on ? CrimsonTheme.CRIMSON : 0));
				ctx.drawTextWithShadow(textRenderer, (star ? "★ " : "") + ore.label, cx + 7, y + 6,
						star ? CrimsonTheme.GOLD : (on ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_MUTED));
				CrimsonTheme.drawPillSwitch(ctx, cx + half - 34, y + 3, on, hov);
				addClippedClick(cx, y, half, 20, clipTop, clipBot, () -> {
					JsonObject o = new JsonObject();
					o.addProperty("ore", ore.key);
					sendAction("ap_cycle_ore", o);
				});
			}
			y += 23;
		}
		y += 2;

		y = drawSliderCard(ctx, "ap_radius", x, y, w, "Search Radius", s.apRadius + "m",
				s.apRadius, 16, 64, clipTop, clipBot, mx, my,
				v -> s.apRadius = v,
				v -> sendIntAction("ap_set_radius", v));
		y = drawSliderCard(ctx, "ap_miny", x, y, w, "Min Y", String.valueOf(s.apMinY),
				s.apMinY, -64, 320, clipTop, clipBot, mx, my,
				v -> s.apMinY = v,
				v -> sendIntAction("ap_set_miny", v));
		y = drawSliderCard(ctx, "ap_maxy", x, y, w, "Max Y", String.valueOf(s.apMaxY),
				s.apMaxY, -64, 320, clipTop, clipBot, mx, my,
				v -> s.apMaxY = v,
				v -> sendIntAction("ap_set_maxy", v));
		y = drawSliderCard(ctx, "ap_target", x, y, w, "Stop After", s.apTarget == 0 ? "∞" : (s.apTarget + " ores"),
				s.apTarget, 0, 256, clipTop, clipBot, mx, my,
				v -> s.apTarget = v,
				v -> sendIntAction("ap_set_target", v));
		y = drawSliderCard(ctx, "ap_flee", x, y, w, "Flee At", s.apFleeHp + " HP",
				s.apFleeHp, 2, 16, clipTop, clipBot, mx, my,
				v -> s.apFleeHp = v,
				v -> sendIntAction("ap_set_flee", v));

		y = drawToggleCard(ctx, x, y, w, "Fight Mobs",
				s.apFight, clipTop, clipBot, mx, my, () -> sendAction("ap_toggle_fight", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Auto Eat",
				s.apEat, clipTop, clipBot, mx, my, () -> sendAction("ap_toggle_eat", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Place Torches",
				s.apTorch, clipTop, clipBot, mx, my, () -> sendAction("ap_toggle_torch", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Auto Craft",
				s.apCraft, clipTop, clipBot, mx, my, () -> sendAction("ap_toggle_craft", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Trash Junk",
				s.apTrash, clipTop, clipBot, mx, my, () -> sendAction("ap_toggle_trash", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Use Backpack",
				s.apBackpack, clipTop, clipBot, mx, my, () -> sendAction("ap_toggle_backpack", new JsonObject()));
		return y;
	}
}
