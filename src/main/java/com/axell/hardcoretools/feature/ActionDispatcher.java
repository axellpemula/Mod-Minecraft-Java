package com.axell.hardcoretools.feature;

import java.util.List;
import java.util.Locale;

import com.axell.hardcoretools.mixin.LevelInfoAccessor;
import com.axell.hardcoretools.mixin.LevelPropertiesAccessor;
import com.axell.hardcoretools.network.HardcoreNetworking;
import com.axell.hardcoretools.state.HardcoreStateManager;
import com.axell.hardcoretools.state.PlayerProfile;
import com.axell.hardcoretools.state.WaypointEntry;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

import net.minecraft.command.permission.LeveledPermissionPredicate;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.SaveProperties;
import net.minecraft.world.level.LevelInfo;
import net.minecraft.world.level.LevelProperties;
import net.minecraft.world.rule.GameRules;

public final class ActionDispatcher {
	private static final Gson GSON = new Gson();

	private ActionDispatcher() {
	}

	public static void handle(ServerPlayerEntity player, String action, String payloadJson) {
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null) {
			return;
		}

		JsonObject obj;
		try {
			obj = (payloadJson == null || payloadJson.isBlank()) ? new JsonObject() : GSON.fromJson(payloadJson, JsonObject.class);
			if (obj == null) obj = new JsonObject();
		} catch (Exception e) {
			obj = new JsonObject();
		}

		// Inventory Head Pop-out Sub-Slot interactions are always allowed for legitimately held/equipped Wheels
		if ("wheel_slot_click".equals(action)) {
			AdaptationFeature.handleHeadSubSlotClick(player, getInt(obj, "button", 0), getBool(obj, "shift", false));
			return;
		}
		if ("wheel_shift_equip".equals(action)) {
			AdaptationFeature.handleShiftEquipFromSlot(player, getInt(obj, "slot", -1));
			return;
		}

		if (!HardcoreStateManager.canUseTools(player)) {
			HardcoreNetworking.sendSyncState(player, "Permission denied on this server.", false);
			return;
		}

		HardcoreStateManager.WorldData worldData = HardcoreStateManager.get(server);
		PlayerProfile profile = HardcoreStateManager.getProfile(player);
		String toast = "";
		boolean ok = true;

		switch (action) {
			case "refresh" -> toast = "";
			case "set_ui_theme" -> {
				profile.uiTheme = getInt(obj, "value", profile.uiTheme);
				profile.sanitize();
				HardcoreStateManager.save(server);
				toast = "";
			}
			case "radial_toggle_harvest" -> {
				boolean turnOn = !(profile.veinMiner && profile.treeCapitator);
				profile.veinMiner = turnOn;
				profile.treeCapitator = turnOn;
				HardcoreStateManager.save(server);
				toast = "⛏ Vein Miner & Tree Capitator: " + (turnOn ? "ON" : "OFF");
			}

			// 1. Protection
			case "toggle_immortal" -> {
				profile.immortal = !profile.immortal;
				if (profile.immortal) {
					player.setHealth(player.getMaxHealth());
					player.getHungerManager().setFoodLevel(20);
					player.getHungerManager().setSaturationLevel(20.0F);
					ProtectionHandler.clearHarmfulEffects(player);
				}
				HardcoreStateManager.save(server);
				toast = "Immortal Mode: " + (profile.immortal ? "ON" : "OFF");
			}
			case "toggle_fullbright" -> {
				if (obj.has("value") && !obj.get("value").isJsonNull()) {
					profile.fullbright = obj.get("value").getAsBoolean();
				} else {
					profile.fullbright = !profile.fullbright;
				}
				HardcoreStateManager.save(server);
				toast = "Fullbright: " + (profile.fullbright ? "ON" : "OFF");
			}
			case "toggle_autototem" -> {
				profile.autoTotem = !profile.autoTotem;
				if (profile.autoTotem && profile.autoTotemOffhand) {
					ProtectionHandler.refillOffhandTotem(player);
				}
				HardcoreStateManager.save(server);
				toast = "Auto-Totem: " + (profile.autoTotem ? "ON" : "OFF");
			}
			case "toggle_autototem_offhand" -> {
				profile.autoTotemOffhand = !profile.autoTotemOffhand;
				HardcoreStateManager.save(server);
				toast = "Offhand Auto-Refill: " + (profile.autoTotemOffhand ? "ON" : "OFF");
			}
			case "toggle_panic_saver" -> {
				profile.panicSaver = !profile.panicSaver;
				HardcoreStateManager.save(server);
				toast = "Panic Low-HP Saver: " + (profile.panicSaver ? "ON" : "OFF");
			}
			case "set_panic_hp" -> {
				profile.panicHpThreshold = getInt(obj, "value", profile.panicHpThreshold);
				profile.sanitize();
				HardcoreStateManager.save(server);
				toast = "Panic Threshold: " + (profile.panicHpThreshold / 2.0F) + " Hearts";
			}
			case "toggle_rbd" -> {
				profile.returnByDeath = !profile.returnByDeath;
				if (profile.returnByDeath) {
					ReturnByDeathFeature.captureImmediateBaseline(player);
				}
				HardcoreStateManager.save(server);
				toast = "⏪ Return by Death: " + (profile.returnByDeath ? ("ON (-" + profile.returnByDeathSeconds + "s)") : "OFF");
			}
			case "set_rbd_seconds" -> {
				profile.returnByDeathSeconds = getInt(obj, "value", profile.returnByDeathSeconds);
				profile.sanitize();
				HardcoreStateManager.save(server);
				toast = "Rewind Window: " + profile.returnByDeathSeconds + "s";
			}
			case "set_rbd_cooldown" -> {
				profile.returnByDeathCooldown = getInt(obj, "value", profile.returnByDeathCooldown);
				profile.sanitize();
				if (profile.returnByDeathCooldown == 0) {
					profile.returnByDeathReadyTick = 0L;
				}
				HardcoreStateManager.save(server);
				toast = profile.returnByDeathCooldown == 0
						? "Rewind Cooldown: None (Always Ready)"
						: ("Rewind Cooldown: " + profile.returnByDeathCooldown + "s");
			}
			case "toggle_timestop_enabled" -> {
				profile.timeStopEnabled = !profile.timeStopEnabled;
				HardcoreStateManager.save(server);
				if (!profile.timeStopEnabled && TimeStopFeature.isTimeStopped(server)) {
					TimeStopFeature.resumeTimeStop(server, player, true);
				}
				toast = "⏸ Time Stop: " + (profile.timeStopEnabled ? "ON (Use Keybind in-game)" : "OFF");
			}
			case "trigger_timestop" -> {
				TimeStopFeature.toggleTimeStopFromKeybind(player);
				return;
			}
			case "radial_timestop" -> {
				if (!profile.timeStopEnabled) {
					profile.timeStopEnabled = true;
					HardcoreStateManager.save(server);
				}
				TimeStopFeature.toggleTimeStopFromKeybind(player);
				return;
			}

			// 2. Vein Miner & Tree Capitator
			case "toggle_vein" -> {
				profile.veinMiner = !profile.veinMiner;
				HardcoreStateManager.save(server);
				toast = "Vein Miner: " + (profile.veinMiner ? "ON" : "OFF");
			}
			case "toggle_tree" -> {
				profile.treeCapitator = !profile.treeCapitator;
				HardcoreStateManager.save(server);
				toast = "Tree Capitator: " + (profile.treeCapitator ? "ON" : "OFF");
			}
			case "toggle_autocollect" -> {
				profile.veinAutoCollect = !profile.veinAutoCollect;
				HardcoreStateManager.save(server);
				toast = "Auto-Collect Drops: " + (profile.veinAutoCollect ? "ON" : "OFF");
			}
			case "toggle_instant_smelt", "toggle_autosmelt" -> {
				boolean next = !HardcoreStateManager.isInstantSmeltEnabled(server);
				worldData.instantSmelt = next;
				HardcoreStateManager.save(server);
				broadcastWorldHardcoreSync(server);
				toast = "Instant Smelt: " + (next ? "ON" : "OFF");
			}
			case "toggle_leafdecay" -> {
				profile.fastLeafDecay = !profile.fastLeafDecay;
				HardcoreStateManager.save(server);
				toast = "Fast Leaf Decay: " + (profile.fastLeafDecay ? "ON" : "OFF");
			}
			case "set_vein_max" -> {
				profile.veinMaxBlocks = getInt(obj, "value", profile.veinMaxBlocks);
				profile.sanitize();
				HardcoreStateManager.save(server);
				toast = "Max Chain Blocks: " + profile.veinMaxBlocks;
			}

			// 3. Sneak Grow
			case "toggle_sneakgrow" -> {
				profile.sneakGrow = !profile.sneakGrow;
				HardcoreStateManager.save(server);
				toast = "Sneak Grow: " + (profile.sneakGrow ? "ON" : "OFF");
			}
			case "toggle_sneak_instant" -> {
				profile.sneakGrowInstant = !profile.sneakGrowInstant;
				HardcoreStateManager.save(server);
				toast = "Sneak Grow Mode: " + (profile.sneakGrowInstant ? "Instant Mature" : "Stage-by-Stage");
			}
			case "toggle_sneak_particles" -> {
				profile.sneakGrowParticles = !profile.sneakGrowParticles;
				HardcoreStateManager.save(server);
				toast = "Grow Particles: " + (profile.sneakGrowParticles ? "ON" : "OFF");
			}
			case "set_sneak_radius" -> {
				profile.sneakGrowRadius = getInt(obj, "value", profile.sneakGrowRadius);
				profile.sanitize();
				HardcoreStateManager.save(server);
				toast = "Sneak Grow Radius: " + profile.sneakGrowRadius + " blocks";
			}
			case "set_sneak_speed" -> {
				profile.sneakGrowSpeed = getInt(obj, "value", profile.sneakGrowSpeed);
				profile.sanitize();
				HardcoreStateManager.save(server);
				toast = "Sneak Grow Speed: " + profile.sneakGrowSpeed;
			}

			// 4. Ore Plus+
			case "toggle_oreplus" -> {
				worldData.orePlusEnabled = !worldData.orePlusEnabled;
				HardcoreStateManager.save(server);
				toast = "Ore Plus+ Boost: " + (worldData.orePlusEnabled ? "ON" : "OFF");
			}
			case "set_ore_multiplier" -> {
				worldData.orePlusMultiplier = getInt(obj, "value", worldData.orePlusMultiplier);
				worldData.sanitize();
				HardcoreStateManager.save(server);
				toast = "Ore Plus+ Multiplier: x" + worldData.orePlusMultiplier;
			}
			case "toggle_single_ore" -> {
				String oreKey = getStr(obj, "ore", "");
				if (HardcoreStateManager.ALL_ORE_KEYS.contains(oreKey)) {
					boolean cur = Boolean.TRUE.equals(worldData.oreToggles.getOrDefault(oreKey, true));
					worldData.oreToggles.put(oreKey, !cur);
					HardcoreStateManager.save(server);
					toast = oreKey.toUpperCase() + ": " + (!cur ? "ON" : "OFF");
				}
			}
			case "set_all_ores" -> {
				boolean enable = getBool(obj, "enable", true);
				for (String k : HardcoreStateManager.ALL_ORE_KEYS) {
					worldData.oreToggles.put(k, enable);
				}
				HardcoreStateManager.save(server);
				toast = enable ? "All 12 Ores Enabled" : "All 12 Ores Disabled";
			}

			// 5. Weapon Studio & Enchantments
			case "toggle_weapon_studio" -> {
				worldData.weaponStudioEnabled = !worldData.weaponStudioEnabled;
				HardcoreStateManager.save(server);
				WeaponDamageFeature.syncAllOnlineInventories(server);
				toast = "⚔ Live Weapon Damage: " + (worldData.weaponStudioEnabled ? "ENABLED" : "PAUSED (Vanilla)");
			}
			case "set_global_weapon_mult" -> {
				double mult = Math.max(0.0, Math.min(10000.0, Math.round(getDouble(obj, "value", 1.0) * 100.0) / 100.0));
				worldData.globalWeaponMultiplier = mult;
				HardcoreStateManager.save(server);
				toast = String.format(Locale.US, "⚔ Global Weapon Multiplier: %.2fx", mult);
			}
			case "select_weapon_slot" -> {
				profile.selectedWeaponSlot = getInt(obj, "slot", -1);
				toast = "";
			}
			case "apply_bag_weapon" -> {
				int slot = getInt(obj, "slot", profile.selectedWeaponSlot);
				double dmg = WeaponDamageFeature.clampDamage(getDouble(obj, "damage", 7.0));
				double spd = WeaponDamageFeature.clampSpeed(getDouble(obj, "speed", 1.6));
				ItemStack target = EnchantFeature.getStackAtSlot(player, slot);
				if (target.isEmpty()) {
					toast = "No item found in selected slot!";
					ok = false;
				} else {
					String itemName = target.getName().getString();
					WeaponDamageFeature.applyCustomStatsToSlot(player, slot, dmg, spd);
					toast = String.format(Locale.US, "⚔ Forged %s → %s DMG · %s SPD",
							itemName, formatStat(dmg), formatStat(spd));
				}
			}
			case "reset_bag_weapon" -> {
				int slot = getInt(obj, "slot", profile.selectedWeaponSlot);
				ItemStack target = EnchantFeature.getStackAtSlot(player, slot);
				if (target.isEmpty()) {
					toast = "No item found in selected slot!";
					ok = false;
				} else {
					String itemName = target.getName().getString();
					WeaponDamageFeature.resetSlotWeaponToDefault(player, slot);
					toast = "↺ Reset " + itemName + " to default stats";
				}
			}
			case "set_catalog_weapon" -> {
				String itemId = getStr(obj, "id", "");
				Identifier parsed = Identifier.tryParse(itemId);
				if (parsed == null || !Registries.ITEM.containsId(parsed)) {
					toast = "Unknown weapon ID: " + itemId;
					ok = false;
				} else {
					Double dmg = (obj.has("damage") && !obj.get("damage").isJsonNull())
							? WeaponDamageFeature.clampDamage(getDouble(obj, "damage", 7.0))
							: null;
					Double spd = (obj.has("speed") && !obj.get("speed").isJsonNull())
							? WeaponDamageFeature.clampSpeed(getDouble(obj, "speed", 1.6))
							: null;
					WeaponDamageFeature.setCatalogWeaponOverride(server, parsed.toString(), dmg, spd);
					String itemName = Registries.ITEM.get(parsed).getName().getString();
					toast = dmg != null
							? ("⚔ Live " + itemName + " Damage → " + formatStat(dmg))
							: ("⚔ Updated " + itemName);
				}
			}
			case "reset_catalog_weapon" -> {
				String itemId = getStr(obj, "id", "");
				Identifier parsed = Identifier.tryParse(itemId);
				if (parsed != null && Registries.ITEM.containsId(parsed)) {
					WeaponDamageFeature.resetCatalogWeaponOverride(server, parsed.toString());
					String itemName = Registries.ITEM.get(parsed).getName().getString();
					toast = "↺ Reset " + itemName + " to Vanilla Damage";
				} else {
					WeaponDamageFeature.resetCatalogWeaponOverride(server, itemId);
					toast = "↺ Reset weapon to Vanilla Damage";
				}
			}
			case "reset_all_catalog_weapons" -> {
				WeaponDamageFeature.resetAllCatalogOverrides(server);
				player.getEntityWorld().playSound(null, player.getBlockPos(),
						SoundEvents.BLOCK_GRINDSTONE_USE, SoundCategory.PLAYERS, 0.85F, 1.0F);
				toast = "↺ All Weapon Overrides & Multiplier Reset to Vanilla";
			}

			// Combat Aim (Aimbot, Silent Aim, FOV Circle, Visibility & Mob Exclusion Filter)
			case "silent_melee_hit" -> {
				CombatAimFeature.executeSilentMeleeStrike(player, getInt(obj, "targetId", -1));
				return;
			}
			case "toggle_aimbot" -> {
				profile.aimbotEnabled = !profile.aimbotEnabled;
				HardcoreStateManager.save(server);
				toast = "🎯 Aimbot (Camera Lock): " + (profile.aimbotEnabled ? "ON" : "OFF");
			}
			case "toggle_aim_silent" -> {
				profile.aimSilentEnabled = !profile.aimSilentEnabled;
				HardcoreStateManager.save(server);
				toast = "🎯 Aim Silent (FOV Hit): " + (profile.aimSilentEnabled ? "ON" : "OFF");
			}
			case "toggle_aim_fov_circle" -> {
				profile.aimShowFovCircle = !profile.aimShowFovCircle;
				HardcoreStateManager.save(server);
				toast = "🎯 HUD FOV Circle: " + (profile.aimShowFovCircle ? "SHOWN" : "HIDDEN");
			}
			case "toggle_aim_visible" -> {
				profile.aimVisibleOnly = !profile.aimVisibleOnly;
				HardcoreStateManager.save(server);
				toast = "👁 Visible Target Only: " + (profile.aimVisibleOnly ? "ON (Line-of-Sight)" : "OFF (Ignore Walls)");
			}
			case "toggle_aim_weapon_only" -> {
				profile.aimWeaponOnly = !profile.aimWeaponOnly;
				HardcoreStateManager.save(server);
				toast = "⚔ Hold Weapon Only: " + (profile.aimWeaponOnly ? "ON" : "OFF");
			}
			case "set_aim_fov" -> {
				profile.aimFovDegrees = getInt(obj, "value", profile.aimFovDegrees);
				profile.sanitize();
				HardcoreStateManager.save(server);
				toast = "🎯 FOV Circle Radius: " + profile.aimFovDegrees + "°";
			}
			case "set_aim_speed" -> {
				profile.aimSmoothSpeed = getInt(obj, "value", profile.aimSmoothSpeed);
				profile.sanitize();
				HardcoreStateManager.save(server);
				toast = "🎯 Aimbot Lock Speed: " + profile.aimSmoothSpeed + "%";
			}
			case "set_aim_reach" -> {
				profile.aimMaxReach = getInt(obj, "value", profile.aimMaxReach);
				profile.sanitize();
				HardcoreStateManager.save(server);
				toast = "🎯 Melee Aim Reach: " + profile.aimMaxReach + " blocks";
			}
			case "toggle_aim_protect" -> {
				String key = getStr(obj, "key", "");
				switch (key) {
					case "pets" -> {
						profile.aimProtectPets = !profile.aimProtectPets;
						toast = "🛡 Protect Pets & Tamed: " + (profile.aimProtectPets ? "ON" : "OFF");
					}
					case "villagers" -> {
						profile.aimProtectVillagers = !profile.aimProtectVillagers;
						toast = "🛡 Protect Villagers & Golems: " + (profile.aimProtectVillagers ? "ON" : "OFF");
					}
					case "passive" -> {
						profile.aimProtectPassive = !profile.aimProtectPassive;
						toast = "🛡 Protect Passive Animals: " + (profile.aimProtectPassive ? "ON" : "OFF");
					}
					case "neutral" -> {
						profile.aimProtectNeutral = !profile.aimProtectNeutral;
						toast = "🛡 Protect Unprovoked Neutral: " + (profile.aimProtectNeutral ? "ON" : "OFF");
					}
					case "named" -> {
						profile.aimProtectNamed = !profile.aimProtectNamed;
						toast = "🛡 Protect Named Mobs: " + (profile.aimProtectNamed ? "ON" : "OFF");
					}
					case "players" -> {
						profile.aimProtectPlayers = !profile.aimProtectPlayers;
						toast = "🛡 Protect Players: " + (profile.aimProtectPlayers ? "ON" : "OFF");
					}
				}
				HardcoreStateManager.save(server);
			}
			case "toggle_aim_mob_exclude" -> {
				String mobId = getStr(obj, "id", "").trim();
				Identifier parsed = Identifier.tryParse(mobId);
				if (parsed != null && Registries.ENTITY_TYPE.containsId(parsed)) {
					String norm = parsed.toString();
					String mobName = Registries.ENTITY_TYPE.get(parsed).getName().getString();
					if (profile.aimExcludedMobs.contains(norm)) {
						profile.aimExcludedMobs.remove(norm);
						toast = "⚔ Allowed Target: " + mobName;
					} else {
						profile.aimExcludedMobs.add(norm);
						toast = "🛡 Protected (Jangan Kena): " + mobName;
					}
					HardcoreStateManager.save(server);
				}
			}
			case "clear_aim_mob_excludes" -> {
				profile.aimExcludedMobs.clear();
				HardcoreStateManager.save(server);
				toast = "↺ Custom Mob Exclusion List Cleared";
			}

			case "select_enchant_slot" -> {
				profile.selectedEnchantSlot = getInt(obj, "slot", -1);
				toast = "";
			}
			case "toggle_bypass_conflicts" -> {
				profile.bypassEnchantConflicts = !profile.bypassEnchantConflicts;
				HardcoreStateManager.save(server);
				toast = "God Stack (Bypass Conflicts): " + (profile.bypassEnchantConflicts ? "ON" : "OFF");
			}
			case "enchant_automax" -> {
				boolean over25 = getBool(obj, "over25", false);
				int slot = getInt(obj, "slot", profile.selectedEnchantSlot);
				int count = EnchantFeature.autoMaxSlotItem(player, slot, over25, profile.bypassEnchantConflicts);
				if (count < 0) {
					toast = "No enchantable item found in equipment or inventory!";
					ok = false;
				} else if (count == 0) {
					toast = "No compatible enchantments for this item.";
					ok = false;
				} else {
					toast = "Applied " + count + " enchantments (" + (over25 ? "Over-Enchant Lv. 25" : "Vanilla Max") + ")!";
				}
			}
			case "enchant_automax_all" -> {
				boolean over25 = getBool(obj, "over25", false);
				int items = EnchantFeature.autoMaxAllGear(player, over25, profile.bypassEnchantConflicts);
				if (items <= 0) {
					toast = "No weapons, tools, or armor found in your inventory!";
					ok = false;
				} else {
					toast = "Auto-Maxed " + items + " gear item(s) (" + (over25 ? "Over-Enchant Lv. 25" : "Vanilla Max") + ")!";
				}
			}
			case "enchant_apply" -> {
				String enchId = getStr(obj, "id", "");
				int level = getInt(obj, "level", 1);
				int slot = getInt(obj, "slot", profile.selectedEnchantSlot);
				ok = EnchantFeature.applySingleEnchant(player, slot, enchId, level, profile.bypassEnchantConflicts);
				toast = ok ? ("Applied " + enchId.replace("minecraft:", "") + " " + EnchantFeature.toRoman(level)) : "Select an item first!";
			}
			case "enchant_remove" -> {
				String enchId = getStr(obj, "id", "");
				int slot = getInt(obj, "slot", profile.selectedEnchantSlot);
				ok = EnchantFeature.removeSingleEnchant(player, slot, enchId);
				toast = ok ? ("Removed " + enchId.replace("minecraft:", "")) : "Could not remove enchantment.";
			}
			case "enchant_clear" -> {
				int slot = getInt(obj, "slot", profile.selectedEnchantSlot);
				ok = EnchantFeature.clearTargetEnchants(player, slot);
				toast = ok ? "Cleared all enchantments on selected item." : "Select an item first!";
			}

			// 6. Enchanted Books
			case "give_book" -> {
				String enchId = getStr(obj, "id", "");
				int level = getInt(obj, "level", 1);
				ok = EnchantFeature.giveEnchantedBook(player, enchId, level);
				toast = ok ? ("Received Enchanted Book: " + enchId.replace("minecraft:", "") + " " + EnchantFeature.toRoman(level)) : "Failed to create Enchanted Book.";
			}

			// 7. Repair Workshop
			case "repair" -> {
				String mode = getStr(obj, "mode", "held");
				int count = performRepair(player, mode);
				if (count <= 0) {
					toast = "No damaged items found for '" + mode + "'.";
					ok = false;
				} else {
					player.getEntityWorld().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BLOCK_ANVIL_USE, SoundCategory.PLAYERS, 0.85F, 1.15F);
					toast = "Repaired " + count + " item(s) to 100% durability!";
				}
			}

			// 7b. Item Upgrader (Gacha Forge)
			case "upgrader_roll" -> {
				int slot = getInt(obj, "slot", 0);
				int amount = getInt(obj, "amount", 1);
				String targetId = getStr(obj, "targetId", "minecraft:netherite_ingot");
				ItemUpgraderFeature.RollOutcome outcome = ItemUpgraderFeature.executeRoll(
						player,
						profile,
						slot,
						amount,
						targetId,
						profile.bypassEnchantConflicts
				);
				if (!outcome.valid()) {
					ok = false;
					toast = outcome.error();
				} else {
					profile.lastUpgradeRollSeq++;
					profile.pendingRollOutcome = outcome;
					// Leave toast blank so the client's 1.45s Roulette Spin reveals the climax without early spoiler!
					toast = "";
				}
			}

			// 7c. Uncrafter & Enchant Book Extractor
			case "uncraft_execute" -> {
				int slot = getInt(obj, "slot", 0);
				int batches = getInt(obj, "batches", 1);
				boolean splitBooks = getBool(obj, "splitBooks", true);
				String summary = UncraftFeature.executeUncraft(player, slot, batches, splitBooks);
				if (summary == null) {
					ok = false;
					toast = "Cannot uncraft that item right now.";
				} else {
					toast = summary;
				}
			}

			// 8. Potion Effects
			case "effect_apply" -> {
				String effectId = getStr(obj, "id", "minecraft:strength");
				int seconds = getInt(obj, "seconds", 300);
				int amplifier = Math.max(0, Math.min(24, getInt(obj, "amplifier", 0)));
				boolean infinite = getBool(obj, "infinite", false);
				Identifier id = Identifier.tryParse(effectId);
				RegistryEntry<StatusEffect> entry = id == null ? null : Registries.STATUS_EFFECT.getEntry(id).orElse(null);
				if (entry == null) {
					ok = false;
					toast = "Unknown effect: " + effectId;
				} else {
					int ticks = infinite ? StatusEffectInstance.INFINITE : Math.max(20, seconds * 20);
					player.addStatusEffect(new StatusEffectInstance(entry, ticks, amplifier, false, true, true));
					player.getEntityWorld().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENTITY_SPLASH_POTION_BREAK, SoundCategory.PLAYERS, 0.8F, 1.2F);
					toast = "Applied " + id.getPath() + " " + EnchantFeature.toRoman(amplifier + 1) + (infinite ? " (∞)" : " (" + seconds + "s)");
				}
			}
			case "effect_clear_negative" -> {
				ProtectionHandler.clearHarmfulEffects(player);
				toast = "Cleared all negative status effects!";
			}
			case "effect_clear_all" -> {
				player.clearStatusEffects();
				toast = "Cleared all active status effects!";
			}

			// 9. XP Manager
			case "xp_action" -> {
				String op = getStr(obj, "op", "add_levels");
				int amount = getInt(obj, "amount", 10);
				switch (op) {
					case "add_levels" -> {
						player.addExperienceLevels(amount);
						toast = (amount >= 0 ? "+" : "") + amount + " XP Levels (Now Lv. " + player.experienceLevel + ")";
					}
					case "set_level" -> {
						int target = Math.max(0, Math.min(10000, amount));
						player.setExperienceLevel(target);
						player.setExperiencePoints(0);
						toast = "Set XP Level to " + target;
					}
					case "reset" -> {
						player.setExperienceLevel(0);
						player.setExperiencePoints(0);
						toast = "Reset XP to Level 0";
					}
				}
				player.getEntityWorld().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.8F, 1.2F);
			}

			// 10. Teleport & Locator
			case "tp_back" -> {
				WaypointEntry target = TeleportFeature.teleportBack(player);
				if (target == null) {
					ok = false;
					toast = "No previous teleport position recorded yet.";
				} else {
					toast = "Returned to " + (int) target.x + ", " + (int) target.y + ", " + (int) target.z + " (" + target.dimension.replace("minecraft:", "") + ")";
				}
			}
			case "tp_player" -> {
				String target = getStr(obj, "target", "");
				String name = TeleportFeature.teleportToPlayer(player, target);
				ok = name != null;
				toast = ok ? ("Teleported to " + name) : "Player not found.";
			}
			case "tp_coords" -> {
				String dim = getStr(obj, "dimension", player.getEntityWorld().getRegistryKey().getValue().toString());
				double x = getDouble(obj, "x", player.getX());
				double y = getDouble(obj, "y", player.getY());
				double z = getDouble(obj, "z", player.getZ());
				ok = TeleportFeature.teleportToCoords(player, dim, x, y, z);
				toast = "Teleported to " + (int) x + ", " + (int) y + ", " + (int) z;
			}
			case "tp_biome" -> {
				String biomeId = getStr(obj, "id", "minecraft:cherry_grove");
				boolean autoTp = getBool(obj, "autoTp", true);
				BlockPos pos = TeleportFeature.locateAndTeleportBiome(player, biomeId, autoTp);
				if (pos == null) {
					ok = false;
					toast = "Biome not found within 6,400 blocks.";
				} else {
					toast = (autoTp ? "Teleported to " : "Located ") + biomeId.replace("minecraft:", "") + " [" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "]";
				}
			}
			case "tp_structure" -> {
				String structId = getStr(obj, "id", "minecraft:ancient_city");
				boolean autoTp = getBool(obj, "autoTp", true);
				BlockPos pos = TeleportFeature.locateAndTeleportStructure(player, structId, autoTp);
				if (pos == null) {
					ok = false;
					toast = "Structure not found nearby.";
				} else {
					toast = (autoTp ? "Teleported to " : "Located ") + structId.replace("minecraft:", "") + " [" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "]";
				}
			}

			// 11. Waypoints
			case "waypoint_create" -> {
				String name = getStr(obj, "name", "");
				int color = getInt(obj, "color", 0xFFDC1E36);
				WaypointEntry wp = TeleportFeature.createWaypoint(player, name, color);
				ok = wp != null;
				toast = ok ? ("Saved Waypoint: " + wp.name) : "Waypoint limit (64) reached!";
			}
			case "waypoint_tp" -> {
				String id = getStr(obj, "id", "");
				ok = TeleportFeature.teleportToWaypoint(player, id);
				toast = ok ? "Teleported to Waypoint!" : "Waypoint not found.";
			}
			case "waypoint_delete" -> {
				String id = getStr(obj, "id", "");
				ok = TeleportFeature.deleteWaypoint(player, id);
				toast = ok ? "Deleted Waypoint." : "Waypoint not found.";
			}
			case "waypoint_toggle_beacons" -> {
				profile.waypointBeacons = !profile.waypointBeacons;
				HardcoreStateManager.save(server);
				toast = "3D Waypoints: " + (profile.waypointBeacons ? "ON" : "OFF");
			}
			case "waypoint_toggle_death_pin" -> {
				profile.autoDeathWaypoint = !profile.autoDeathWaypoint;
				HardcoreStateManager.save(server);
				toast = "Auto Death Pin: " + (profile.autoDeathWaypoint ? "ON" : "OFF");
			}
			case "waypoint_quick_pin" -> {
				WaypointEntry wp = TeleportFeature.createWaypoint(player, "Pin #" + (profile.waypoints.size() + 1), 0xFF38BDF8);
				if (wp == null) {
					ok = false;
					toast = "Maximum 64 waypoints reached.";
				} else {
					toast = "Pinned '" + wp.name + "' (" + (int) wp.x + ", " + (int) wp.y + ", " + (int) wp.z + ")";
				}
			}

			// 12. Quick Console & GameRules
			case "console_gamerule" -> {
				String rule = getStr(obj, "rule", "");
				GameRules gr = server.getOverworld().getGameRules();
				switch (rule) {
					case "keepInventory" -> {
						boolean next = !Boolean.TRUE.equals(gr.getValue(GameRules.KEEP_INVENTORY));
						gr.setValue(GameRules.KEEP_INVENTORY, next, server);
						toast = "keepInventory: " + next;
					}
					case "mobGriefing" -> {
						boolean next = !Boolean.TRUE.equals(gr.getValue(GameRules.DO_MOB_GRIEFING));
						gr.setValue(GameRules.DO_MOB_GRIEFING, next, server);
						toast = "mobGriefing: " + next;
					}
					case "daylightCycle" -> {
						boolean next = !Boolean.TRUE.equals(gr.getValue(GameRules.ADVANCE_TIME));
						gr.setValue(GameRules.ADVANCE_TIME, next, server);
						toast = "advance_time: " + next;
					}
					case "weatherCycle" -> {
						boolean next = !Boolean.TRUE.equals(gr.getValue(GameRules.ADVANCE_WEATHER));
						gr.setValue(GameRules.ADVANCE_WEATHER, next, server);
						toast = "advance_weather: " + next;
					}
					case "immediateRespawn" -> {
						boolean next = !Boolean.TRUE.equals(gr.getValue(GameRules.DO_IMMEDIATE_RESPAWN));
						gr.setValue(GameRules.DO_IMMEDIATE_RESPAWN, next, server);
						toast = "doImmediateRespawn: " + next;
					}
					case "pvp" -> {
						boolean next = !Boolean.TRUE.equals(gr.getValue(GameRules.PVP));
						gr.setValue(GameRules.PVP, next, server);
						toast = "PvP: " + next;
					}
				}
			}
			case "console_quick" -> {
				String cmd = getStr(obj, "cmd", "");
				ServerWorld overworld = server.getOverworld();
				switch (cmd) {
					case "day" -> {
						overworld.setTimeOfDay(1000L);
						toast = "Time set to Day (1000)";
					}
					case "noon" -> {
						overworld.setTimeOfDay(6000L);
						toast = "Time set to Noon (6000)";
					}
					case "night" -> {
						overworld.setTimeOfDay(13000L);
						toast = "Time set to Night (13000)";
					}
					case "midnight" -> {
						overworld.setTimeOfDay(18000L);
						toast = "Time set to Midnight (18000)";
					}
					case "weather_clear" -> {
						overworld.setWeather(12000, 0, false, false);
						toast = "Weather set to Clear";
					}
					case "weather_rain" -> {
						overworld.setWeather(0, 12000, true, false);
						toast = "Weather set to Rain";
					}
					case "weather_thunder" -> {
						overworld.setWeather(0, 12000, true, true);
						toast = "Weather set to Thunder";
					}
					case "heal_feed" -> {
						player.setHealth(player.getMaxHealth());
						player.getHungerManager().setFoodLevel(20);
						player.getHungerManager().setSaturationLevel(20.0F);
						player.setFireTicks(0);
						ProtectionHandler.clearHarmfulEffects(player);
						toast = "Fully Healed & Fed!";
					}
					case "clear_lag" -> {
						int cleared = 0;
						for (ServerWorld w : server.getWorlds()) {
							Box box = new Box(player.getBlockPos()).expand(256);
							List<ItemEntity> drops = w.getEntitiesByClass(ItemEntity.class, box, Entity::isAlive);
							for (ItemEntity item : drops) {
								if (item.getCommandTags().contains(ReturnByDeathFeature.GHOST_DROP_TAG)) continue;
								item.discard();
								cleared++;
							}
						}
						toast = "Cleared " + cleared + " ground item entities!";
					}
				}
			}
			case "set_gamemode" -> {
				String mode = getStr(obj, "mode", "survival");
				String msg = applyGameMode(player, mode);
				if (msg == null) {
					ok = false;
					toast = "Unknown gamemode: " + mode;
				} else {
					toast = msg;
				}
			}
			case "console_run" -> {
				String rawCmd = getStr(obj, "command", "").trim();
				if (rawCmd.isEmpty()) {
					ok = false;
					toast = "Enter a command first.";
				} else {
					String normalized = (rawCmd.startsWith("/") ? rawCmd.substring(1) : rawCmd).trim().toLowerCase(Locale.ROOT);
					if (normalized.equals("gamemode hardcore")) {
						toast = applyGameMode(player, "hardcore");
					} else {
						ServerCommandSource elevated = player.getCommandSource().withPermissions(LeveledPermissionPredicate.OWNERS);
						String cleanCmd = rawCmd.startsWith("/") ? rawCmd.substring(1) : rawCmd;
						server.getCommandManager().parseAndExecute(elevated, cleanCmd);
						toast = "Executed: " + (rawCmd.startsWith("/") ? rawCmd : "/" + rawCmd);
					}
				}
			}

			// Wheel of Adaptation & Head Sub-Slot Controls
			case "wheel_toggle_equip" -> toast = AdaptationFeature.toggleEquipFromDashboard(player);
			case "wheel_claim_item" -> toast = AdaptationFeature.claimWheelItem(player);
			case "wheel_set_mode" -> {
				int prevMode = profile.adaptationMode;
				profile.adaptationMode = getInt(obj, "value", profile.adaptationMode);
				profile.sanitize();
				if (prevMode == AdaptationFeature.MODE_DEFENSE && profile.adaptationMode != AdaptationFeature.MODE_DEFENSE
						&& !player.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.ABSORPTION)
						&& player.getAbsorptionAmount() <= 6.0F) {
					player.setAbsorptionAmount(0.0F);
				}
				profile.totalWheelSteps += 1;
				HardcoreStateManager.save(server);
				AdaptationFeature.broadcastPlayerWheelState(player, AdaptationFeature.ANIM_STEP);
				String modeName = switch (profile.adaptationMode) {
					case AdaptationFeature.MODE_DEFENSE -> "Defense";
					case AdaptationFeature.MODE_ATTACK -> "Attack";
					default -> "Balance";
				};
				toast = "☼ Wheel Mode: " + modeName;
			}
			case "wheel_set_max_slots" -> {
				profile.adaptationMaxSlots = getInt(obj, "value", profile.adaptationMaxSlots);
				profile.sanitize();
				HardcoreStateManager.save(server);
				toast = "☼ Max Adaptation Slots: " + profile.adaptationMaxSlots;
			}
			case "wheel_toggle_keep_death" -> {
				profile.wheelKeepOnDeath = !profile.wheelKeepOnDeath;
				HardcoreStateManager.save(server);
				toast = "☼ Keep Wheel on Death: " + (profile.wheelKeepOnDeath ? "ON" : "OFF");
			}
			case "wheel_toggle_undying" -> {
				profile.wheelUndyingEnabled = !profile.wheelUndyingEnabled;
				HardcoreStateManager.save(server);
				toast = "☼ Divine Undying Spin: " + (profile.wheelUndyingEnabled ? "ON" : "OFF");
			}
			case "wheel_toggle_lock" -> {
				String key = getStr(obj, "key", "");
				boolean atk = getBool(obj, "attack", false);
				if (atk) {
					for (PlayerProfile.AttackAdaptEntry a : profile.attackAdaptations) {
						if (key.equals(a.key)) {
							a.locked = !a.locked;
							toast = (a.locked ? "🔒 Locked: " : "🔓 Unlocked: ") + a.label;
							break;
						}
					}
				} else {
					for (PlayerProfile.AdaptationEntry a : profile.adaptations) {
						if (key.equals(a.key)) {
							a.locked = !a.locked;
							toast = (a.locked ? "🔒 Locked: " : "🔓 Unlocked: ") + a.label;
							break;
						}
					}
				}
				HardcoreStateManager.save(server);
			}
			case "wheel_forget_entry" -> {
				String key = getStr(obj, "key", "");
				boolean atk = getBool(obj, "attack", false);
				if (atk) {
					profile.attackAdaptations.removeIf(a -> key.equals(a.key));
				} else {
					profile.adaptations.removeIf(a -> key.equals(a.key));
				}
				HardcoreStateManager.save(server);
				toast = "☼ Forgot adaptation.";
			}
			case "wheel_clear_unlocked" -> {
				int before = profile.adaptations.size() + profile.attackAdaptations.size();
				profile.adaptations.removeIf(a -> !a.locked);
				profile.attackAdaptations.removeIf(a -> !a.locked);
				int removed = before - (profile.adaptations.size() + profile.attackAdaptations.size());
				HardcoreStateManager.save(server);
				toast = "☼ Cleared " + removed + " unlocked adaptations.";
			}

			// Hunter System Quest ("THE SYSTEM")
			case "system_toggle_master",
				 "system_awaken",
				 "system_toggle_enabled",
				 "system_toggle_penalty",
				 "system_toggle_pin_hud",
				 "system_set_pin_cat",
				 "system_alloc_stat",
				 "system_add_stat",
				 "system_reset_stats",
				 "system_claim_daily",
				 "system_reroll_daily",
				 "system_claim_main",
				 "system_claim_bounty",
				 "system_reroll_bounty",
				 "system_open_box",
				 "system_shop_buy",
				 "system_buy",
				 "system_equip_title",
				 "system_equip_rune",
				 "system_arise_key",
				 "system_toggle_shadows",
				 "system_dismiss_shadow",
				 "system_cast_skill" -> {
				toast = SystemQuestFeature.handleAction(player, profile, action, obj);
				if ("Insufficient System Gold".equals(toast)
						|| (toast != null && (toast.startsWith("System Quest is OFF") || toast.startsWith("Need ")))) {
					ok = false;
				}
			}

			// Void Backpack (5 Pages x 54 Slots = 270 Dimensional Slots)
			case "backpack_open",
				 "backpack_sync",
				 "backpack_withdraw",
				 "backpack_deposit_slot" -> {
				VoidBackpackFeature.handleAction(player, profile, action, obj);
				return;
			}
			case "backpack_toggle_overflow",
				 "backpack_toggle_refill",
				 "backpack_toggle_junk",
				 "backpack_deposit_matching",
				 "backpack_deposit_bag",
				 "backpack_sort",
				 "backpack_sort_bag",
				 "backpack_quick_stack" -> {
				toast = VoidBackpackFeature.handleAction(player, profile, action, obj);
				if (toast != null && (toast.startsWith("No matching") || toast.startsWith("Deposit at least") || toast.endsWith("empty"))) {
					ok = false;
				}
			}

			// Merchant Decree (Villager Trade & Breeding Master)
			case "merchant_toggle_restock_aura",
				 "merchant_toggle_discount_aura",
				 "merchant_reroll",
				 "merchant_restock",
				 "merchant_discount",
				 "merchant_max_level",
				 "merchant_set_profession",
				 "merchant_snipe_book",
				 "merchant_village_restock",
				 "merchant_village_discount",
				 "merchant_village_max_level",
				 "merchant_village_breed",
				 "merchant_village_grow_babies" -> {
				toast = MerchantFeature.handleAction(player, profile, action, obj);
				if (toast != null && (toast.startsWith("No ") || toast.startsWith("Cannot ")
						|| toast.startsWith("Need ") || toast.startsWith("Open ")
						|| toast.startsWith("Unknown ") || toast.startsWith("Invalid "))) {
					ok = false;
				}
			}

			// House Builder (Builder Wand, Blueprint Scanner & Studio)
			case "builder_open_screen",
				 "scanner_open_screen" -> {
				HouseBuilderFeature.handleAction(player, profile, action, obj);
				return;
			}
			case "builder_claim_wand",
				 "builder_claim_scanner",
				 "builder_select_structure",
				 "builder_toggle_source",
				 "builder_set_source",
				 "builder_toggle_foundation",
				 "builder_toggle_pull_containers",
				 "builder_set_speed",
				 "builder_toggle_particles",
				 "builder_toggle_clear_air",
				 "builder_snap_here",
				 "builder_rotate",
				 "builder_nudge",
				 "builder_clear_preview",
				 "builder_confirm_build",
				 "builder_cancel_build",
				 "builder_undo",
				 "scanner_set_pos1_here",
				 "scanner_set_pos2_here",
				 "scanner_set_entrance_here",
				 "scanner_clear",
				 "scanner_save_blueprint",
				 "scanner_delete_blueprint" -> {
				toast = HouseBuilderFeature.handleAction(player, profile, action, obj);
				if (toast != null && (toast.startsWith("Need ") || toast.startsWith("No ") || toast.startsWith("Only ")
						|| toast.startsWith("Cancel ") || toast.contains("already in progress"))) {
					ok = false;
				}
			}
		}

		// Any Dashboard mutation re-arms one-shot sanitize so the next getProfile()
		// re-validates clamped fields exactly once (see PlayerProfile.needsSanitize).
		profile.needsSanitize = true;
		HardcoreNetworking.sendSyncState(player, toast, ok);
	}

	public static String applyGameMode(ServerPlayerEntity player, String rawMode) {
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null || rawMode == null) {
			return null;
		}
		String mode = rawMode.trim().toLowerCase(Locale.ROOT);
		LevelInfo info = server.getSaveProperties().getLevelInfo();

		switch (mode) {
			case "creative" -> {
				player.changeGameMode(GameMode.CREATIVE);
				player.getEntityWorld().playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.PLAYERS, 0.8F, 1.25F);
				return "✦ GameMode: Creative";
			}
			case "survival" -> {
				boolean wasHardcore = info.isHardcore();
				setWorldHardcore(server, false);
				server.setDifficultyLocked(false);
				player.changeGameMode(GameMode.SURVIVAL);
				player.getEntityWorld().playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.8F, 1.15F);
				if (wasHardcore) {
					persistWorldProperties(server);
				}
				broadcastWorldHardcoreSync(server);
				return "✦ GameMode: Survival (Standard Hearts)";
			}
			case "hardcore" -> {
				boolean changedWorldFlag = !info.isHardcore();
				setWorldHardcore(server, true);
				server.setDifficulty(Difficulty.HARD, true);
				server.setDifficultyLocked(true);
				player.changeGameMode(GameMode.SURVIVAL);
				player.getEntityWorld().playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 0.85F, 1.15F);
				if (changedWorldFlag) {
					persistWorldProperties(server);
				}
				broadcastWorldHardcoreSync(server);
				return "☠ GameMode: HARDCORE! (Hardcore Hearts Active)";
			}
			case "spectator" -> {
				player.changeGameMode(GameMode.SPECTATOR);
				player.getEntityWorld().playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.7F, 1.35F);
				return "✦ GameMode: Spectator";
			}
			case "adventure" -> {
				player.changeGameMode(GameMode.ADVENTURE);
				player.getEntityWorld().playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.8F, 0.95F);
				return "✦ GameMode: Adventure";
			}
			default -> {
				return null;
			}
		}
	}

	private static void setWorldHardcore(MinecraftServer server, boolean hardcore) {
		SaveProperties saveProperties = server.getSaveProperties();
		LevelInfo realInfo = null;
		if (saveProperties instanceof LevelProperties levelProperties) {
			realInfo = ((LevelPropertiesAccessor) levelProperties).hardcoreTools$getLevelInfo();
		}
		if (realInfo == null) {
			realInfo = saveProperties.getLevelInfo();
		}
		((LevelInfoAccessor) (Object) realInfo).hardcoreTools$setHardcore(hardcore);
	}

	private static void persistWorldProperties(MinecraftServer server) {
		try {
			server.saveAll(false, true, true);
		} catch (Exception ignored) {
		}
	}

	private static void broadcastWorldHardcoreSync(MinecraftServer server) {
		for (ServerPlayerEntity other : server.getPlayerManager().getPlayerList()) {
			HardcoreNetworking.sendSyncState(other, "", true);
		}
	}

	private static int performRepair(ServerPlayerEntity player, String mode) {
		int repaired = 0;
		PlayerInventory inv = player.getInventory();
		switch (mode) {
			case "held" -> {
				ItemStack held = player.getMainHandStack();
				if (!held.isEmpty() && held.isDamaged()) {
					held.setDamage(0);
					repaired++;
				}
			}
			case "armor" -> {
				for (int slot = 36; slot <= PlayerInventory.OFF_HAND_SLOT; slot++) {
					ItemStack s = inv.getStack(slot);
					if (!s.isEmpty() && s.isDamaged()) {
						s.setDamage(0);
						repaired++;
					}
				}
			}
			case "hotbar" -> {
				for (int i = 0; i < 9; i++) {
					ItemStack s = inv.getStack(i);
					if (!s.isEmpty() && s.isDamaged()) {
						s.setDamage(0);
						repaired++;
					}
				}
			}
			case "all" -> {
				for (int slot = 0; slot <= PlayerInventory.OFF_HAND_SLOT; slot++) {
					ItemStack s = inv.getStack(slot);
					if (!s.isEmpty() && s.isDamaged()) {
						s.setDamage(0);
						repaired++;
					}
				}
			}
		}
		return repaired;
	}

	private static String getStr(JsonObject o, String key, String def) {
		return (o.has(key) && !o.get(key).isJsonNull()) ? o.get(key).getAsString() : def;
	}

	private static int getInt(JsonObject o, String key, int def) {
		try {
			return (o.has(key) && !o.get(key).isJsonNull()) ? o.get(key).getAsInt() : def;
		} catch (Exception e) {
			return def;
		}
	}

	private static double getDouble(JsonObject o, String key, double def) {
		try {
			return (o.has(key) && !o.get(key).isJsonNull()) ? o.get(key).getAsDouble() : def;
		} catch (Exception e) {
			return def;
		}
	}

	private static boolean getBool(JsonObject o, String key, boolean def) {
		try {
			return (o.has(key) && !o.get(key).isJsonNull()) ? o.get(key).getAsBoolean() : def;
		} catch (Exception e) {
			return def;
		}
	}

	private static String formatStat(double val) {
		if (Math.abs(val - Math.rint(val)) < 1e-4) {
			return Long.toString(Math.round(val));
		}
		return String.format(Locale.US, "%.2f", val).replaceAll("0+$", "").replaceAll("\\.$", "");
	}
}
