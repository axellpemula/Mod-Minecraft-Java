package com.axell.voidclient.client.gui.dashboard;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.gui.*;
import com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.NamedEntry;
import com.google.gson.JsonObject;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/** Dashboard tab #12: Teleport. */
final class TeleportTab extends DashboardTab {
	TeleportTab(VoidDashboardScreen dash) {
		super(dash);
	}

	private static final List<NamedEntry> BIOMES = List.of(
			new NamedEntry("minecraft:cherry_grove", "Cherry Grove"),
			new NamedEntry("minecraft:mushroom_fields", "Mushroom Fields"),
			new NamedEntry("minecraft:deep_dark", "Deep Dark"),
			new NamedEntry("minecraft:lush_caves", "Lush Caves"),
			new NamedEntry("minecraft:dripstone_caves", "Dripstone Caves"),
			new NamedEntry("minecraft:meadow", "Meadow"),
			new NamedEntry("minecraft:plains", "Plains"),
			new NamedEntry("minecraft:sunflower_plains", "Sunflower Plains"),
			new NamedEntry("minecraft:flower_forest", "Flower Forest"),
			new NamedEntry("minecraft:dark_forest", "Dark Forest"),
			new NamedEntry("minecraft:jungle", "Jungle"),
			new NamedEntry("minecraft:bamboo_jungle", "Bamboo Jungle"),
			new NamedEntry("minecraft:mangrove_swamp", "Mangrove Swamp"),
			new NamedEntry("minecraft:swamp", "Swamp"),
			new NamedEntry("minecraft:desert", "Desert"),
			new NamedEntry("minecraft:badlands", "Badlands"),
			new NamedEntry("minecraft:ice_spikes", "Ice Spikes"),
			new NamedEntry("minecraft:jagged_peaks", "Jagged Peaks"),
			new NamedEntry("minecraft:warm_ocean", "Warm Ocean"),
			new NamedEntry("minecraft:crimson_forest", "Crimson Forest"),
			new NamedEntry("minecraft:warped_forest", "Warped Forest"),
			new NamedEntry("minecraft:soul_sand_valley", "Soul Sand Valley"),
			new NamedEntry("minecraft:basalt_deltas", "Basalt Deltas"),
			new NamedEntry("minecraft:end_highlands", "End Highlands")
	);

	private static final List<NamedEntry> STRUCTURES = List.of(
			new NamedEntry("minecraft:trial_chambers", "Trial Chambers"),
			new NamedEntry("minecraft:ancient_city", "Ancient City"),
			new NamedEntry("minecraft:stronghold", "Stronghold"),
			new NamedEntry("minecraft:mansion", "Woodland Mansion"),
			new NamedEntry("minecraft:monument", "Ocean Monument"),
			new NamedEntry("minecraft:village_plains", "Plains Village"),
			new NamedEntry("minecraft:village_desert", "Desert Village"),
			new NamedEntry("minecraft:village_taiga", "Taiga Village"),
			new NamedEntry("minecraft:pillager_outpost", "Pillager Outpost"),
			new NamedEntry("minecraft:desert_pyramid", "Desert Pyramid"),
			new NamedEntry("minecraft:jungle_pyramid", "Jungle Temple"),
			new NamedEntry("minecraft:igloo", "Igloo"),
			new NamedEntry("minecraft:swamp_hut", "Witch Hut"),
			new NamedEntry("minecraft:trail_ruins", "Trail Ruins"),
			new NamedEntry("minecraft:shipwreck", "Shipwreck"),
			new NamedEntry("minecraft:buried_treasure", "Buried Treasure"),
			new NamedEntry("minecraft:fortress", "Nether Fortress"),
			new NamedEntry("minecraft:bastion_remnant", "Bastion Remnant"),
			new NamedEntry("minecraft:end_city", "End City")
	);

	// ==================== TAB 9: TELEPORT & LOCATOR ====================
	@Override
	int render(GuiGraphics ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		y = drawBackLocationCard(ctx, s, x, y, w, clipTop, clipBot, mx, my);

		String[] subLabels = {"Biomes", "Structures", "Players", "Coords"};
		int quarter = (w - 9) / 4;
		for (int i = 0; i < 4; i++) {
			final int sub = i;
			int bx = x + i * (quarter + 3);
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, bx, y, quarter, 17);
			CrimsonTheme.drawSubtleButton(ctx, textRenderer, bx, y, quarter, 17, subLabels[i], s.teleportSubTab == i, hov);
			addClippedClick(bx, y, quarter, 17, clipTop, clipBot, () -> {
				s.teleportSubTab = sub;
				dash.contentScroll = 0;
				dash.configureInputForActiveTab();
			});
		}
		y += 22;

		String q = dash.searchQuery == null ? "" : dash.searchQuery.trim().toLowerCase(Locale.ROOT);
		if (s.teleportSubTab == 0 || s.teleportSubTab == 1) {
			y = drawToggleCard(ctx, x, y, w, "Auto Teleport",
					s.locatorAutoTp, clipTop, clipBot, mx, my, () -> s.locatorAutoTp = !s.locatorAutoTp);

			List<NamedEntry> list = (s.teleportSubTab == 0) ? BIOMES : STRUCTURES;
			String act = (s.teleportSubTab == 0) ? "tp_biome" : "tp_structure";
			int half = (w - 6) / 2;
			List<NamedEntry> filtered = new ArrayList<>();
			for (NamedEntry e : list) {
				if (q.isEmpty() || e.label().toLowerCase(Locale.ROOT).contains(q) || e.id().contains(q)) {
					filtered.add(e);
				}
			}
			for (int i = 0; i < filtered.size(); i += 2) {
				for (int col = 0; col < 2 && (i + col) < filtered.size(); col++) {
					NamedEntry entry = filtered.get(i + col);
					int cx = x + col * (half + 6);
					drawActionBtn(ctx, cx, y, half, 19, trimToWidth(entry.label(), half - 8), 0xFF281620, clipTop, clipBot, mx, my, () -> {
						JsonObject o = new JsonObject();
						o.addProperty("id", entry.id());
						o.addProperty("autoTp", s.locatorAutoTp);
						sendAction(act, o);
					});
				}
				y += 22;
			}
		} else if (s.teleportSubTab == 2) {
			CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "PLAYERS · " + s.onlinePlayers.size());
			y += 16;
			for (String pName : s.onlinePlayers) {
				if (!q.isEmpty() && !pName.toLowerCase(Locale.ROOT).contains(q)) continue;
				boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, 20);
				CrimsonTheme.drawCard(ctx, x, y, w, 20, hov, CrimsonTheme.CYAN);
				ctx.drawString(textRenderer, pName, x + 8, y + 6, CrimsonTheme.TEXT_PRIMARY);
				drawActionBtn(ctx, x + w - 58, y + 2, 54, 16, "Teleport", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
					JsonObject o = new JsonObject();
					o.addProperty("target", pName);
					sendAction("tp_player", o);
				});
				y += 23;
			}
		} else {
			CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "DIMENSION");
			y += 16;
			String[][] dims = {
					{"minecraft:overworld", "Overworld"},
					{"minecraft:the_nether", "The Nether"},
					{"minecraft:the_end", "The End"}
			};
			int third = (w - 8) / 3;
			for (int i = 0; i < dims.length; i++) {
				String dId = dims[i][0];
				int dx = x + i * (third + 4);
				boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, dx, y, third, 18);
				CrimsonTheme.drawSubtleButton(ctx, textRenderer, dx, y, third, 18, dims[i][1], dId.equals(s.selectedCoordDim), hov);
				addClippedClick(dx, y, third, 18, clipTop, clipBot, () -> s.selectedCoordDim = dId);
			}
			y += 24;
			drawActionBtn(ctx, x, y, w, 22, "Teleport to X Y Z", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
				String[] parts = dash.primaryInput.getValue().trim().split("[\\s,]+");
				if (parts.length < 3) {
					s.toastText = "Enter X Y Z coordinates.";
					s.toastOk = false;
					s.toastExpireMs = System.currentTimeMillis() + 2800L;
					return;
				}
				try {
					JsonObject o = new JsonObject();
					o.addProperty("dimension", s.selectedCoordDim);
					o.addProperty("x", Double.parseDouble(parts[0]));
					o.addProperty("y", Double.parseDouble(parts[1]));
					o.addProperty("z", Double.parseDouble(parts[2]));
					sendAction("tp_coords", o);
				} catch (NumberFormatException e) {
					s.toastText = "Invalid coordinates!";
					s.toastOk = false;
					s.toastExpireMs = System.currentTimeMillis() + 2600L;
				}
			});
			y += 26;
		}
		return y;
	}
}
