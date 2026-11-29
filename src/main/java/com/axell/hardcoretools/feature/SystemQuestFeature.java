package com.axell.hardcoretools.feature;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.axell.hardcoretools.HardcoreToolsMod;
import com.axell.hardcoretools.network.HardcoreNetworking;
import com.axell.hardcoretools.state.HardcoreStateManager;
import com.axell.hardcoretools.state.PlayerProfile;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ExperienceDroppingBlock;
import net.minecraft.block.RedstoneOreBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.BlazeEntity;
import net.minecraft.entity.mob.ElderGuardianEntity;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.entity.mob.WardenEntity;
import net.minecraft.entity.mob.WitherSkeletonEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

public final class SystemQuestFeature {
	public static final int MAX_STAT_VALUE = 250;
	public static final int BASE_STAT_VALUE = 10;
	private static final String PENALTY_STALKER_TAG = "hc_system_penalty_stalker";
	private static final TagKey<Block> C_ORES_TAG = TagKey.of(RegistryKeys.BLOCK, Identifier.of("c", "ores"));
	private static final TagKey<Block> FORGE_ORES_TAG = TagKey.of(RegistryKeys.BLOCK, Identifier.of("forge", "ores"));

	// Attribute modifier IDs
	private static final Identifier MOD_STR_ATK = Identifier.of(HardcoreToolsMod.MOD_ID, "system_str_atk");
	private static final Identifier MOD_VIT_HP = Identifier.of(HardcoreToolsMod.MOD_ID, "system_vit_hp");
	private static final Identifier MOD_VIT_ARMOR = Identifier.of(HardcoreToolsMod.MOD_ID, "system_vit_armor");
	private static final Identifier MOD_VIT_TOUGH = Identifier.of(HardcoreToolsMod.MOD_ID, "system_vit_tough");
	private static final Identifier MOD_AGI_SPD = Identifier.of(HardcoreToolsMod.MOD_ID, "system_agi_spd");
	private static final Identifier MOD_AGI_ATK_SPD = Identifier.of(HardcoreToolsMod.MOD_ID, "system_agi_atk_spd");
	private static final Identifier MOD_AGI_MINE = Identifier.of(HardcoreToolsMod.MOD_ID, "system_agi_mine");
	private static final Identifier MOD_LUK_LUCK = Identifier.of(HardcoreToolsMod.MOD_ID, "system_luk_luck");

	// Accent kinds for Hologram Notification Banners
	public static final int ACCENT_CYAN = 0;
	public static final int ACCENT_GOLD = 1;
	public static final int ACCENT_URGENT_RED = 2;
	public static final int ACCENT_EMERALD = 3;
	public static final int ACCENT_MONARCH_VIOLET = 4;

	public static final String[] RANK_CODES = {
			"E-RANK", "D-RANK", "C-RANK", "B-RANK", "A-RANK", "S-RANK", "NATIONAL", "MONARCH"
	};

	public static final String[] RANK_TITLES = {
			"Awakened Novice",
			"Dungeon Raider",
			"Vanguard Striker",
			"Elite Hunter",
			"Guild Master",
			"Apex Transcendent",
			"Ruler's Vessel",
			"Sovereign of the Void"
	};

	public static final int[] RANK_COLORS = {
			0xFF94A3B8, // E: Slate Silver
			0xFF34D399, // D: Emerald
			0xFF38BDF8, // C: Sky Cyan
			0xFF60A5FA, // B: Royal Azure
			0xFFA78BFA, // A: Astral Violet
			0xFFFBBF24, // S: Radiant Gold
			0xFFF472B6, // National: Mythic Rose-Gold
			0xFF00E5FF  // Monarch: Sovereign Electric Cyan
	};

	public record ScenarioDef(
			int chapter,
			String title,
			String lore,
			String objALabel,
			int goalA,
			String objBLabel,
			int goalB,
			long goldReward,
			int expReward,
			int spReward,
			int blessedBoxes,
			int sovereignBoxes
	) {
	}

	public record ShopEntry(
			String id,
			String name,
			String desc,
			String iconItemId,
			int count,
			long price
	) {
	}

	public static final List<ShopEntry> SHOP_ITEMS = List.of(
			new ShopEntry("full_recovery", "Status Recovery", "Instantly restore 100% HP, Hunger & cleanse debuffs", "minecraft:potion", 1, 100L),
			new ShopEntry("stat_elixir", "Elixir of Awakening", "Permanently grants +2 Unspent Stat Points", "minecraft:experience_bottle", 1, 450L),
			new ShopEntry("blessed_box", "Blessed Mystery Box", "Random rare Hunter supply cache or Stat boost", "minecraft:ender_chest", 1, 380L),
			new ShopEntry("sovereign_box", "Sovereign Relic Box", "High-tier gacha: Netherite, Notch Apple, Star or +5 SP", "minecraft:NETHER_STAR".toLowerCase(Locale.ROOT), 1, 1150L),
			new ShopEntry("golden_apples", "Golden Apple ×4", "4× Golden Apples delivered straight to inventory", "minecraft:golden_apple", 4, 240L),
			new ShopEntry("notch_apple", "Enchanted Golden Apple", "1× Forbidden Golden Apple of the Rulers", "minecraft:enchanted_golden_apple", 1, 900L),
			new ShopEntry("totem", "Totem of Undying", "1× Emergency life-saving talisman", "minecraft:totem_of_undying", 1, 700L),
			new ShopEntry("diamonds", "Diamond Cache ×8", "8× Pure Diamonds condensed from Dungeon mana", "minecraft:diamond", 8, 500L),
			new ShopEntry("netherite", "Netherite Ingot", "1× Refined Abyssal Netherite Ingot", "minecraft:netherite_ingot", 1, 1050L),
			new ShopEntry("reroll_daily", "Daily Reset Ticket", "Reset today's Daily Quest so you can earn rewards again", "minecraft:clock", 1, 200L)
	);

	private static final class RuntimeTracker {
		Vec3d lastPos = null;
		String lastDim = "";
		double distanceBuffer = 0.0;
		long lastProgressPacketTick = 0L;
	}

	private static final Map<UUID, RuntimeTracker> TRACKERS = new HashMap<>();

	private SystemQuestFeature() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(SystemQuestFeature::onServerTick);
		ServerLivingEntityEvents.AFTER_DEATH.register(SystemQuestFeature::onLivingEntityDied);
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			PlayerProfile profile = HardcoreStateManager.getProfile(newPlayer);
			applyHunterAttributes(newPlayer, profile);
		});
	}

	public static void onPlayerJoin(MinecraftServer server, ServerPlayerEntity player) {
		PlayerProfile profile = HardcoreStateManager.getProfile(player);
		applyHunterAttributes(player, profile);
		if (!profile.systemAwakened) {
			if (profile.systemAwakenCountdownSecs <= 0) {
				// Unpredictable random delay (18s .. 65s) before the System suddenly manifests on its own!
				profile.systemAwakenCountdownSecs = 18 + player.getEntityWorld().random.nextInt(48);
				HardcoreStateManager.save(server);
			}
			sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
		} else if (profile.systemEnabled) {
			ensureDailyInitialized(server, player, profile, false);
			sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
		}
	}

	public static void onPlayerDisconnect(UUID uuid) {
		TRACKERS.remove(uuid);
	}

	public static int getRankIndex(int level) {
		if (level >= 100) return 7;
		if (level >= 90) return 6;
		if (level >= 70) return 5;
		if (level >= 50) return 4;
		if (level >= 35) return 3;
		if (level >= 20) return 2;
		if (level >= 10) return 1;
		return 0;
	}

	public static int expNeededForLevel(int level) {
		int lv = Math.max(1, level);
		return 100 + (lv - 1) * 65 + (lv - 1) * (lv - 1) * 12;
	}

	public static int computeCombatPower(PlayerProfile p) {
		int strScore = (p.statStr - BASE_STAT_VALUE) * 18;
		int vitScore = (p.statVit - BASE_STAT_VALUE) * 16;
		int agiScore = (p.statAgi - BASE_STAT_VALUE) * 15;
		int lukScore = (p.statLuk - BASE_STAT_VALUE) * 14;
		return 100 + p.systemLevel * 45 + strScore + vitScore + agiScore + lukScore + getRankIndex(p.systemLevel) * 250;
	}

	public static ScenarioDef getMainScenarioDef(int chapter) {
		return switch (chapter) {
			case 1 -> new ScenarioDef(1, "Scenario #1: First Awakening",
					"Harvest timber to forge your initial survival arsenal.",
					"Logs Harvested", 16, "", 0, 150L, 120, 3, 1, 0);
			case 2 -> new ScenarioDef(2, "Scenario #2: Veins of the Earth",
					"Extract metallic or carbon ores buried beneath the surface.",
					"Basic Ores Mined (Coal/Iron/Copper)", 12, "", 0, 260L, 200, 4, 1, 0);
			case 3 -> new ScenarioDef(3, "Scenario #3: Culling the Weak",
					"Prove your combat instincts against monsters of the night.",
					"Hostile Monsters Slain", 15, "", 0, 360L, 300, 5, 1, 0);
			case 4 -> new ScenarioDef(4, "Scenario #4: Azure Brilliance",
					"Unearth high-purity crystalline mana deep underground.",
					"Diamond or Emerald Ores Mined", 5, "", 0, 520L, 450, 5, 1, 0);
			case 5 -> new ScenarioDef(5, "Scenario #5: Into the Red Gate",
					"Step through a Nether Portal and subjugate hellish denizens.",
					"Enter The Nether", 1, "Nether Monsters Slain", 10, 750L, 650, 6, 1, 0);
			case 6 -> new ScenarioDef(6, "Scenario #6: Fortress of Ash",
					"Hunt down the fiery sentinels guarding the Nether Citadel.",
					"Blazes or Wither Skeletons Slain", 8, "", 0, 1000L, 850, 6, 0, 1);
			case 7 -> new ScenarioDef(7, "Scenario #7: Primordial Remnant",
					"Excavate indestructible Ancient Debris from the depths of Hell.",
					"Ancient Debris Mined", 4, "", 0, 1300L, 1100, 8, 0, 1);
			case 8 -> new ScenarioDef(8, "Scenario #8: Dungeon Sweep",
					"Clear an entire wave of hostile monsters without faltering.",
					"Hostile Monsters Slain", 40, "", 0, 1650L, 1400, 8, 1, 1);
			case 9 -> new ScenarioDef(9, "Scenario #9: Ruler of the Deep",
					"Conquer an apex guardian of the Overworld's darkest depths.",
					"Warden / Elder Guardian / Ravager / Evoker", 1, "", 0, 2300L, 2100, 10, 0, 2);
			case 10 -> new ScenarioDef(10, "Scenario #10: Calamity Undead",
					"Summon and annihilate the three-headed avatar of decay.",
					"Slay The Wither", 1, "", 0, 3200L, 3000, 12, 0, 2);
			case 11 -> new ScenarioDef(11, "Scenario #11: Fall of the Dragon",
					"Slay the Sovereign of The End and claim the throne.",
					"Slay The Ender Dragon", 1, "", 0, 5000L, 4500, 15, 0, 3);
			default -> {
				int tier = Math.max(1, chapter - 11);
				yield new ScenarioDef(
						chapter,
						"Sovereign Gate Tier " + toRoman(tier),
						"Endless S-Rank Dungeon clearance for the Void Monarch.",
						"Hostile Monsters Slain", 35 + tier * 15,
						"Any Ores Mined", 20 + tier * 10,
						1800L + tier * 450L,
						1500 + tier * 400,
						6 + Math.min(10, tier),
						1,
						1
				);
			}
		};
	}

	public static boolean isDailyComplete(PlayerProfile p) {
		return p.dailyRunMeters >= p.dailyRunGoal
				&& p.dailyMobKills >= p.dailyMobGoal
				&& p.dailyBlocksMined >= p.dailyBlocksGoal;
	}

	public static boolean isMainScenarioComplete(PlayerProfile p) {
		ScenarioDef def = getMainScenarioDef(p.mainChapter);
		boolean okA = p.mainProgressA >= def.goalA();
		boolean okB = def.goalB() <= 0 || p.mainProgressB >= def.goalB();
		return okA && okB;
	}

	private static void onServerTick(MinecraftServer server) {
		long ticks = server.getTicks();
		if (ticks % 20L != 0L) {
			return;
		}
		long currentDay = Math.max(0L, server.getOverworld().getTimeOfDay() / 24000L);
		boolean dirtySave = false;

		for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
			if (player.isSpectator()) continue;
			PlayerProfile profile = HardcoreStateManager.getProfile(player);
			if (!profile.systemAwakened) {
				if (!player.isAlive()) continue;
				if (profile.systemAwakenCountdownSecs <= 0) {
					profile.systemAwakenCountdownSecs = 18 + player.getEntityWorld().random.nextInt(48);
					dirtySave = true;
				} else {
					profile.systemAwakenCountdownSecs--;
					dirtySave = true;
					if (profile.systemAwakenCountdownSecs <= 0) {
						// Re-arm a random follow-up interval (45s..99s) in case the player clicks [LATER] / ESC
						profile.systemAwakenCountdownSecs = 45 + player.getEntityWorld().random.nextInt(55);
						triggerSuddenAwakeningPrompt(player, profile);
					}
				}
				continue;
			}
			if (!profile.systemEnabled) {
				continue;
			}

			RuntimeTracker tracker = TRACKERS.computeIfAbsent(player.getUuid(), k -> new RuntimeTracker());
			ServerWorld world = player.getEntityWorld();
			String dimId = world.getRegistryKey().getValue().toString();
			boolean progressChanged = false;

			// 1. Check Day rollover -> Daily Quest Reset (+ Optional Penalty Trial if yesterday's daily was missed!)
			if (profile.dailyQuestDay != currentDay) {
				boolean missedYesterday = profile.dailyQuestDay >= 0L
						&& !profile.dailyClaimed
						&& !isDailyComplete(profile);
				resetDailyForDay(profile, currentDay);
				dirtySave = true;
				progressChanged = true;

				if (missedYesterday && profile.systemPenaltyEnabled && !player.isCreative()) {
					startPenaltyTrial(server, player, profile);
				} else {
					sendLiveUpdate(player, profile, "quest_new",
							"[ ! ] DAILY QUEST ARRIVED",
							"Preparation to Become Strong",
							"Complete today's training before dawn for full recovery & boxes.",
							ACCENT_CYAN);
				}
			}

			// 2. Track real horizontal movement distance (Sprint / Walk / Swim)
			Vec3d pos = player.getEntityPos();
			if (tracker.lastPos != null && dimId.equals(tracker.lastDim)) {
				double dx = pos.x - tracker.lastPos.x;
				double dz = pos.z - tracker.lastPos.z;
				double horiz = Math.hypot(dx, dz);
				// Ignore teleports (> 24 blocks in 1s)
				if (horiz > 0.05 && horiz < 24.0) {
					tracker.distanceBuffer += horiz;
					int wholeMeters = (int) tracker.distanceBuffer;
					if (wholeMeters > 0) {
						tracker.distanceBuffer -= wholeMeters;
						if (profile.dailyRunMeters < profile.dailyRunGoal) {
							boolean wasComplete = isDailyComplete(profile);
							profile.dailyRunMeters = Math.min(profile.dailyRunGoal, profile.dailyRunMeters + wholeMeters);
							progressChanged = true;
							dirtySave = true;
							if (!wasComplete && isDailyComplete(profile)) {
								notifyDailyReadyToClaim(player, profile);
							}
						}
					}
				}
			}
			tracker.lastPos = pos;
			tracker.lastDim = dimId;

			// 3. Main Scenario #5 check: Entering The Nether
			if (profile.mainChapter == 5 && profile.mainProgressA < 1 && World.NETHER.equals(world.getRegistryKey())) {
				boolean wasMainDone = isMainScenarioComplete(profile);
				profile.mainProgressA = 1;
				progressChanged = true;
				dirtySave = true;
				if (!wasMainDone && isMainScenarioComplete(profile)) {
					notifyMainReadyToClaim(player, profile);
				}
			}

			// 4. Active Penalty Trial Tick
			if (profile.penaltyEndTick > 0L) {
				if (!profile.systemPenaltyEnabled || player.isCreative()) {
					clearPenaltyStalkers(world, player);
					profile.penaltyEndTick = 0L;
					dirtySave = true;
					progressChanged = true;
				} else if (ticks >= profile.penaltyEndTick) {
					clearPenaltyStalkers(world, player);
					profile.penaltyEndTick = 0L;
					profile.statVit = Math.min(MAX_STAT_VALUE, profile.statVit + 1);
					applyHunterAttributes(player, profile);
					grantSystemExp(player, profile, 120, false);
					dirtySave = true;
					world.playSound(null, player.getX(), player.getY(), player.getZ(),
							SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.85F, 1.2F);
					sendLiveUpdate(player, profile, "penalty_clear",
							"[ PENALTY SURVIVED ]",
							"Trial of Survival Cleared!",
							"Innate Reward: +1 VIT & +120 EXP",
							ACCENT_EMERALD);
					progressChanged = false;
				} else {
					// Maintain atmospheric Penalty pressure every 4 seconds
					if ((ticks % 80L) == 0L) {
						player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 60, 0, true, false, true));
						player.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 65, 0, true, false, true));
						maintainPenaltyStalkers(world, player);
					}
					progressChanged = true;
				}
			}

			// 5. Active Urgent / Sudden Quest Tick & Horde Trigger
			if (!profile.urgentQuestType.isEmpty()) {
				if (ticks >= profile.urgentEndTick) {
					if ("SURVIVE_LOW_HP".equals(profile.urgentQuestType) && player.isAlive()) {
						completeUrgentQuest(player, profile);
						dirtySave = true;
						progressChanged = false;
					} else {
						String expiredTitle = getUrgentTitle(profile);
						profile.urgentQuestType = "";
						profile.urgentTargetLabel = "";
						profile.urgentProgress = 0;
						profile.urgentEndTick = 0L;
						dirtySave = true;
						sendLiveUpdate(player, profile, "urgent_end",
								"[ SYSTEM NOTICE ]",
								expiredTitle + " — Time Expired",
								"The gate closed without penalties.",
								ACCENT_CYAN);
						progressChanged = false;
					}
				} else {
					progressChanged = true;
				}
			} else if (ticks >= profile.urgentCooldownEndTick && !player.isCreative() && (ticks % 60L == 0L)) {
				// Check for Sudden Quest: Surrounded by >= 5 hostile monsters within 18 blocks!
				List<HostileEntity> pack = world.getEntitiesByClass(
						HostileEntity.class,
						player.getBoundingBox().expand(18.0),
						e -> e.isAlive() && !e.getCommandTags().contains(PENALTY_STALKER_TAG)
				);
				if (pack.size() >= 5) {
					triggerUrgentQuest(player, profile, "HORDE", "Hostile Pack", 6, 20L * 90L, ticks);
					dirtySave = true;
					progressChanged = false;
				}
			}

			if (progressChanged && ticks - tracker.lastProgressPacketTick >= 20L) {
				tracker.lastProgressPacketTick = ticks;
				sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
			}
		}

		if (dirtySave) {
			HardcoreStateManager.save(server);
		}
	}

	private static void onLivingEntityDied(LivingEntity entity, DamageSource source) {
		if (entity == null || entity instanceof ServerPlayerEntity) {
			return;
		}
		ServerPlayerEntity killer = resolveKillerPlayer(entity, source);
		if (killer == null) {
			return;
		}
		MinecraftServer server = killer.getEntityWorld().getServer();
		if (server == null) {
			return;
		}
		PlayerProfile profile = HardcoreStateManager.getProfile(killer);
		if (!profile.systemAwakened || !profile.systemEnabled) {
			return;
		}

		boolean isBoss = isBossEntity(entity);
		boolean isHostile = isBoss || entity instanceof Monster || entity instanceof HostileEntity;
		if (!isHostile) {
			return;
		}

		profile.systemTotalMonstersSlain++;
		boolean wasDailyDone = isDailyComplete(profile);
		boolean wasMainDone = isMainScenarioComplete(profile);

		// 1. Hunter EXP & System Gold drop from slaying monsters
		int baseExp = isBoss
				? (int) MathHelper.clamp(280 + entity.getMaxHealth() * 1.6F, 350, 1500)
				: (int) MathHelper.clamp(6 + entity.getMaxHealth() * 0.45F, 8, 55);
		long baseGold = isBoss
				? (long) MathHelper.clamp(220 + entity.getMaxHealth() * 1.2F, 250, 1200)
				: (long) MathHelper.clamp(2 + entity.getMaxHealth() * 0.18F, 2, 24);
		long finalGold = scaleGoldWithBonuses(profile, baseGold);
		profile.systemCoins += finalGold;
		boolean leveledUp = grantSystemExp(killer, profile, baseExp, true);

		// 2. Daily Quest Kill Objective
		if (profile.dailyMobKills < profile.dailyMobGoal) {
			profile.dailyMobKills = Math.min(profile.dailyMobGoal, profile.dailyMobKills + 1);
		}

		// 3. Main Scenario Kill Objectives
		ServerWorld world = killer.getEntityWorld();
		switch (profile.mainChapter) {
			case 3, 8 -> {
				ScenarioDef def = getMainScenarioDef(profile.mainChapter);
				profile.mainProgressA = Math.min(def.goalA(), profile.mainProgressA + 1);
			}
			case 5 -> {
				if (World.NETHER.equals(world.getRegistryKey())) {
					ScenarioDef def = getMainScenarioDef(5);
					profile.mainProgressA = 1;
					profile.mainProgressB = Math.min(def.goalB(), profile.mainProgressB + 1);
				}
			}
			case 6 -> {
				if (entity instanceof BlazeEntity || entity instanceof WitherSkeletonEntity) {
					ScenarioDef def = getMainScenarioDef(6);
					profile.mainProgressA = Math.min(def.goalA(), profile.mainProgressA + 1);
				}
			}
			case 9 -> {
				if (entity instanceof WardenEntity || entity instanceof ElderGuardianEntity
						|| entity instanceof RavagerEntity || entity instanceof EvokerEntity || isBoss) {
					profile.mainProgressA = 1;
				}
			}
			case 10 -> {
				if (entity instanceof WitherEntity) {
					profile.mainProgressA = 1;
				}
			}
			case 11 -> {
				if (entity instanceof EnderDragonEntity) {
					profile.mainProgressA = 1;
				}
			}
			default -> {
				if (profile.mainChapter >= 12) {
					ScenarioDef def = getMainScenarioDef(profile.mainChapter);
					profile.mainProgressA = Math.min(def.goalA(), profile.mainProgressA + 1);
				}
			}
		}

		// 4. Urgent / Sudden Quest Kill Objectives
		boolean urgentCompletedNow = false;
		if (!profile.urgentQuestType.isEmpty()) {
			if ("BOSS".equals(profile.urgentQuestType) && isBoss) {
				profile.urgentProgress = profile.urgentGoal;
				completeUrgentQuest(killer, profile);
				urgentCompletedNow = true;
			} else if ("HORDE".equals(profile.urgentQuestType) || "SURVIVE_LOW_HP".equals(profile.urgentQuestType)) {
				profile.urgentProgress = Math.min(profile.urgentGoal, profile.urgentProgress + 1);
				if (profile.urgentProgress >= profile.urgentGoal) {
					completeUrgentQuest(killer, profile);
					urgentCompletedNow = true;
				}
			}
		}

		HardcoreStateManager.save(server);

		if (!wasDailyDone && isDailyComplete(profile)) {
			notifyDailyReadyToClaim(killer, profile);
		} else if (!wasMainDone && isMainScenarioComplete(profile)) {
			notifyMainReadyToClaim(killer, profile);
		} else if (!urgentCompletedNow && !leveledUp) {
			sendLiveUpdate(killer, profile, "", "", "", "", ACCENT_CYAN);
		}
	}

	public static void onBlockBroken(ServerWorld world, ServerPlayerEntity player, BlockPos pos, BlockState state) {
		if (player == null || world == null || state == null || player.isCreative() || player.isSpectator()) {
			return;
		}
		MinecraftServer server = world.getServer();
		if (server == null) return;
		PlayerProfile profile = HardcoreStateManager.getProfile(player);
		if (!profile.systemAwakened || !profile.systemEnabled) {
			return;
		}

		boolean isLog = state.isIn(BlockTags.LOGS);
		boolean isOre = isAnyOre(state);
		boolean countsForDaily = isLog || isOre
				|| state.isIn(BlockTags.BASE_STONE_OVERWORLD)
				|| state.isIn(BlockTags.BASE_STONE_NETHER)
				|| state.isOf(Blocks.COBBLESTONE)
				|| state.isOf(Blocks.COBBLED_DEEPSLATE)
				|| state.isOf(Blocks.OBSIDIAN);

		if (!countsForDaily) {
			return;
		}

		boolean changed = false;
		boolean wasDailyDone = isDailyComplete(profile);
		boolean wasMainDone = isMainScenarioComplete(profile);

		if (profile.dailyBlocksMined < profile.dailyBlocksGoal) {
			profile.dailyBlocksMined = Math.min(profile.dailyBlocksGoal, profile.dailyBlocksMined + 1);
			changed = true;
		}

		// Main Scenario Mining Objectives
		switch (profile.mainChapter) {
			case 1 -> {
				if (isLog) {
					ScenarioDef def = getMainScenarioDef(1);
					if (profile.mainProgressA < def.goalA()) {
						profile.mainProgressA = Math.min(def.goalA(), profile.mainProgressA + 1);
						changed = true;
					}
				}
			}
			case 2 -> {
				if (state.isIn(BlockTags.COAL_ORES) || state.isIn(BlockTags.IRON_ORES)
						|| state.isIn(BlockTags.COPPER_ORES) || isOre) {
					ScenarioDef def = getMainScenarioDef(2);
					if (profile.mainProgressA < def.goalA()) {
						profile.mainProgressA = Math.min(def.goalA(), profile.mainProgressA + 1);
						changed = true;
					}
				}
			}
			case 4 -> {
				if (state.isIn(BlockTags.DIAMOND_ORES) || state.isIn(BlockTags.EMERALD_ORES)) {
					ScenarioDef def = getMainScenarioDef(4);
					if (profile.mainProgressA < def.goalA()) {
						profile.mainProgressA = Math.min(def.goalA(), profile.mainProgressA + 1);
						changed = true;
					}
				}
			}
			case 7 -> {
				if (state.isOf(Blocks.ANCIENT_DEBRIS)) {
					ScenarioDef def = getMainScenarioDef(7);
					if (profile.mainProgressA < def.goalA()) {
						profile.mainProgressA = Math.min(def.goalA(), profile.mainProgressA + 1);
						changed = true;
					}
				}
			}
			default -> {
				if (profile.mainChapter >= 12 && isOre) {
					ScenarioDef def = getMainScenarioDef(profile.mainChapter);
					if (profile.mainProgressB < def.goalB()) {
						profile.mainProgressB = Math.min(def.goalB(), profile.mainProgressB + 1);
						changed = true;
					}
				}
			}
		}

		if (isOre) {
			grantSystemExp(player, profile, state.isOf(Blocks.ANCIENT_DEBRIS) ? 20 : 4, true);
			changed = true;
		}

		if (!changed) {
			return;
		}

		if (!wasDailyDone && isDailyComplete(profile)) {
			HardcoreStateManager.save(server);
			notifyDailyReadyToClaim(player, profile);
		} else if (!wasMainDone && isMainScenarioComplete(profile)) {
			HardcoreStateManager.save(server);
			notifyMainReadyToClaim(player, profile);
		} else {
			RuntimeTracker tracker = TRACKERS.computeIfAbsent(player.getUuid(), k -> new RuntimeTracker());
			long nowTick = server.getTicks();
			if (nowTick - tracker.lastProgressPacketTick >= 10L) {
				tracker.lastProgressPacketTick = nowTick;
				sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
			}
		}
	}

	public static float modifyOutgoingDamage(ServerPlayerEntity player, LivingEntity target, DamageSource source, float amount) {
		if (player == null || target == null || amount <= 0.0F) {
			return amount;
		}
		PlayerProfile profile = HardcoreStateManager.getProfile(player);
		if (!profile.systemAwakened || !profile.systemEnabled) {
			return amount;
		}

		float modified = amount;
		// Ranged / Projectile bonus from STR (Melee already receives EntityAttributeModifier)
		if (source.getSource() instanceof ProjectileEntity) {
			int extraStr = Math.max(0, profile.statStr - BASE_STAT_VALUE);
			modified *= (1.0F + extraStr * 0.012F);
		}

		// LUK System Critical Hit (up to 45% chance -> 1.65x Critical Strike)
		int extraLuk = Math.max(0, profile.statLuk - BASE_STAT_VALUE);
		if (extraLuk > 0) {
			float critChance = Math.min(0.45F, extraLuk * 0.0035F);
			ServerWorld world = player.getEntityWorld();
			if (world.random.nextFloat() < critChance) {
				modified *= 1.65F;
				world.spawnParticles(
						ParticleTypes.ELECTRIC_SPARK,
						target.getX(),
						target.getBodyY(0.55),
						target.getZ(),
						7,
						0.25,
						0.3,
						0.25,
						0.04
				);
			}
		}

		// Trigger Emergency Boss Quest when engaging a Boss!
		if (isBossEntity(target) && profile.urgentQuestType.isEmpty()) {
			MinecraftServer server = player.getEntityWorld().getServer();
			if (server != null && server.getTicks() >= profile.urgentCooldownEndTick) {
				triggerUrgentQuest(player, profile, "BOSS", target.getName().getString(), 1, 20L * 300L, server.getTicks());
				HardcoreStateManager.save(server);
			}
		}
		return modified;
	}

	public static float modifyIncomingDamageAndTriggerUrgent(ServerPlayerEntity victim, DamageSource source, float amount) {
		if (victim == null || amount <= 0.0F) {
			return amount;
		}
		PlayerProfile profile = HardcoreStateManager.getProfile(victim);
		if (!profile.systemAwakened) {
			// True Manhwa Near-Death Awakening ("0.02 seconds before your heart stops..."):
			// If an unawakened player is struck down below 45% HP, instantly manifest the System!
			if (!victim.isCreative() && !victim.isSpectator()
					&& (victim.getHealth() - amount) <= Math.max(4.0F, victim.getMaxHealth() * 0.45F)) {
				float clamped = Math.min(amount, Math.max(0.0F, victim.getHealth() - 3.0F));
				victim.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 80, 3, false, false, true));
				profile.systemAwakenCountdownSecs = 60 + victim.getEntityWorld().random.nextInt(45);
				MinecraftServer server = victim.getEntityWorld().getServer();
				if (server != null) {
					HardcoreStateManager.save(server);
				}
				triggerSuddenAwakeningPrompt(victim, profile);
				return clamped;
			}
			return amount;
		}
		if (!profile.systemEnabled) {
			return amount;
		}

		// Passive Hunter Rank Aura Mitigation (0% at E-Rank up to 14% at Monarch)
		int rankIdx = getRankIndex(profile.systemLevel);
		float rankReduction = rankIdx * 0.02F;
		float finalAmount = amount * (1.0F - rankReduction);

		Entity attacker = source != null ? source.getAttacker() : null;
		if (attacker instanceof LivingEntity livingAttacker && profile.urgentQuestType.isEmpty() && !victim.isCreative()) {
			MinecraftServer server = victim.getEntityWorld().getServer();
			if (server != null && server.getTicks() >= profile.urgentCooldownEndTick) {
				if (isBossEntity(livingAttacker)) {
					triggerUrgentQuest(victim, profile, "BOSS", livingAttacker.getName().getString(), 1, 20L * 300L, server.getTicks());
					HardcoreStateManager.save(server);
				} else if ((livingAttacker instanceof Monster || livingAttacker instanceof HostileEntity)
						&& (victim.getHealth() - finalAmount) <= victim.getMaxHealth() * 0.32F) {
					triggerUrgentQuest(victim, profile, "SURVIVE_LOW_HP", "Near-Death Crisis", 3, 20L * 45L, server.getTicks());
					HardcoreStateManager.save(server);
				}
			}
		}
		return finalAmount;
	}

	// =========================================================================
	// Interactive Actions from SystemQuestScreen [J] / Dashboard [H]
	// =========================================================================

	public static String handleAction(ServerPlayerEntity player, PlayerProfile profile, String action, JsonObject obj) {
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null) return "";
		ServerWorld world = player.getEntityWorld();

		switch (action) {
			case "system_awaken" -> {
				if (!profile.systemAwakened) {
					profile.systemAwakened = true;
					profile.systemAwakenCountdownSecs = 0;
					profile.systemEnabled = true;
					profile.systemCoins = Math.max(profile.systemCoins, 150L);
					profile.systemStatPoints += 5;
					profile.systemBlessedBoxes += 1;
					ensureDailyInitialized(server, player, profile, true);
					applyHunterAttributes(player, profile);
					grantFullStatusRecovery(player);
					HardcoreStateManager.save(server);
					world.playSound(null, player.getX(), player.getY(), player.getZ(),
							SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.9F, 1.15F);
					sendLiveUpdate(player, profile, "awaken",
							"[ ! ] SYSTEM AWAKENED",
							"Welcome, [Player] " + player.getName().getString(),
							"Press [J] anytime to view Status, Quests & System Store!",
							ACCENT_CYAN);
				} else {
					profile.systemEnabled = true;
					applyHunterAttributes(player, profile);
					HardcoreStateManager.save(server);
				}
				return "";
			}
			case "system_toggle_enabled" -> {
				if (!profile.systemAwakened) {
					return handleAction(player, profile, "system_awaken", obj);
				}
				profile.systemEnabled = !profile.systemEnabled;
				if (!profile.systemEnabled && profile.penaltyEndTick > 0L) {
					clearPenaltyStalkers(world, player);
					profile.penaltyEndTick = 0L;
				}
				applyHunterAttributes(player, profile);
				HardcoreStateManager.save(server);
				return "System Active: " + (profile.systemEnabled ? "ON" : "PAUSED");
			}
			case "system_toggle_penalty" -> {
				profile.systemPenaltyEnabled = !profile.systemPenaltyEnabled;
				if (!profile.systemPenaltyEnabled && profile.penaltyEndTick > 0L) {
					clearPenaltyStalkers(world, player);
					profile.penaltyEndTick = 0L;
				}
				HardcoreStateManager.save(server);
				return "Penalty Zone Trial: " + (profile.systemPenaltyEnabled ? "ON" : "OFF");
			}
			case "system_toggle_pin_hud" -> {
				profile.systemPinHud = !profile.systemPinHud;
				HardcoreStateManager.save(server);
				return "HUD Quest Tracker: " + (profile.systemPinHud ? "PINNED" : "HIDDEN");
			}
			case "system_set_pin_cat" -> {
				int cat = obj.has("cat") ? obj.get("cat").getAsInt() : 0;
				profile.systemPinnedCategory = MathHelper.clamp(cat, 0, 3);
				profile.systemPinHud = true;
				HardcoreStateManager.save(server);
				return "";
			}
			case "system_alloc_stat" -> {
				String stat = obj.has("stat") ? obj.get("stat").getAsString() : "";
				int requested = obj.has("amount") ? obj.get("amount").getAsInt() : 1;
				int spend = Math.min(Math.max(1, requested), profile.systemStatPoints);
				if (spend <= 0) {
					return "";
				}
				int applied = 0;
				switch (stat) {
					case "str" -> {
						applied = Math.min(spend, MAX_STAT_VALUE - profile.statStr);
						profile.statStr += applied;
					}
					case "vit" -> {
						applied = Math.min(spend, MAX_STAT_VALUE - profile.statVit);
						profile.statVit += applied;
					}
					case "agi" -> {
						applied = Math.min(spend, MAX_STAT_VALUE - profile.statAgi);
						profile.statAgi += applied;
					}
					case "luk" -> {
						applied = Math.min(spend, MAX_STAT_VALUE - profile.statLuk);
						profile.statLuk += applied;
					}
					default -> {
					}
				}
				if (applied > 0) {
					profile.systemStatPoints -= applied;
					applyHunterAttributes(player, profile);
					HardcoreStateManager.save(server);
					world.playSound(null, player.getX(), player.getY(), player.getZ(),
							SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.65F, 1.35F);
				}
				return "";
			}
			case "system_reset_stats" -> {
				int refunded = (profile.statStr - BASE_STAT_VALUE)
						+ (profile.statVit - BASE_STAT_VALUE)
						+ (profile.statAgi - BASE_STAT_VALUE)
						+ (profile.statLuk - BASE_STAT_VALUE);
				if (refunded > 0) {
					profile.statStr = BASE_STAT_VALUE;
					profile.statVit = BASE_STAT_VALUE;
					profile.statAgi = BASE_STAT_VALUE;
					profile.statLuk = BASE_STAT_VALUE;
					profile.systemStatPoints += refunded;
					applyHunterAttributes(player, profile);
					HardcoreStateManager.save(server);
					world.playSound(null, player.getX(), player.getY(), player.getZ(),
							SoundEvents.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.PLAYERS, 0.8F, 1.25F);
				}
				return "Refunded +" + refunded + " Stat Points";
			}
			case "system_claim_daily" -> {
				if (isDailyComplete(profile) && !profile.dailyClaimed) {
					profile.dailyClaimed = true;
					profile.systemTotalQuestsCleared++;
					int rank = getRankIndex(profile.systemLevel);
					long gold = scaleGoldWithBonuses(profile, 200L + rank * 65L);
					int exp = 150 + rank * 55;
					profile.systemCoins += gold;
					profile.systemStatPoints += 3;
					profile.systemBlessedBoxes += 1;
					grantFullStatusRecovery(player);
					grantSystemExp(player, profile, exp, false);
					HardcoreStateManager.save(server);
					world.playSound(null, player.getX(), player.getY(), player.getZ(),
							SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.85F, 1.25F);
					sendLiveUpdate(player, profile, "quest_done",
							"[ DAILY QUEST CLEARED ]",
							"Full Recovery + 3 SP + " + gold + "G",
							"Bonus Reward: +1× Blessed Mystery Box",
							ACCENT_EMERALD);
				}
				return "";
			}
			case "system_claim_main" -> {
				if (isMainScenarioComplete(profile)) {
					ScenarioDef def = getMainScenarioDef(profile.mainChapter);
					long gold = scaleGoldWithBonuses(profile, def.goldReward());
					profile.systemCoins += gold;
					profile.systemStatPoints += def.spReward();
					profile.systemBlessedBoxes += def.blessedBoxes();
					profile.systemSovereignBoxes += def.sovereignBoxes();
					profile.systemTotalQuestsCleared++;
					int clearedChap = profile.mainChapter;
					profile.mainChapter++;
					profile.mainProgressA = 0;
					profile.mainProgressB = 0;
					profile.mainClaimed = false;
					// Pre-credit Nether entry if already standing in The Nether for Chapter 5
					if (profile.mainChapter == 5 && World.NETHER.equals(world.getRegistryKey())) {
						profile.mainProgressA = 1;
					}
					grantSystemExp(player, profile, def.expReward(), false);
					HardcoreStateManager.save(server);
					world.playSound(null, player.getX(), player.getY(), player.getZ(),
							SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.95F, 1.1F);
					ScenarioDef nextDef = getMainScenarioDef(profile.mainChapter);
					sendLiveUpdate(player, profile, "quest_done",
							"[ SCENARIO #" + clearedChap + " CLEARED ]",
							"+" + gold + "G · +" + def.spReward() + " SP · +" + def.expReward() + " EXP",
							"Next: " + nextDef.title(),
							ACCENT_GOLD);
				}
				return "";
			}
			case "system_open_box" -> {
				String boxKind = obj.has("kind") ? obj.get("kind").getAsString() : "blessed";
				boolean sovereign = "sovereign".equalsIgnoreCase(boxKind);
				if (sovereign) {
					if (profile.systemSovereignBoxes <= 0) return "";
					profile.systemSovereignBoxes--;
					String pulled = rollAndDeliverSovereignBox(world, player, profile);
					HardcoreStateManager.save(server);
					world.playSound(null, player.getX(), player.getY(), player.getZ(),
							SoundEvents.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 0.9F, 1.35F);
					sendLiveUpdate(player, profile, "box_reward",
							"[ SOVEREIGN RELIC UNSEALED ]",
							"Acquired: " + pulled,
							"Delivered directly to your inventory!",
							ACCENT_GOLD);
				} else {
					if (profile.systemBlessedBoxes <= 0) return "";
					profile.systemBlessedBoxes--;
					String pulled = rollAndDeliverBlessedBox(world, player, profile);
					HardcoreStateManager.save(server);
					world.playSound(null, player.getX(), player.getY(), player.getZ(),
							SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.85F, 1.3F);
					sendLiveUpdate(player, profile, "box_reward",
							"[ BLESSED BOX OPENED ]",
							"Acquired: " + pulled,
							"Delivered directly to your inventory!",
							ACCENT_CYAN);
				}
				return "";
			}
			case "system_shop_buy" -> {
				String itemId = obj.has("id") ? obj.get("id").getAsString() : "";
				ShopEntry shopEntry = SHOP_ITEMS.stream().filter(s -> s.id().equals(itemId)).findFirst().orElse(null);
				if (shopEntry == null || profile.systemCoins < shopEntry.price()) {
					playServerSound(world, player, "block.note_block.bass", 0.7F, 0.75F);
					return "Insufficient System Gold";
				}
				profile.systemCoins -= shopEntry.price();
				switch (shopEntry.id()) {
					case "full_recovery" -> grantFullStatusRecovery(player);
					case "stat_elixir" -> profile.systemStatPoints += 2;
					case "blessed_box" -> profile.systemBlessedBoxes += 1;
					case "sovereign_box" -> profile.systemSovereignBoxes += 1;
					case "reroll_daily" -> {
						long day = Math.max(0L, server.getOverworld().getTimeOfDay() / 24000L);
						resetDailyForDay(profile, day);
					}
					default -> {
						Identifier id = Identifier.tryParse(shopEntry.iconItemId());
						if (id != null && Registries.ITEM.containsId(id)) {
							Item item = Registries.ITEM.get(id);
							deliverItemToPlayer(world, player, new ItemStack(item, shopEntry.count()));
						}
					}
				}
				HardcoreStateManager.save(server);
				world.playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.85F, 1.25F);
				return "Purchased: " + shopEntry.name();
			}
			default -> {
				return "";
			}
		}
	}

	// =========================================================================
	// Attribute Application, Leveling, Mystery Boxes & Helpers
	// =========================================================================

	public static void applyHunterAttributes(ServerPlayerEntity player, PlayerProfile profile) {
		if (player == null || profile == null) return;
		boolean active = profile.systemAwakened && profile.systemEnabled;

		int dStr = active ? Math.max(0, profile.statStr - BASE_STAT_VALUE) : 0;
		int dVit = active ? Math.max(0, profile.statVit - BASE_STAT_VALUE) : 0;
		int dAgi = active ? Math.max(0, profile.statAgi - BASE_STAT_VALUE) : 0;
		int dLuk = active ? Math.max(0, profile.statLuk - BASE_STAT_VALUE) : 0;

		setAttrModifier(player, "attack_damage", MOD_STR_ATK, dStr * 0.35D, EntityAttributeModifier.Operation.ADD_VALUE);
		setAttrModifier(player, "max_health", MOD_VIT_HP, dVit * 0.50D, EntityAttributeModifier.Operation.ADD_VALUE);
		setAttrModifier(player, "armor", MOD_VIT_ARMOR, dVit * 0.15D, EntityAttributeModifier.Operation.ADD_VALUE);
		setAttrModifier(player, "armor_toughness", MOD_VIT_TOUGH, dVit * 0.08D, EntityAttributeModifier.Operation.ADD_VALUE);
		setAttrModifier(player, "movement_speed", MOD_AGI_SPD, Math.min(0.65D, dAgi * 0.006D), EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		setAttrModifier(player, "attack_speed", MOD_AGI_ATK_SPD, Math.min(1.50D, dAgi * 0.010D), EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		setAttrModifier(player, "block_break_speed", MOD_AGI_MINE, Math.min(2.00D, dAgi * 0.008D), EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		setAttrModifier(player, "luck", MOD_LUK_LUCK, dLuk * 0.20D, EntityAttributeModifier.Operation.ADD_VALUE);

		if (player.getHealth() > player.getMaxHealth()) {
			player.setHealth(player.getMaxHealth());
		}
	}

	private static void setAttrModifier(
			ServerPlayerEntity player,
			String vanillaAttrPath,
			Identifier modId,
			double amount,
			EntityAttributeModifier.Operation op
	) {
		RegistryEntry<EntityAttribute> entry = Registries.ATTRIBUTE.getEntry(Identifier.ofVanilla(vanillaAttrPath)).orElse(null);
		if (entry == null) return;
		EntityAttributeInstance inst = player.getAttributeInstance(entry);
		if (inst == null) return;
		inst.removeModifier(modId);
		if (Math.abs(amount) > 1e-6D) {
			inst.addTemporaryModifier(new EntityAttributeModifier(modId, amount, op));
		}
	}

	private static boolean grantSystemExp(ServerPlayerEntity player, PlayerProfile profile, int gainedExp, boolean announcePopup) {
		if (gainedExp <= 0) return false;
		int oldRank = getRankIndex(profile.systemLevel);
		int oldLevel = profile.systemLevel;
		profile.systemExp += gainedExp;

		boolean leveled = false;
		while (profile.systemLevel < 999) {
			int need = expNeededForLevel(profile.systemLevel);
			if (profile.systemExp < need) {
				break;
			}
			profile.systemExp -= need;
			profile.systemLevel++;
			profile.systemStatPoints += 5;
			leveled = true;
		}

		if (leveled) {
			applyHunterAttributes(player, profile);
			grantFullStatusRecovery(player);
			ServerWorld world = player.getEntityWorld();
			world.playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.95F, 1.15F);
			int newRank = getRankIndex(profile.systemLevel);
			if (announcePopup) {
				if (newRank > oldRank) {
					sendLiveUpdate(player, profile, "rank_up",
							"[ RANK ASCENSION! ]",
							RANK_CODES[newRank] + " — " + RANK_TITLES[newRank],
							"Reached Lv. " + profile.systemLevel + " (+" + ((profile.systemLevel - oldLevel) * 5) + " SP & Full Heal)",
							ACCENT_MONARCH_VIOLET);
				} else {
					sendLiveUpdate(player, profile, "level_up",
							"[ LEVEL UP! ]",
							"Lv. " + oldLevel + " → Lv. " + profile.systemLevel,
							"Status Recovered · +" + ((profile.systemLevel - oldLevel) * 5) + " Stat Points",
							ACCENT_CYAN);
				}
			}
		}
		return leveled;
	}

	private static void grantFullStatusRecovery(ServerPlayerEntity player) {
		player.setHealth(player.getMaxHealth());
		player.getHungerManager().setFoodLevel(20);
		player.getHungerManager().setSaturationLevel(20.0F);
		player.setFireTicks(0);
		ProtectionHandler.clearHarmfulEffects(player);
	}

	private static void ensureDailyInitialized(MinecraftServer server, ServerPlayerEntity player, PlayerProfile profile, boolean forceReset) {
		long currentDay = Math.max(0L, server.getOverworld().getTimeOfDay() / 24000L);
		if (forceReset || profile.dailyQuestDay < 0L) {
			resetDailyForDay(profile, currentDay);
		}
	}

	private static void resetDailyForDay(PlayerProfile profile, long day) {
		int rank = getRankIndex(profile.systemLevel);
		profile.dailyQuestDay = day;
		profile.dailyRunMeters = 0;
		profile.dailyRunGoal = 250 + rank * 65;
		profile.dailyMobKills = 0;
		profile.dailyMobGoal = 8 + rank * 3;
		profile.dailyBlocksMined = 0;
		profile.dailyBlocksGoal = 20 + rank * 5;
		profile.dailyClaimed = false;
	}

	private static void triggerSuddenAwakeningPrompt(ServerPlayerEntity player, PlayerProfile profile) {
		playServerSound(player.getEntityWorld(), player, "block.end_portal_frame.fill", 0.85F, 1.28F);
		playServerSound(player.getEntityWorld(), player, "block.note_block.chime", 0.95F, 1.32F);
		sendLiveUpdate(player, profile, "awaken_prompt",
				"[ ! ] NOTIFICATION",
				"Secret Quest: « Courage of the Weak »",
				"You have acquired the qualifications to become a [Player].",
				ACCENT_CYAN);
	}

	private static void notifyDailyReadyToClaim(ServerPlayerEntity player, PlayerProfile profile) {
		playServerSound(player.getEntityWorld(), player, "block.note_block.chime", 0.95F, 1.35F);
		sendLiveUpdate(player, profile, "quest_done",
				"[ ! ] DAILY QUEST COMPLETE",
				"Preparation to Become Strong",
				"Press [J] to claim Full Recovery, +3 SP & Mystery Box!",
				ACCENT_EMERALD);
	}

	private static void notifyMainReadyToClaim(ServerPlayerEntity player, PlayerProfile profile) {
		ScenarioDef def = getMainScenarioDef(profile.mainChapter);
		playServerSound(player.getEntityWorld(), player, "block.note_block.chime", 0.95F, 1.2F);
		sendLiveUpdate(player, profile, "quest_done",
				"[ ! ] SCENARIO CLEAR",
				def.title(),
				"Press [J] to claim +" + def.goldReward() + "G & +" + def.spReward() + " SP!",
				ACCENT_GOLD);
	}

	private static void triggerUrgentQuest(
			ServerPlayerEntity player,
			PlayerProfile profile,
			String type,
			String targetLabel,
			int goal,
			long durationTicks,
			long nowTick
	) {
		profile.urgentQuestType = type;
		profile.urgentTargetLabel = targetLabel == null ? "Target" : targetLabel;
		profile.urgentProgress = 0;
		profile.urgentGoal = Math.max(1, goal);
		profile.urgentEndTick = nowTick + durationTicks;
		profile.urgentCooldownEndTick = nowTick + durationTicks + 20L * 90L;

		playServerSound(player.getEntityWorld(), player, "block.respawn_anchor.deplete", 0.85F, 1.25F);
		sendLiveUpdate(player, profile, "urgent",
				"[ ! ] URGENT QUEST ARRIVED",
				getUrgentTitle(profile),
				getUrgentSubtitle(profile),
				ACCENT_URGENT_RED);
	}

	private static void playServerSound(ServerWorld world, ServerPlayerEntity player, String vanillaSoundPath, float volume, float pitch) {
		var ev = Registries.SOUND_EVENT.get(Identifier.ofVanilla(vanillaSoundPath));
		if (ev != null) {
			world.playSound(null, player.getX(), player.getY(), player.getZ(), ev, SoundCategory.PLAYERS, volume, pitch);
		}
	}

	private static void completeUrgentQuest(ServerPlayerEntity player, PlayerProfile profile) {
		String finishedType = profile.urgentQuestType;
		String title = getUrgentTitle(profile);
		profile.urgentQuestType = "";
		profile.urgentTargetLabel = "";
		profile.urgentProgress = 0;
		profile.urgentEndTick = 0L;
		profile.systemTotalQuestsCleared++;

		boolean wasBoss = "BOSS".equals(finishedType);
		long gold = scaleGoldWithBonuses(profile, wasBoss ? 900L : 420L);
		int exp = wasBoss ? 650 : 300;
		int sp = wasBoss ? 6 : 3;
		profile.systemCoins += gold;
		profile.systemStatPoints += sp;
		if (wasBoss) {
			profile.systemSovereignBoxes += 1;
		} else {
			profile.systemBlessedBoxes += 1;
		}
		grantFullStatusRecovery(player);
		grantSystemExp(player, profile, exp, false);

		player.getEntityWorld().playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.95F, 1.2F);
		sendLiveUpdate(player, profile, "quest_done",
				"[ URGENT QUEST CLEARED ]",
				title,
				"Reward: +" + gold + "G, +" + sp + " SP & " + (wasBoss ? "Sovereign Box" : "Blessed Box"),
				ACCENT_EMERALD);
	}

	private static void startPenaltyTrial(MinecraftServer server, ServerPlayerEntity player, PlayerProfile profile) {
		profile.penaltyEndTick = server.getTicks() + 20L * 60L;
		ServerWorld world = player.getEntityWorld();
		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.ENTITY_WITHER_SPAWN, SoundCategory.PLAYERS, 0.55F, 0.85F);
		maintainPenaltyStalkers(world, player);
		sendLiveUpdate(player, profile, "penalty",
				"[ ! ] PENALTY QUEST INITIATED",
				"Failed Daily Quest — Survive for 60s!",
				"Endure the Penalty Stalkers (or toggle Penalty OFF in [J]).",
				ACCENT_URGENT_RED);
	}

	private static void maintainPenaltyStalkers(ServerWorld world, ServerPlayerEntity player) {
		List<HuskEntity> existing = world.getEntitiesByClass(
				HuskEntity.class,
				player.getBoundingBox().expand(28.0),
				e -> e.isAlive() && e.getCommandTags().contains(PENALTY_STALKER_TAG)
		);
		if (existing.size() >= 2) {
			return;
		}
		int toSpawn = 2 - existing.size();
		for (int i = 0; i < toSpawn; i++) {
			double angle = world.random.nextDouble() * Math.PI * 2.0;
			double dist = 7.0 + world.random.nextDouble() * 5.0;
			int sx = MathHelper.floor(player.getX() + Math.cos(angle) * dist);
			int sz = MathHelper.floor(player.getZ() + Math.sin(angle) * dist);
			int sy = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, sx, sz);
			if (Math.abs(sy - player.getBlockY()) > 12) {
				sy = player.getBlockY();
			}
			HuskEntity stalker = EntityType.HUSK.create(world, SpawnReason.EVENT);
			if (stalker != null) {
				stalker.refreshPositionAndAngles(sx + 0.5, sy, sz + 0.5, world.random.nextFloat() * 360.0F, 0.0F);
				stalker.setCustomName(Text.literal("« Penalty Fang »").formatted(Formatting.RED, Formatting.BOLD));
				stalker.setCustomNameVisible(true);
				stalker.addCommandTag(PENALTY_STALKER_TAG);
				stalker.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 20 * 65, 1, false, false));
				stalker.setTarget(player);
				world.spawnEntity(stalker);
			}
		}
	}

	private static void clearPenaltyStalkers(ServerWorld world, ServerPlayerEntity player) {
		List<Entity> stalkers = world.getOtherEntities(
				player,
				player.getBoundingBox().expand(64.0),
				e -> e.getCommandTags().contains(PENALTY_STALKER_TAG)
		);
		for (Entity e : stalkers) {
			e.discard();
		}
	}

	private static String rollAndDeliverBlessedBox(ServerWorld world, ServerPlayerEntity player, PlayerProfile profile) {
		int roll = world.random.nextInt(100);
		if (roll < 22) {
			deliverItemToPlayer(world, player, new ItemStack(Items.DIAMOND, 4));
			return "4× Diamond";
		} else if (roll < 42) {
			deliverItemToPlayer(world, player, new ItemStack(Items.GOLDEN_APPLE, 3));
			return "3× Golden Apple";
		} else if (roll < 58) {
			deliverItemToPlayer(world, player, new ItemStack(Items.EMERALD, 12));
			return "12× Emerald";
		} else if (roll < 72) {
			deliverItemToPlayer(world, player, new ItemStack(Items.IRON_INGOT, 16));
			return "16× Iron Ingot";
		} else if (roll < 84) {
			deliverItemToPlayer(world, player, new ItemStack(Items.NETHERITE_SCRAP, 2));
			return "2× Netherite Scrap";
		} else if (roll < 93) {
			deliverItemToPlayer(world, player, new ItemStack(Items.TOTEM_OF_UNDYING, 1));
			return "1× Totem of Undying";
		} else {
			profile.systemStatPoints += 4;
			return "JACKPOT: +4 Stat Points!";
		}
	}

	private static String rollAndDeliverSovereignBox(ServerWorld world, ServerPlayerEntity player, PlayerProfile profile) {
		int roll = world.random.nextInt(100);
		if (roll < 22) {
			deliverItemToPlayer(world, player, new ItemStack(Items.NETHERITE_INGOT, 2));
			return "2× Netherite Ingot";
		} else if (roll < 42) {
			deliverItemToPlayer(world, player, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 2));
			return "2× Enchanted Golden Apple";
		} else if (roll < 60) {
			deliverItemToPlayer(world, player, new ItemStack(Items.TOTEM_OF_UNDYING, 2));
			return "2× Totem of Undying";
		} else if (roll < 76) {
			deliverItemToPlayer(world, player, new ItemStack(Items.DIAMOND_BLOCK, 2));
			return "2× Block of Diamond";
		} else if (roll < 88) {
			deliverItemToPlayer(world, player, new ItemStack(Items.NETHER_STAR, 1));
			return "1× Nether Star";
		} else {
			profile.systemStatPoints += 7;
			return "MYTHIC JACKPOT: +7 Stat Points!";
		}
	}

	private static void deliverItemToPlayer(ServerWorld world, ServerPlayerEntity player, ItemStack stack) {
		if (stack.isEmpty()) return;
		ItemStack copy = stack.copy();
		player.getInventory().insertStack(copy);
		if (!copy.isEmpty()) {
			Block.dropStack(world, player.getBlockPos(), copy);
		}
		player.playerScreenHandler.sendContentUpdates();
	}

	private static long scaleGoldWithBonuses(PlayerProfile profile, long baseGold) {
		int extraLuk = Math.max(0, profile.statLuk - BASE_STAT_VALUE);
		int rank = getRankIndex(profile.systemLevel);
		double mult = 1.0 + extraLuk * 0.015 + rank * 0.05;
		return Math.max(1L, Math.round(baseGold * mult));
	}

	public static String getUrgentTitle(PlayerProfile profile) {
		return switch (profile.urgentQuestType) {
			case "BOSS" -> "Emergency: Slay " + profile.urgentTargetLabel;
			case "SURVIVE_LOW_HP" -> "Heart of Iron: Defy Death";
			case "HORDE" -> "Sudden Hunt: Cull the Pack";
			default -> "Urgent Quest";
		};
	}

	public static String getUrgentSubtitle(PlayerProfile profile) {
		return switch (profile.urgentQuestType) {
			case "BOSS" -> "Eliminate " + profile.urgentTargetLabel + " (" + profile.urgentProgress + "/" + profile.urgentGoal + ")";
			case "SURVIVE_LOW_HP" -> "Survive 45s or slay " + profile.urgentGoal + " hostiles (" + profile.urgentProgress + "/" + profile.urgentGoal + ")";
			case "HORDE" -> "Slay " + profile.urgentGoal + " nearby hostiles (" + profile.urgentProgress + "/" + profile.urgentGoal + ")";
			default -> "";
		};
	}

	private static ServerPlayerEntity resolveKillerPlayer(LivingEntity victim, DamageSource source) {
		if (source != null) {
			if (source.getAttacker() instanceof ServerPlayerEntity sp) {
				return sp;
			}
			if (source.getSource() instanceof ServerPlayerEntity sp) {
				return sp;
			}
		}
		if (victim.getPrimeAdversary() instanceof ServerPlayerEntity sp) {
			return sp;
		}
		return null;
	}

	private static boolean isBossEntity(LivingEntity entity) {
		return entity instanceof EnderDragonEntity
				|| entity instanceof WitherEntity
				|| entity instanceof WardenEntity
				|| entity instanceof ElderGuardianEntity
				|| (entity instanceof Monster && entity.getMaxHealth() >= 100.0F);
	}

	private static boolean isAnyOre(BlockState state) {
		if (state.isIn(BlockTags.COAL_ORES)
				|| state.isIn(BlockTags.IRON_ORES)
				|| state.isIn(BlockTags.GOLD_ORES)
				|| state.isIn(BlockTags.COPPER_ORES)
				|| state.isIn(BlockTags.DIAMOND_ORES)
				|| state.isIn(BlockTags.EMERALD_ORES)
				|| state.isIn(BlockTags.LAPIS_ORES)
				|| state.isIn(BlockTags.REDSTONE_ORES)
				|| state.isIn(C_ORES_TAG)
				|| state.isIn(FORGE_ORES_TAG)) {
			return true;
		}
		Block b = state.getBlock();
		if (b instanceof ExperienceDroppingBlock || b instanceof RedstoneOreBlock
				|| state.isOf(Blocks.ANCIENT_DEBRIS) || state.isOf(Blocks.GILDED_BLACKSTONE)
				|| state.isOf(Blocks.NETHER_QUARTZ_ORE) || state.isOf(Blocks.NETHER_GOLD_ORE)) {
			return true;
		}
		String path = Registries.BLOCK.getId(b).getPath();
		return path.endsWith("_ore") || path.startsWith("ore_") || path.contains("_ore_");
	}

	private static String toRoman(int n) {
		if (n <= 0) return "I";
		int[] vals = {100, 90, 50, 40, 10, 9, 5, 4, 1};
		String[] syms = {"C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
		StringBuilder sb = new StringBuilder();
		int v = Math.min(399, n);
		for (int i = 0; i < vals.length; i++) {
			while (v >= vals[i]) {
				sb.append(syms[i]);
				v -= vals[i];
			}
		}
		return sb.toString();
	}

	// =========================================================================
	// Snapshot & Live Packet Serialization
	// =========================================================================

	public static JsonObject buildSystemJson(MinecraftServer server, PlayerProfile p) {
		long ticks = server != null ? server.getTicks() : 0L;
		long timeOfDay = (server != null && server.getOverworld() != null) ? server.getOverworld().getTimeOfDay() : 0L;
		int dawnSecsLeft = (int) Math.max(0L, (24000L - (timeOfDay % 24000L)) / 20L);
		int urgentSecsLeft = (!p.urgentQuestType.isEmpty() && p.urgentEndTick > ticks)
				? (int) Math.ceil((p.urgentEndTick - ticks) / 20.0) : 0;
		int penaltySecsLeft = (p.penaltyEndTick > ticks)
				? (int) Math.ceil((p.penaltyEndTick - ticks) / 20.0) : 0;

		JsonObject s = new JsonObject();
		s.addProperty("awakened", p.systemAwakened);
		s.addProperty("enabled", p.systemEnabled);
		s.addProperty("penaltyEnabled", p.systemPenaltyEnabled);
		s.addProperty("pinHud", p.systemPinHud);
		s.addProperty("pinCat", p.systemPinnedCategory);
		s.addProperty("level", p.systemLevel);
		s.addProperty("exp", p.systemExp);
		s.addProperty("needExp", expNeededForLevel(p.systemLevel));
		s.addProperty("statPoints", p.systemStatPoints);
		s.addProperty("str", p.statStr);
		s.addProperty("vit", p.statVit);
		s.addProperty("agi", p.statAgi);
		s.addProperty("luk", p.statLuk);
		s.addProperty("coins", p.systemCoins);
		s.addProperty("blessedBoxes", p.systemBlessedBoxes);
		s.addProperty("sovereignBoxes", p.systemSovereignBoxes);
		s.addProperty("questsCleared", p.systemTotalQuestsCleared);
		s.addProperty("monstersSlain", p.systemTotalMonstersSlain);

		s.addProperty("dailyRun", p.dailyRunMeters);
		s.addProperty("dailyRunGoal", p.dailyRunGoal);
		s.addProperty("dailyKills", p.dailyMobKills);
		s.addProperty("dailyKillsGoal", p.dailyMobGoal);
		s.addProperty("dailyMine", p.dailyBlocksMined);
		s.addProperty("dailyMineGoal", p.dailyBlocksGoal);
		s.addProperty("dailyClaimed", p.dailyClaimed);
		s.addProperty("dawnSecsLeft", dawnSecsLeft);

		s.addProperty("mainChapter", p.mainChapter);
		s.addProperty("mainProgA", p.mainProgressA);
		s.addProperty("mainProgB", p.mainProgressB);

		s.addProperty("urgentType", p.urgentQuestType);
		s.addProperty("urgentTarget", p.urgentTargetLabel);
		s.addProperty("urgentProg", p.urgentProgress);
		s.addProperty("urgentGoal", p.urgentGoal);
		s.addProperty("urgentSecs", urgentSecsLeft);
		s.addProperty("penaltySecs", penaltySecsLeft);
		return s;
	}

	public static void sendLiveUpdate(
			ServerPlayerEntity player,
			PlayerProfile profile,
			String eventKind,
			String header,
			String title,
			String subtitle,
			int accentKind
	) {
		MinecraftServer server = player.getEntityWorld().getServer();
		JsonObject pkt = buildSystemJson(server, profile);
		pkt.addProperty("event", eventKind == null ? "" : eventKind);
		pkt.addProperty("header", header == null ? "" : header);
		pkt.addProperty("title", title == null ? "" : title);
		pkt.addProperty("subtitle", subtitle == null ? "" : subtitle);
		pkt.addProperty("accent", accentKind);
		HardcoreNetworking.sendSystemEvent(player, pkt.toString());
	}
}
