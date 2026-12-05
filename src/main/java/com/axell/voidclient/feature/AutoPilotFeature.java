package com.axell.voidclient.feature;

import com.axell.voidclient.autopilot.AutoPilotOre;
import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.state.PlayerProfile;
import com.axell.voidclient.state.VoidStateManager;
import com.google.gson.JsonObject;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Server side of Auto Pilot: only stores the player's settings. The actual AI runs on the
 * client (it drives the real player inputs), so it behaves exactly like a human playing.
 */
public final class AutoPilotFeature {
	private AutoPilotFeature() {
	}

	public static boolean handles(String action) {
		return action != null && action.startsWith("ap_");
	}

	public static String handleAction(ServerPlayerEntity player, PlayerProfile profile, String action, JsonObject obj) {
		MinecraftServer server = McCompat.server(player);
		String toast = "";
		switch (action) {
			case "ap_toggle" -> {
				profile.autoPilot = !profile.autoPilot;
				toast = "Auto Pilot: " + (profile.autoPilot ? "ON" : "OFF");
			}
			case "ap_stop" -> {
				profile.autoPilot = false;
				String reason = obj.has("reason") ? obj.get("reason").getAsString() : "";
				toast = reason.isBlank() ? "Auto Pilot: OFF" : ("Auto Pilot: " + reason);
			}
			case "ap_cycle_ore" -> {
				AutoPilotOre ore = AutoPilotOre.byKey(obj.has("ore") ? obj.get("ore").getAsString() : "");
				if (ore == null) {
					return "Unknown ore";
				}
				// OFF -> ON -> PRIORITY -> OFF
				if (!ore.in(profile.apOreMask)) {
					profile.apOreMask |= ore.bit();
					profile.apPriorityMask &= ~ore.bit();
					toast = ore.label + ": ON";
				} else if (!ore.in(profile.apPriorityMask)) {
					profile.apPriorityMask |= ore.bit();
					toast = ore.label + ": ★ Priority";
				} else {
					profile.apOreMask &= ~ore.bit();
					profile.apPriorityMask &= ~ore.bit();
					toast = ore.label + ": OFF";
				}
			}
			case "ap_set_radius" -> {
				profile.apRadius = getInt(obj, profile.apRadius);
				toast = "Search Radius: " + clampPreview(profile).apRadius + "m";
			}
			case "ap_set_miny" -> {
				profile.apMinY = getInt(obj, profile.apMinY);
				if (profile.apMaxY < profile.apMinY) profile.apMaxY = profile.apMinY;
				toast = "Min Y: " + clampPreview(profile).apMinY;
			}
			case "ap_set_maxy" -> {
				profile.apMaxY = getInt(obj, profile.apMaxY);
				if (profile.apMinY > profile.apMaxY) profile.apMinY = profile.apMaxY;
				toast = "Max Y: " + clampPreview(profile).apMaxY;
			}
			case "ap_set_target" -> {
				profile.apTarget = getInt(obj, profile.apTarget);
				toast = clampPreview(profile).apTarget == 0 ? "Target: ∞" : ("Target: " + profile.apTarget + " ores");
			}
			case "ap_set_flee" -> {
				profile.apFleeHp = getInt(obj, profile.apFleeHp);
				toast = "Flee at " + clampPreview(profile).apFleeHp + " HP";
			}
			case "ap_toggle_fight" -> {
				profile.apFight = !profile.apFight;
				toast = "Fight Mobs: " + (profile.apFight ? "ON" : "OFF");
			}
			case "ap_toggle_eat" -> {
				profile.apEat = !profile.apEat;
				toast = "Auto Eat: " + (profile.apEat ? "ON" : "OFF");
			}
			case "ap_toggle_torch" -> {
				profile.apTorch = !profile.apTorch;
				toast = "Place Torches: " + (profile.apTorch ? "ON" : "OFF");
			}
			case "ap_toggle_trash" -> {
				profile.apTrash = !profile.apTrash;
				toast = "Trash Junk: " + (profile.apTrash ? "ON" : "OFF");
			}
			case "ap_toggle_craft" -> {
				profile.apCraft = !profile.apCraft;
				toast = "Auto Craft: " + (profile.apCraft ? "ON" : "OFF");
			}
			case "ap_toggle_backpack" -> {
				profile.apBackpack = !profile.apBackpack;
				toast = "Use Backpack: " + (profile.apBackpack ? "ON" : "OFF");
			}
			default -> {
				return "Unknown action";
			}
		}
		profile.sanitize();
		if (server != null) {
			VoidStateManager.save(server);
		}
		return toast;
	}

	private static PlayerProfile clampPreview(PlayerProfile profile) {
		profile.sanitize();
		return profile;
	}

	private static int getInt(JsonObject obj, int fallback) {
		try {
			return obj.has("value") ? obj.get("value").getAsInt() : fallback;
		} catch (Exception e) {
			return fallback;
		}
	}
}
