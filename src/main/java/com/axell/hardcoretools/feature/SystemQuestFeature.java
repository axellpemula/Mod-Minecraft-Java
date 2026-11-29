package com.axell.hardcoretools.feature;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.axell.hardcoretools.HardcoreToolsMod;
import com.axell.hardcoretools.network.HardcoreNetworking;
import com.axell.hardcoretools.state.HardcoreStateManager;
import com.axell.hardcoretools.state.PlayerProfile;
import com.axell.hardcoretools.state.PlayerProfile.ShadowSoldierEntry;
import com.google.gson.JsonArray;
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
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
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
import net.minecraft.entity.mob.AbstractSkeletonEntity;
import net.minecraft.entity.mob.BlazeEntity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.ElderGuardianEntity;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.entity.mob.WardenEntity;
import net.minecraft.entity.mob.WitherSkeletonEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.DamageTypeTags;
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

	public static final String SHADOW_SOLDIER_TAG = "hc_shadow_soldier";
	private static final String SHADOW_OWNER_PREFIX = "hc_owner:";
	private static final String SHADOW_UID_PREFIX = "hc_suid:";
	private static final String PENALTY_STALKER_TAG = "hc_penalty_stalker";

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
	private static final Identifier MOD_SHADOW_HP = Identifier.of(HardcoreToolsMod.MOD_ID, "shadow_soldier_hp");
	private static final Identifier MOD_SHADOW_ATK = Identifier.of(HardcoreToolsMod.MOD_ID, "shadow_soldier_atk");
	private static final Identifier MOD_SHADOW_SPD = Identifier.of(HardcoreToolsMod.MOD_ID, "shadow_soldier_spd");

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

	public record TitleDef(
			String id,
			String name,
			String bonusDesc,
			String secretHint
	) {
	}

	public record RuneDef(
			String id,
			String name,
			String desc,
			int unlockLevel,
			int cooldownSecs
	) {
	}

	public static final List<TitleDef> TITLE_DEFS = List.of(
			new TitleDef("awakened_one", "The Awakened One", "+12% System EXP Gain", "Awaken as a [Player]"),
			new TitleDef("wolf_slayer", "Night Beast Slayer", "+20% DMG vs Hostile Monsters", "Slay 25 Hostile Monsters"),
			new TitleDef("adversity", "One Who Overcame Adversity", "+30% DMG & Regen I below 40% HP", "Slay an enemy while below 35% HP"),
			new TitleDef("ore_sovereign", "Vein Sovereign", "+35% Gold Gain & +25% Mining Speed", "Mine 120 Blocks / Ores"),
			new TitleDef("calamity_slayer", "Calamity Slayer", "+22% Boss DMG & -15% Boss DMG Taken", "Slay any Apex Boss"),
			new TitleDef("monarch_of_shadows", "Monarch of Shadows", "+1 Max Shadow, +15% Arise & +25% Shadow DMG", "Extract 3 Shadows via « ARISE »"),
			new TitleDef("reaper", "Sovereign of Massacre", "Heal +2.5 HP & +1 Hunger on every Kill", "Slay 150 Hostile Monsters")
	);

	public static final List<RuneDef> RUNE_DEFS = List.of(
			new RuneDef("bloodlust", "Bloodlust", "14m Terror Aura: Slowness IV, Weakness II & Glowing (6s)", 1, 16),
			new RuneDef("quicksilver", "Quicksilver Dash", "Lightning dash burst + Speed III & Zero Fall DMG (5s)", 10, 7),
			new RuneDef("stealth", "Shadow Stealth", "8s True Invisibility + Aggro Wipe + 2.4× Ambush Crit", 18, 18),
			new RuneDef("rulers_authority", "Ruler's Authority", "Telekinetic Slam + Loot Vacuum (Sneak = Vortex Pull)", 25, 13)
	);

	public static final List<ShopEntry> SHOP_ITEMS = List.of(
			new ShopEntry("full_recovery", "Status Recovery", "Instantly restore 100% HP, Hunger & cleanse debuffs", "minecraft:potion", 1, 100L),
			new ShopEntry("stat_elixir", "Elixir of Awakening", "Permanently grants +2 Unspent Stat Points", "minecraft:experience_bottle", 1, 450L),
			new ShopEntry("rune_quicksilver", "Rune: Quicksilver", "Unlocks Active Skill « Quicksilver Dash » [X]", "minecraft:amethyst_shard", 1, 550L),
			new ShopEntry("rune_stealth", "Rune: Shadow Stealth", "Unlocks Active Skill « Shadow Stealth » [X]", "minecraft:echo_shard", 1, 720L),
			new ShopEntry("rune_rulers", "Rune: Ruler's Authority", "Unlocks Telekinetic Skill « Ruler's Authority » [X]", "minecraft:ender_eye", 1, 980L),
			new ShopEntry("blessed_box", "Blessed Mystery Box", "Random rare Hunter supply cache or Stat boost", "minecraft:ender_chest", 1, 380L),
			new ShopEntry("sovereign_box", "Sovereign Relic Box", "High-tier gacha: Netherite, Notch Apple, Rune or +7 SP", "minecraft:nether_star", 1, 1150L),
			new ShopEntry("golden_apples", "Golden Apple ×4", "4× Golden Apples delivered straight to inventory", "minecraft:golden_apple", 4, 240L),
			new ShopEntry("notch_apple", "Enchanted Golden Apple", "1× Forbidden Golden Apple of the Rulers", "minecraft:enchanted_golden_apple", 1, 900L),
			new ShopEntry("totem", "Totem of Undying", "1× Emergency life-saving talisman", "minecraft:totem_of_undying", 1, 700L),
			new ShopEntry("diamonds", "Diamond Cache ×8", "8× Pure Diamonds condensed from Dungeon mana", "minecraft:diamond", 8, 500L),
			new ShopEntry("reroll_daily", "Daily Reset Ticket", "Reset today's Daily Quest so you can earn rewards again", "minecraft:clock", 1, 200L)
	);

	private static final class AriseSoul {
		final String soulId;
		final String entityTypeId;
		final String mobName;
		final String grade;
		final Vec3d pos;
		final String dimId;
		int attemptsLeft;
		int chancePct;
		final long expireTick;

		AriseSoul(
				String soulId,
				String entityTypeId,
				String mobName,
				String grade,
				Vec3d pos,
				String dimId,
				int attemptsLeft,
				int chancePct,
				long expireTick
		) {
			this.soulId = soulId;
			this.entityTypeId = entityTypeId;
			this.mobName = mobName;
			this.grade = grade;
			this.pos = pos;
			this.dimId = dimId;
			this.attemptsLeft = attemptsLeft;
			this.chancePct = chancePct;
			this.expireTick = expireTick;
		}
	}

	private static final class RuntimeTracker {
		Vec3d lastPos = null;
		String lastDim = "";
		double distanceBuffer = 0.0;
		long lastProgressPacketTick = 0L;

		// Rune Skill runtime states
		long runeCooldownEndTick = 0L;
		long noFallUntilTick = 0L;
		long stealthAmbushUntilTick = 0L;

		// Shadow Extraction & Shadow Army runtime tracking
		final List<AriseSoul> ariseSouls = new ArrayList<>();
		final Map<String, UUID> activeShadowEntities = new HashMap<>(); // ShadowSoldierEntry.uid -> MobEntity UUID
		final Map<String, Long> shadowRegenReadyTick = new HashMap<>(); // ShadowSoldierEntry.uid -> tick ready
		UUID lastAttackedEnemyUuid = null;
		long lastAttackedEnemyTick = 0L;
	}

	private static final Map<UUID, RuntimeTracker> TRACKERS = new HashMap<>();

	private SystemQuestFeature() {
	}

	public static boolean isSystemActive(PlayerProfile p) {
		return p != null && p.systemMasterEnabled && p.systemAwakened && p.systemEnabled;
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
		if (!profile.systemMasterEnabled) {
			sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
			return;
		}
		if (!profile.systemAwakened) {
			if (profile.systemAwakenCountdownSecs <= 0) {
				profile.systemAwakenCountdownSecs = 18 + player.getEntityWorld().random.nextInt(48);
				HardcoreStateManager.save(server);
			}
			sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
		} else if (profile.systemEnabled) {
			ensureStarterUnlocks(profile);
			ensureDailyInitialized(server, player, profile, false);
			sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
		}
	}

	public static void onPlayerDisconnect(MinecraftServer server, UUID uuid) {
		RuntimeTracker tr = TRACKERS.remove(uuid);
		if (tr != null && server != null) {
			despawnPlayerShadows(server, tr);
		}
	}

	public static void onPlayerDisconnect(UUID uuid) {
		TRACKERS.remove(uuid);
	}

	public static boolean shouldCancelQuicksilverFallDamage(ServerPlayerEntity player, DamageSource source) {
		if (player == null || source == null || !source.isIn(DamageTypeTags.IS_FALL)) {
			return false;
		}
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null) return false;
		RuntimeTracker tracker = TRACKERS.get(player.getUuid());
		return tracker != null && server.getTicks() <= tracker.noFallUntilTick;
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

	public static int getMaxShadowCapacity(PlayerProfile p) {
		int base = 3 + (getRankIndex(p.systemLevel) / 2); // 3 at E/D, 4 at C/B, 5 at A/S, 6 at National/Monarch
		if ("monarch_of_shadows".equals(p.activeTitleId) && p.unlockedTitles.contains("monarch_of_shadows")) {
			base += 1;
		}
		return Math.min(8, base);
	}

	public static TitleDef getTitleDef(String id) {
		for (TitleDef d : TITLE_DEFS) {
			if (d.id().equals(id)) return d;
		}
		return TITLE_DEFS.get(0);
	}

	public static RuneDef getRuneDef(String id) {
		for (RuneDef r : RUNE_DEFS) {
			if (r.id().equals(id)) return r;
		}
		return RUNE_DEFS.get(0);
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
		int shadowScore = p.shadowArmy != null ? p.shadowArmy.size() * 140 : 0;
		return 100 + p.systemLevel * 45 + strScore + vitScore + agiScore + lukScore + getRankIndex(p.systemLevel) * 250 + shadowScore;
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

	// =========================================================================
	// Server Tick (1 Hz = every 20 ticks)
	// =========================================================================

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

			// Master Switch OFF -> 100% Pure Vanilla Mode
			if (!profile.systemMasterEnabled) {
				RuntimeTracker tr = TRACKERS.get(player.getUuid());
				if (tr != null && (!tr.activeShadowEntities.isEmpty() || !tr.ariseSouls.isEmpty())) {
					despawnPlayerShadows(server, tr);
					tr.ariseSouls.clear();
				}
				continue;
			}

			if (!profile.systemAwakened) {
				if (!player.isAlive()) continue;
				if (profile.systemAwakenCountdownSecs <= 0) {
					profile.systemAwakenCountdownSecs = 18 + player.getEntityWorld().random.nextInt(48);
					dirtySave = true;
				} else {
					profile.systemAwakenCountdownSecs--;
					dirtySave = true;
					if (profile.systemAwakenCountdownSecs <= 0) {
						profile.systemAwakenCountdownSecs = 45 + player.getEntityWorld().random.nextInt(55);
						triggerSuddenAwakeningPrompt(player, profile);
					}
				}
				continue;
			}

			if (!profile.systemEnabled) {
				RuntimeTracker tr = TRACKERS.get(player.getUuid());
				if (tr != null && !tr.activeShadowEntities.isEmpty()) {
					despawnPlayerShadows(server, tr);
				}
				continue;
			}

			ensureStarterUnlocks(profile);

			RuntimeTracker tracker = TRACKERS.computeIfAbsent(player.getUuid(), k -> new RuntimeTracker());
			ServerWorld world = player.getEntityWorld();
			String dimId = world.getRegistryKey().getValue().toString();
			boolean progressChanged = false;

			// Active Title Passive: « One Who Overcame Adversity » -> Regeneration I below 40% HP
			if ("adversity".equals(profile.activeTitleId)
					&& profile.unlockedTitles.contains("adversity")
					&& player.getHealth() <= player.getMaxHealth() * 0.40F
					&& !player.hasStatusEffect(StatusEffects.REGENERATION)) {
				player.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 50, 0, true, false, true));
			}

			// Prune expired « ARISE » souls
			if (!tracker.ariseSouls.isEmpty()) {
				int before = tracker.ariseSouls.size();
				tracker.ariseSouls.removeIf(s -> ticks >= s.expireTick);
				if (tracker.ariseSouls.size() != before) {
					progressChanged = true;
				}
			}

			// Maintain / AI-tick summoned Shadow Soldiers!
			if (maintainShadowArmy(server, world, player, profile, tracker, ticks)) {
				progressChanged = true;
			}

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

			// 2. Track real horizontal movement distance
			Vec3d pos = player.getEntityPos();
			if (tracker.lastPos != null && dimId.equals(tracker.lastDim)) {
				double dx = pos.x - tracker.lastPos.x;
				double dz = pos.z - tracker.lastPos.z;
				double horiz = Math.hypot(dx, dz);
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
			if (profile.mainChapter == 5 && profile.mainProgressA == 0 && World.NETHER.equals(world.getRegistryKey())) {
				profile.mainProgressA = 1;
				dirtySave = true;
				progressChanged = true;
				if (isMainScenarioComplete(profile)) {
					notifyMainReadyToClaim(player, profile);
				}
			}

			// 4. Active Penalty Survival Trial
			if (profile.penaltyEndTick > 0L) {
				if (!profile.systemPenaltyEnabled || player.isCreative()) {
					profile.penaltyEndTick = 0L;
					clearPenaltyStalkers(world, player);
					dirtySave = true;
					progressChanged = true;
				} else if (ticks >= profile.penaltyEndTick) {
					profile.penaltyEndTick = 0L;
					clearPenaltyStalkers(world, player);
					long bonusGold = scaleGoldWithBonuses(profile, 220L);
					profile.systemCoins += bonusGold;
					profile.systemStatPoints += 2;
					grantSystemExp(player, profile, 180, false);
					dirtySave = true;
					progressChanged = true;
					world.playSound(null, player.getX(), player.getY(), player.getZ(),
							SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.85F, 1.2F);
					sendLiveUpdate(player, profile, "quest_done",
							"[ PENALTY ZONE SURVIVED ]",
							"Trial Endured — +" + bonusGold + "G & +2 Stat Points",
							"You defied the System's punishment and grew stronger.",
							ACCENT_EMERALD);
				} else {
					player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 45, 0, true, false, true));
					player.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 50, 0, true, false, true));
					maintainPenaltyStalkers(world, player);
					progressChanged = true;
				}
			}

			// 5. Active Urgent / Sudden Quest
			if (!profile.urgentQuestType.isEmpty()) {
				if (ticks >= profile.urgentEndTick) {
					if ("SURVIVE_LOW_HP".equals(profile.urgentQuestType) && player.isAlive()) {
						completeUrgentQuest(player, profile);
					} else {
						String expiredTitle = getUrgentTitle(profile);
						profile.urgentQuestType = "";
						profile.urgentTargetLabel = "";
						profile.urgentProgress = 0;
						profile.urgentEndTick = 0L;
						sendLiveUpdate(player, profile, "urgent_end",
								"[ URGENT QUEST EXPIRED ]",
								expiredTitle,
								"The dungeon anomaly faded back into the void.",
								ACCENT_CYAN);
					}
					dirtySave = true;
					progressChanged = true;
				} else {
					progressChanged = true;
				}
			} else if (ticks >= profile.urgentCooldownEndTick && !player.isCreative() && (ticks % 60L == 0L)) {
				List<HostileEntity> nearbyHostiles = world.getEntitiesByClass(
						HostileEntity.class,
						player.getBoundingBox().expand(18.0),
						e -> e.isAlive()
								&& !e.getCommandTags().contains(PENALTY_STALKER_TAG)
								&& !e.getCommandTags().contains(SHADOW_SOLDIER_TAG)
				);
				if (nearbyHostiles.size() >= 5) {
					int goal = Math.min(10, Math.max(5, nearbyHostiles.size()));
					triggerUrgentQuest(player, profile, "HORDE", "Hostile Pack", goal, 20L * 95L, ticks);
					dirtySave = true;
					progressChanged = true;
				}
			}

			if (progressChanged && (ticks - tracker.lastProgressPacketTick >= 20L)) {
				tracker.lastProgressPacketTick = ticks;
				sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
			}
		}

		if (dirtySave) {
			HardcoreStateManager.save(server);
		}
	}

	// =========================================================================
	// Entity Death -> EXP, Gold, Quests, Secret Titles & « ARISE » Shadow Soul!
	// =========================================================================

	private static void onLivingEntityDied(LivingEntity entity, DamageSource source) {
		if (entity == null || entity instanceof ServerPlayerEntity) {
			return;
		}
		// If one of our Shadow Soldiers fell in battle, put it on a 15s Mana Regen timer!
		if (entity.getCommandTags().contains(SHADOW_SOLDIER_TAG)) {
			handleShadowSoldierFallen(entity);
			return;
		}
		if (entity.getCommandTags().contains(PENALTY_STALKER_TAG)) {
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
		if (!isSystemActive(profile)) {
			return;
		}

		boolean isBoss = isBossEntity(entity);
		boolean isHostile = isBoss || entity instanceof Monster || entity instanceof HostileEntity;
		if (!isHostile) {
			return;
		}

		// Credit kill to attacking Shadow Soldier if a Shadow dealt the final blow
		creditShadowKillIfApplicable(source, profile);

		profile.systemTotalMonstersSlain++;
		boolean wasDailyDone = isDailyComplete(profile);
		boolean wasMainDone = isMainScenarioComplete(profile);

		// Active Title Passive: « Sovereign of Massacre » -> +2.5 HP & +1 Hunger on kill
		if ("reaper".equals(profile.activeTitleId) && profile.unlockedTitles.contains("reaper")) {
			killer.setHealth(Math.min(killer.getMaxHealth(), killer.getHealth() + 2.5F));
			killer.getHungerManager().setFoodLevel(Math.min(20, killer.getHungerManager().getFoodLevel() + 1));
		}

		// 1. Hunter EXP & System Gold drop
		int baseExp = isBoss
				? (int) MathHelper.clamp(280 + entity.getMaxHealth() * 1.6F, 350, 1500)
				: (int) MathHelper.clamp(6 + entity.getMaxHealth() * 0.45F, 8, 55);
		long baseGold = isBoss
				? (long) MathHelper.clamp(220 + entity.getMaxHealth() * 1.2F, 250, 1200)
				: (long) MathHelper.clamp(2 + entity.getMaxHealth() * 0.18F, 2, 24);
		long finalGold = scaleGoldWithBonuses(profile, baseGold);
		profile.systemCoins += finalGold;
		boolean leveledUp = grantSystemExp(killer, profile, baseExp, true);

		// 2. Spawn Extractable « ARISE » Shadow Soul above fallen MobEntity (excluding self-exploding Creepers & Ender Dragon)
		if (entity instanceof MobEntity && !(entity instanceof CreeperEntity) && !(entity instanceof EnderDragonEntity)) {
			spawnAriseSoulForMonarch(killer, profile, (MobEntity) entity, isBoss, server.getTicks());
		}

		// 3. Check Secret Achievement Titles!
		boolean unlockedSecretTitle = false;
		if (profile.systemTotalMonstersSlain >= 25) {
			unlockedSecretTitle |= unlockTitleIfAbsent(killer, profile, "wolf_slayer", true);
		}
		if (profile.systemTotalMonstersSlain >= 150) {
			unlockedSecretTitle |= unlockTitleIfAbsent(killer, profile, "reaper", true);
		}
		if (killer.getHealth() <= killer.getMaxHealth() * 0.35F) {
			unlockedSecretTitle |= unlockTitleIfAbsent(killer, profile, "adversity", true);
		}
		if (isBoss || entity instanceof RavagerEntity || entity instanceof EvokerEntity) {
			unlockedSecretTitle |= unlockTitleIfAbsent(killer, profile, "calamity_slayer", true);
		}

		// 4. Daily Quest Kill Objective
		if (profile.dailyMobKills < profile.dailyMobGoal) {
			profile.dailyMobKills = Math.min(profile.dailyMobGoal, profile.dailyMobKills + 1);
		}

		// 5. Main Scenario Kill Objectives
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

		// 6. Urgent Quest Kill Objectives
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
		} else if (!urgentCompletedNow && !leveledUp && !unlockedSecretTitle) {
			sendLiveUpdate(killer, profile, "", "", "", "", ACCENT_CYAN);
		}
	}

	// =========================================================================
	// Block Broken -> Daily, Main Scenario & « Vein Sovereign » Secret Title
	// =========================================================================

	public static void onBlockBroken(ServerWorld world, ServerPlayerEntity player, BlockPos pos, BlockState state) {
		if (player == null || world == null || state == null || player.isCreative() || player.isSpectator()) {
			return;
		}
		MinecraftServer server = world.getServer();
		if (server == null) return;
		PlayerProfile profile = HardcoreStateManager.getProfile(player);
		if (!isSystemActive(profile)) {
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

		profile.systemTotalBlocksMined++;
		boolean unlockedMiningTitle = false;
		if (profile.systemTotalBlocksMined >= 120) {
			unlockedMiningTitle = unlockTitleIfAbsent(player, profile, "ore_sovereign", true);
			if (unlockedMiningTitle) {
				applyHunterAttributes(player, profile);
				changed = true;
			}
		}

		if (profile.dailyBlocksMined < profile.dailyBlocksGoal) {
			profile.dailyBlocksMined = Math.min(profile.dailyBlocksGoal, profile.dailyBlocksMined + 1);
			changed = true;
		}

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
		} else if (!unlockedMiningTitle) {
			RuntimeTracker tracker = TRACKERS.computeIfAbsent(player.getUuid(), k -> new RuntimeTracker());
			long nowTick = server.getTicks();
			if (nowTick - tracker.lastProgressPacketTick >= 10L) {
				tracker.lastProgressPacketTick = nowTick;
				sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
			}
		}
	}

	// =========================================================================
	// Combat Damage Hooks (Stats, Titles, Stealth Ambush, Shadow Target & Urgent)
	// =========================================================================

	public static float modifyOutgoingDamage(ServerPlayerEntity player, LivingEntity target, DamageSource source, float amount) {
		if (player == null || target == null || amount <= 0.0F) {
			return amount;
		}
		PlayerProfile profile = HardcoreStateManager.getProfile(player);
		if (!isSystemActive(profile)) {
			return amount;
		}

		MinecraftServer server = player.getEntityWorld().getServer();
		long nowTick = server != null ? server.getTicks() : 0L;
		RuntimeTracker tracker = TRACKERS.computeIfAbsent(player.getUuid(), k -> new RuntimeTracker());

		// Direct Shadow Army focus onto whichever enemy the Monarch attacks!
		if (!(target instanceof PlayerEntity) && !target.getCommandTags().contains(SHADOW_SOLDIER_TAG)) {
			tracker.lastAttackedEnemyUuid = target.getUuid();
			tracker.lastAttackedEnemyTick = nowTick;
		}

		float modified = amount;
		boolean isBoss = isBossEntity(target);

		// Ranged / Projectile bonus from STR
		if (source.getSource() instanceof ProjectileEntity) {
			int extraStr = Math.max(0, profile.statStr - BASE_STAT_VALUE);
			modified *= (1.0F + extraStr * 0.012F);
		}

		// Active Secret Title Damage Bonuses
		String title = profile.activeTitleId;
		if ("wolf_slayer".equals(title) && profile.unlockedTitles.contains("wolf_slayer")
				&& !isBoss && (target instanceof Monster || target instanceof HostileEntity)) {
			modified *= 1.20F;
		} else if ("adversity".equals(title) && profile.unlockedTitles.contains("adversity")
				&& player.getHealth() <= player.getMaxHealth() * 0.40F) {
			modified *= 1.30F;
		} else if ("calamity_slayer".equals(title) && profile.unlockedTitles.contains("calamity_slayer")
				&& isBoss) {
			modified *= 1.22F;
		}

		// Shadow Stealth Ambush Critical Strike (2.4x Damage!)
		if (tracker.stealthAmbushUntilTick > nowTick) {
			tracker.stealthAmbushUntilTick = 0L;
			player.removeStatusEffect(StatusEffects.INVISIBILITY);
			modified *= 2.40F;
			ServerWorld world = player.getEntityWorld();
			world.spawnParticles(ParticleTypes.SCULK_SOUL, target.getX(), target.getBodyY(0.5), target.getZ(), 14, 0.3, 0.4, 0.3, 0.05);
			playServerSound(world, player, "entity.player.attack.crit", 1.0F, 0.78F);
		}

		// LUK System Critical Hit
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
		if (isBoss && profile.urgentQuestType.isEmpty() && server != null && nowTick >= profile.urgentCooldownEndTick) {
			triggerUrgentQuest(player, profile, "BOSS", target.getName().getString(), 1, 20L * 300L, nowTick);
			HardcoreStateManager.save(server);
		}
		return modified;
	}

	public static float modifyIncomingDamageAndTriggerUrgent(ServerPlayerEntity victim, DamageSource source, float amount) {
		if (victim == null || amount <= 0.0F) {
			return amount;
		}
		PlayerProfile profile = HardcoreStateManager.getProfile(victim);
		if (!profile.systemMasterEnabled) {
			return amount;
		}
		if (!profile.systemAwakened) {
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

		int rankIdx = getRankIndex(profile.systemLevel);
		float rankReduction = rankIdx * 0.02F;
		float finalAmount = amount * (1.0F - rankReduction);

		Entity attacker = source != null ? source.getAttacker() : null;
		if (attacker instanceof LivingEntity livingAttacker) {
			if ("calamity_slayer".equals(profile.activeTitleId)
					&& profile.unlockedTitles.contains("calamity_slayer")
					&& isBossEntity(livingAttacker)) {
				finalAmount *= 0.85F;
			}
			if (profile.urgentQuestType.isEmpty() && !victim.isCreative()) {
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
		}
		return finalAmount;
	}

	// =========================================================================
	// Interactive Actions ([J] Hologram, [Z] Arise, [X] Rune Skill, [H] Dashboard)
	// =========================================================================

	public static String handleAction(ServerPlayerEntity player, PlayerProfile profile, String action, JsonObject obj) {
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null) return "";
		ServerWorld world = player.getEntityWorld();

		// Master Switch Action (always allowed from Dashboard [H]!)
		if ("system_toggle_master".equals(action)) {
			profile.systemMasterEnabled = !profile.systemMasterEnabled;
			RuntimeTracker tracker = TRACKERS.get(player.getUuid());
			if (!profile.systemMasterEnabled) {
				if (tracker != null) {
					despawnPlayerShadows(server, tracker);
					tracker.ariseSouls.clear();
				}
				if (profile.penaltyEndTick > 0L) {
					clearPenaltyStalkers(world, player);
					profile.penaltyEndTick = 0L;
				}
			}
			applyHunterAttributes(player, profile);
			HardcoreStateManager.save(server);
			sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
			return "System Quest Feature: " + (profile.systemMasterEnabled ? "ENABLED" : "DISABLED (Pure Vanilla)");
		}

		if (!profile.systemMasterEnabled) {
			return "System Quest sedang OFF (Nyalakan di Dashboard [H] → System Quest)";
		}

		switch (action) {
			case "system_awaken" -> {
				if (!profile.systemAwakened) {
					profile.systemAwakened = true;
					profile.systemAwakenCountdownSecs = 0;
					profile.systemEnabled = true;
					profile.systemCoins = Math.max(profile.systemCoins, 150L);
					profile.systemStatPoints += 5;
					profile.systemBlessedBoxes += 1;
					ensureStarterUnlocks(profile);
					ensureDailyInitialized(server, player, profile, true);
					applyHunterAttributes(player, profile);
					grantFullStatusRecovery(player);
					HardcoreStateManager.save(server);
					world.playSound(null, player.getX(), player.getY(), player.getZ(),
							SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.9F, 1.15F);
					sendLiveUpdate(player, profile, "awaken",
							"[ ! ] SYSTEM AWAKENED",
							"Welcome, [Player] " + player.getName().getString(),
							"Unlocked Skill « Bloodlust » [X] · Press [J] for System!",
							ACCENT_CYAN);
				} else {
					profile.systemEnabled = true;
					ensureStarterUnlocks(profile);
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
				if (!profile.systemEnabled) {
					RuntimeTracker tr = TRACKERS.get(player.getUuid());
					if (tr != null) despawnPlayerShadows(server, tr);
					if (profile.penaltyEndTick > 0L) {
						clearPenaltyStalkers(world, player);
						profile.penaltyEndTick = 0L;
					}
				}
				applyHunterAttributes(player, profile);
				HardcoreStateManager.save(server);
				sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
				return "System Active: " + (profile.systemEnabled ? "ON" : "PAUSED");
			}
			case "system_toggle_penalty" -> {
				profile.systemPenaltyEnabled = !profile.systemPenaltyEnabled;
				if (!profile.systemPenaltyEnabled && profile.penaltyEndTick > 0L) {
					clearPenaltyStalkers(world, player);
					profile.penaltyEndTick = 0L;
				}
				HardcoreStateManager.save(server);
				sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
				return "Penalty Zone Trial: " + (profile.systemPenaltyEnabled ? "ON" : "OFF");
			}
			case "system_toggle_pin_hud" -> {
				profile.systemPinHud = !profile.systemPinHud;
				HardcoreStateManager.save(server);
				sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
				return "3D Quest Tracker: " + (profile.systemPinHud ? "PINNED" : "HIDDEN");
			}
			case "system_set_pin_cat" -> {
				int cat = obj.has("cat") ? obj.get("cat").getAsInt() : 0;
				profile.systemPinnedCategory = MathHelper.clamp(cat, 0, 3);
				profile.systemPinHud = true;
				HardcoreStateManager.save(server);
				sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
				return "";
			}
			case "system_alloc_stat", "system_add_stat" -> {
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
					sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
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
					sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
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
				String boxKind = obj.has("kind") ? obj.get("kind").getAsString()
						: (obj.has("tier") ? obj.get("tier").getAsString() : "blessed");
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
							"Delivered directly to your Hunter arsenal!",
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
			case "system_shop_buy", "system_buy" -> {
				String itemId = obj.has("id") ? obj.get("id").getAsString()
						: (obj.has("item") ? obj.get("item").getAsString() : "");
				ShopEntry shopEntry = SHOP_ITEMS.stream().filter(s -> s.id().equals(itemId)).findFirst().orElse(null);
				if (shopEntry == null || profile.systemCoins < shopEntry.price()) {
					playServerSound(world, player, "block.note_block.bass", 0.7F, 0.75F);
					return "Insufficient System Gold";
				}
				// Prevent buying an already-unlocked Rune Stone!
				if ("rune_quicksilver".equals(itemId) && profile.unlockedRunes.contains("quicksilver")) {
					return "Skill « Quicksilver Dash » already unlocked!";
				}
				if ("rune_stealth".equals(itemId) && profile.unlockedRunes.contains("stealth")) {
					return "Skill « Shadow Stealth » already unlocked!";
				}
				if ("rune_rulers".equals(itemId) && profile.unlockedRunes.contains("rulers_authority")) {
					return "Skill « Ruler's Authority » already unlocked!";
				}

				profile.systemCoins -= shopEntry.price();
				switch (shopEntry.id()) {
					case "full_recovery" -> grantFullStatusRecovery(player);
					case "stat_elixir" -> profile.systemStatPoints += 2;
					case "rune_quicksilver" -> unlockRuneAndEquip(player, profile, "quicksilver", true);
					case "rune_stealth" -> unlockRuneAndEquip(player, profile, "stealth", true);
					case "rune_rulers" -> unlockRuneAndEquip(player, profile, "rulers_authority", true);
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
				sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
				return "Purchased: " + shopEntry.name();
			}
			case "system_equip_title" -> {
				String titleId = obj.has("id") ? obj.get("id").getAsString() : "";
				if (profile.unlockedTitles.contains(titleId)) {
					profile.activeTitleId = titleId;
					applyHunterAttributes(player, profile);
					HardcoreStateManager.save(server);
					playServerSound(world, player, "block.amethyst_block.chime", 0.85F, 1.35F);
					sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
					return "Equipped Title: « " + getTitleDef(titleId).name() + " »";
				}
				return "";
			}
			case "system_equip_rune" -> {
				String runeId = obj.has("id") ? obj.get("id").getAsString() : "";
				if (profile.unlockedRunes.contains(runeId)) {
					profile.equippedRuneId = runeId;
					HardcoreStateManager.save(server);
					playServerSound(world, player, "block.enchantment_table.use", 0.8F, 1.3F);
					sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
					return "Equipped Skill [X]: « " + getRuneDef(runeId).name() + " »";
				}
				return "";
			}
			case "system_arise_key" -> {
				if (!isSystemActive(profile)) return "";
				return handleAriseOrToggleShadows(server, world, player, profile);
			}
			case "system_toggle_shadows" -> {
				if (!isSystemActive(profile)) return "";
				return toggleShadowArmySummon(server, world, player, profile);
			}
			case "system_dismiss_shadow" -> {
				String uid = obj.has("uid") ? obj.get("uid").getAsString() : "";
				if (!uid.isBlank()) {
					RuntimeTracker tracker = TRACKERS.get(player.getUuid());
					if (tracker != null) {
						UUID entUuid = tracker.activeShadowEntities.remove(uid);
						tracker.shadowRegenReadyTick.remove(uid);
						if (entUuid != null) {
							Entity ent = world.getEntityAnyDimension(entUuid);
							if (ent != null) ent.discard();
						}
					}
					profile.shadowArmy.removeIf(s -> uid.equals(s.uid));
					HardcoreStateManager.save(server);
					sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
				}
				return "";
			}
			case "system_cast_skill" -> {
				if (!isSystemActive(profile)) return "";
				return castEquippedRuneSkill(server, world, player, profile);
			}
			default -> {
				return "";
			}
		}
	}

	// =========================================================================
	// #1: Shadow Extraction (« ARISE ») & Shadow Army Engine
	// =========================================================================

	private static void spawnAriseSoulForMonarch(
			ServerPlayerEntity killer,
			PlayerProfile profile,
			MobEntity slain,
			boolean isBoss,
			long nowTick
	) {
		Identifier typeId = Registries.ENTITY_TYPE.getId(slain.getType());
		if (typeId == null) return;

		RuntimeTracker tracker = TRACKERS.computeIfAbsent(killer.getUuid(), k -> new RuntimeTracker());
		while (tracker.ariseSouls.size() >= 4) {
			tracker.ariseSouls.remove(0);
		}

		String grade;
		if (isBoss) {
			grade = "Commander";
		} else if (slain.getMaxHealth() >= 45.0F || slain instanceof WitherSkeletonEntity || slain instanceof BlazeEntity) {
			grade = "Knight";
		} else if (slain.getMaxHealth() >= 26.0F) {
			grade = "Elite";
		} else {
			grade = "Normal";
		}

		int baseChance = isBoss ? 42 : ("Knight".equals(grade) ? 55 : 68);
		int rankBonus = getRankIndex(profile.systemLevel) * 4;
		int lukBonus = Math.max(0, profile.statLuk - BASE_STAT_VALUE) / 3;
		int titleBonus = ("monarch_of_shadows".equals(profile.activeTitleId)
				&& profile.unlockedTitles.contains("monarch_of_shadows")) ? 15 : 0;
		int chancePct = MathHelper.clamp(baseChance + rankBonus + lukBonus + titleBonus, 30, 96);

		String cleanName = slain.getType().getName().getString();
		String dimId = killer.getEntityWorld().getRegistryKey().getValue().toString();
		AriseSoul soul = new AriseSoul(
				UUID.randomUUID().toString().substring(0, 8),
				typeId.toString(),
				cleanName,
				grade,
				slain.getEntityPos(),
				dimId,
				3,
				chancePct,
				nowTick + 20L * 16L
		);
		tracker.ariseSouls.add(soul);
	}

	private static String handleAriseOrToggleShadows(
			MinecraftServer server,
			ServerWorld world,
			ServerPlayerEntity player,
			PlayerProfile profile
	) {
		RuntimeTracker tracker = TRACKERS.computeIfAbsent(player.getUuid(), k -> new RuntimeTracker());
		long nowTick = server.getTicks();
		tracker.ariseSouls.removeIf(s -> nowTick >= s.expireTick);

		String dimId = world.getRegistryKey().getValue().toString();
		Vec3d pPos = player.getEntityPos();

		AriseSoul nearest = null;
		double bestDistSq = 10.5D * 10.5D;
		for (AriseSoul s : tracker.ariseSouls) {
			if (!dimId.equals(s.dimId)) continue;
			double dSq = pPos.squaredDistanceTo(s.pos);
			if (dSq <= bestDistSq) {
				bestDistSq = dSq;
				nearest = s;
			}
		}

		// If no fallen monster soul is nearby -> Toggle Summon / Recall Shadow Army!
		if (nearest == null) {
			return toggleShadowArmySummon(server, world, player, profile);
		}

		int maxCap = getMaxShadowCapacity(profile);
		if (profile.shadowArmy.size() >= maxCap) {
			playServerSound(world, player, "block.note_block.bass", 0.75F, 0.72F);
			player.sendMessage(
					Text.literal("« ARISE » Army Full (" + maxCap + "/" + maxCap + ") — Dismiss a shadow in [J] → SHADOWS!")
							.formatted(Formatting.RED),
					true
			);
			return "";
		}

		boolean success = world.random.nextInt(100) < nearest.chancePct;
		if (success) {
			tracker.ariseSouls.remove(nearest);
			String uid = UUID.randomUUID().toString().substring(0, 8);
			ShadowSoldierEntry entry = new ShadowSoldierEntry(uid, nearest.entityTypeId, nearest.mobName, nearest.grade);
			profile.shadowArmy.add(entry);
			profile.shadowsSummoned = true;
			profile.systemTotalShadowsExtracted++;

			// Spawn the newly extracted Shadow Soldier right at the fallen corpse!
			spawnShadowSoldierEntity(world, player, profile, tracker, entry, nearest.pos);

			world.spawnParticles(ParticleTypes.SCULK_SOUL, nearest.pos.x, nearest.pos.y + 0.8, nearest.pos.z,
					18, 0.35, 0.55, 0.35, 0.04);
			playServerSound(world, player, "block.beacon.power_select", 0.95F, 0.72F);
			playServerSound(world, player, "block.end_portal_frame.fill", 0.90F, 0.85F);

			if (profile.systemTotalShadowsExtracted >= 3) {
				unlockTitleIfAbsent(player, profile, "monarch_of_shadows", true);
			}
			HardcoreStateManager.save(server);
			sendLiveUpdate(player, profile, "shadow_arise",
					"[ « ARISE! » EXTRACTION SUCCESS ]",
					"Shadow " + entry.name + " [" + entry.grade + "]",
					"Shadow Army: " + profile.shadowArmy.size() + " / " + getMaxShadowCapacity(profile) + " Soldiers",
					ACCENT_MONARCH_VIOLET);
		} else {
			nearest.attemptsLeft--;
			world.spawnParticles(ParticleTypes.SMOKE, nearest.pos.x, nearest.pos.y + 0.6, nearest.pos.z,
					10, 0.25, 0.35, 0.25, 0.02);
			playServerSound(world, player, "block.respawn_anchor.deplete", 0.75F, 0.65F);
			if (nearest.attemptsLeft <= 0) {
				tracker.ariseSouls.remove(nearest);
				player.sendMessage(
						Text.literal("« Extraction Failed » Roh bayangan " + nearest.mobName + " lenyap ke dalam kehampaan.")
								.formatted(Formatting.GRAY),
						true
				);
			} else {
				player.sendMessage(
						Text.literal("« ARISE... » Gagal mengekstrak bayangan! (" + nearest.attemptsLeft + " kesempatan tersisa)")
								.formatted(Formatting.LIGHT_PURPLE),
						true
				);
			}
			sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
		}
		return "";
	}

	private static String toggleShadowArmySummon(
			MinecraftServer server,
			ServerWorld world,
			ServerPlayerEntity player,
			PlayerProfile profile
	) {
		if (profile.shadowArmy.isEmpty()) {
			playServerSound(world, player, "block.note_block.bass", 0.65F, 0.85F);
			player.sendMessage(
					Text.literal("« SHADOW » Belum ada pasukan bayangan — Bunuh monster lalu tekan [Z] pada rohnya!")
							.formatted(Formatting.DARK_AQUA),
					true
			);
			return "";
		}
		RuntimeTracker tracker = TRACKERS.computeIfAbsent(player.getUuid(), k -> new RuntimeTracker());
		profile.shadowsSummoned = !profile.shadowsSummoned;
		if (profile.shadowsSummoned) {
			maintainShadowArmy(server, world, player, profile, tracker, server.getTicks());
			playServerSound(world, player, "block.beacon.activate", 0.80F, 0.72F);
			player.sendMessage(
					Text.literal("« COME FORTH » Pasukan Bayangan bangkit (" + profile.shadowArmy.size() + " prajurit)!")
							.formatted(Formatting.LIGHT_PURPLE),
					true
			);
		} else {
			despawnPlayerShadows(server, tracker);
			world.spawnParticles(ParticleTypes.SCULK_SOUL, player.getX(), player.getY() + 0.3, player.getZ(),
					10, 0.4, 0.2, 0.4, 0.02);
			playServerSound(world, player, "block.beacon.deactivate", 0.75F, 0.80F);
			player.sendMessage(
					Text.literal("« RETURN » Pasukan Bayangan kembali masuk ke dalam bayanganmu.")
							.formatted(Formatting.GRAY),
					true
			);
		}
		HardcoreStateManager.save(server);
		sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
		return "";
	}

	private static boolean maintainShadowArmy(
			MinecraftServer server,
			ServerWorld world,
			ServerPlayerEntity player,
			PlayerProfile profile,
			RuntimeTracker tracker,
			long nowTick
	) {
		if (!profile.shadowsSummoned || profile.shadowArmy.isEmpty()) {
			if (!tracker.activeShadowEntities.isEmpty()) {
				despawnPlayerShadows(server, tracker);
				return true;
			}
			return false;
		}

		boolean changed = false;
		int maxCap = getMaxShadowCapacity(profile);
		int count = Math.min(profile.shadowArmy.size(), maxCap);

		// Determine focus enemy for the Shadow Army
		LivingEntity focusTarget = findFocusEnemyForShadows(world, player, tracker, nowTick);

		for (int i = 0; i < count; i++) {
			ShadowSoldierEntry entry = profile.shadowArmy.get(i);
			Long regenReady = tracker.shadowRegenReadyTick.get(entry.uid);
			if (regenReady != null) {
				if (nowTick < regenReady) {
					continue;
				}
				tracker.shadowRegenReadyTick.remove(entry.uid);
			}

			UUID entUuid = tracker.activeShadowEntities.get(entry.uid);
			MobEntity shadowMob = null;
			if (entUuid != null) {
				Entity found = world.getEntityAnyDimension(entUuid);
				if (found instanceof MobEntity mob && mob.isAlive()) {
					if (mob.getEntityWorld() != world) {
						mob.discard();
					} else {
						shadowMob = mob;
					}
				}
			}

			if (shadowMob == null) {
				double angle = (Math.PI * 2.0 * i) / Math.max(1, count);
				Vec3d spawnPos = player.getEntityPos().add(Math.cos(angle) * 2.2, 0.0, Math.sin(angle) * 2.2);
				shadowMob = spawnShadowSoldierEntity(world, player, profile, tracker, entry, spawnPos);
				changed = true;
			}

			if (shadowMob != null) {
				shadowMob.setFireTicks(0);
				applyShadowSoldierStats(shadowMob, profile, entry);

				double distToOwner = shadowMob.distanceTo(player);
				if (distToOwner > 26.0F) {
					double angle = (Math.PI * 2.0 * i) / Math.max(1, count);
					shadowMob.refreshPositionAndAngles(
							player.getX() + Math.cos(angle) * 2.0,
							player.getY(),
							player.getZ() + Math.sin(angle) * 2.0,
							player.getYaw(),
							0.0F
					);
					shadowMob.setTarget(null);
				} else if (focusTarget != null && focusTarget.isAlive()) {
					shadowMob.setTarget(focusTarget);
					double dSq = shadowMob.squaredDistanceTo(focusTarget);
					if (dSq > 5.5D) {
						shadowMob.getNavigation().startMovingTo(focusTarget, 1.28D);
					}
					// Assist Brain-based mobs (Warden, Piglin Brute, Enderman) in melee range!
					boolean rangedSkeleton = (shadowMob instanceof AbstractSkeletonEntity && !(shadowMob instanceof WitherSkeletonEntity))
							|| shadowMob instanceof PillagerEntity
							|| shadowMob instanceof BlazeEntity;
					if (!rangedSkeleton && dSq <= 7.2D) {
						shadowMob.tryAttack(world, focusTarget);
					}
				} else {
					shadowMob.setTarget(null);
					if (distToOwner > 6.0F) {
						shadowMob.getNavigation().startMovingTo(player, 1.22D);
					}
				}
			}
		}
		return changed;
	}

	private static LivingEntity findFocusEnemyForShadows(
			ServerWorld world,
			ServerPlayerEntity player,
			RuntimeTracker tracker,
			long nowTick
	) {
		if (tracker.lastAttackedEnemyUuid != null && (nowTick - tracker.lastAttackedEnemyTick) <= 20L * 12L) {
			Entity e = world.getEntity(tracker.lastAttackedEnemyUuid);
			if (e instanceof LivingEntity liv && liv.isAlive()
					&& !(liv instanceof PlayerEntity)
					&& !liv.getCommandTags().contains(SHADOW_SOLDIER_TAG)
					&& liv.squaredDistanceTo(player) <= 26.0 * 26.0) {
				return liv;
			}
		}
		LivingEntity attacker = player.getAttacker();
		if (attacker != null && attacker.isAlive()
				&& !(attacker instanceof PlayerEntity)
				&& !attacker.getCommandTags().contains(SHADOW_SOLDIER_TAG)
				&& attacker.squaredDistanceTo(player) <= 24.0 * 24.0) {
			return attacker;
		}
		List<LivingEntity> hostiles = world.getEntitiesByClass(
				LivingEntity.class,
				player.getBoundingBox().expand(15.0),
				e -> e.isAlive()
						&& (e instanceof Monster || e instanceof HostileEntity || isBossEntity(e))
						&& !(e instanceof CreeperEntity)
						&& !e.getCommandTags().contains(SHADOW_SOLDIER_TAG)
						&& !(e instanceof TameableEntity tame && tame.isTamed())
		);
		LivingEntity closest = null;
		double bestSq = Double.MAX_VALUE;
		for (LivingEntity h : hostiles) {
			double dSq = h.squaredDistanceTo(player);
			if (dSq < bestSq) {
				bestSq = dSq;
				closest = h;
			}
		}
		return closest;
	}

	private static MobEntity spawnShadowSoldierEntity(
			ServerWorld world,
			ServerPlayerEntity owner,
			PlayerProfile profile,
			RuntimeTracker tracker,
			ShadowSoldierEntry entry,
			Vec3d pos
	) {
		Identifier id = Identifier.tryParse(entry.entityTypeId);
		if (id == null || !Registries.ENTITY_TYPE.containsId(id)) {
			return null;
		}
		EntityType<?> type = Registries.ENTITY_TYPE.get(id);
		Entity created = type.create(world, SpawnReason.EVENT);
		if (!(created instanceof MobEntity mob)) {
			if (created != null) created.discard();
			return null;
		}

		mob.refreshPositionAndAngles(pos.x, pos.y, pos.z, owner.getYaw(), 0.0F);
		mob.setPersistent();
		mob.setBaby(false);
		mob.addCommandTag(SHADOW_SOLDIER_TAG);
		mob.addCommandTag(SHADOW_OWNER_PREFIX + owner.getUuid());
		mob.addCommandTag(SHADOW_UID_PREFIX + entry.uid);

		Formatting gradeColor = switch (entry.grade) {
			case "Commander" -> Formatting.LIGHT_PURPLE;
			case "Knight" -> Formatting.AQUA;
			case "Elite" -> Formatting.BLUE;
			default -> Formatting.DARK_AQUA;
		};
		mob.setCustomName(
				Text.literal("« Shadow " + entry.name + " »")
						.formatted(gradeColor, Formatting.BOLD)
		);
		mob.setCustomNameVisible(false); // Shown cleanly when hovered, keeping screen uncluttered!

		equipShadowWeaponIfEmpty(mob, entry.grade);
		applyShadowSoldierStats(mob, profile, entry);
		mob.setHealth(mob.getMaxHealth());

		if (world.spawnEntity(mob)) {
			tracker.activeShadowEntities.put(entry.uid, mob.getUuid());
			world.spawnParticles(ParticleTypes.SCULK_SOUL, pos.x, pos.y + 0.4, pos.z, 8, 0.25, 0.25, 0.25, 0.02);
			return mob;
		}
		return null;
	}

	private static void equipShadowWeaponIfEmpty(MobEntity mob, String grade) {
		if (!mob.getEquippedStack(EquipmentSlot.MAINHAND).isEmpty()) {
			return;
		}
		if (mob instanceof AbstractSkeletonEntity && !(mob instanceof WitherSkeletonEntity)) {
			mob.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
		} else if (mob instanceof PillagerEntity) {
			mob.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
		} else if (mob instanceof WitherSkeletonEntity || "Commander".equals(grade) || "Knight".equals(grade)) {
			mob.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.NETHERITE_SWORD));
		} else if (mob instanceof HuskEntity || "Elite".equals(grade)) {
			mob.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
		}
	}

	private static void applyShadowSoldierStats(MobEntity mob, PlayerProfile profile, ShadowSoldierEntry entry) {
		double gradeMult = switch (entry.grade) {
			case "Commander" -> 1.85D;
			case "Knight" -> 1.45D;
			case "Elite" -> 1.20D;
			default -> 1.00D;
		};
		boolean monarchTitle = "monarch_of_shadows".equals(profile.activeTitleId)
				&& profile.unlockedTitles.contains("monarch_of_shadows");
		double hpBonus = (10.0D + profile.systemLevel * 1.4D) * gradeMult;
		double atkBonus = (3.0D + profile.systemLevel * 0.35D) * gradeMult * (monarchTitle ? 1.25D : 1.0D);

		setEntityAttrModifier(mob, "max_health", MOD_SHADOW_HP, hpBonus, EntityAttributeModifier.Operation.ADD_VALUE);
		setEntityAttrModifier(mob, "attack_damage", MOD_SHADOW_ATK, atkBonus, EntityAttributeModifier.Operation.ADD_VALUE);
		setEntityAttrModifier(mob, "movement_speed", MOD_SHADOW_SPD, 0.18D, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
	}

	private static void despawnPlayerShadows(MinecraftServer server, RuntimeTracker tracker) {
		Iterator<Map.Entry<String, UUID>> it = tracker.activeShadowEntities.entrySet().iterator();
		while (it.hasNext()) {
			UUID entUuid = it.next().getValue();
			for (ServerWorld sw : server.getWorlds()) {
				Entity e = sw.getEntity(entUuid);
				if (e != null) {
					e.discard();
				}
			}
			it.remove();
		}
	}

	private static void handleShadowSoldierFallen(LivingEntity shadowEntity) {
		MinecraftServer server = shadowEntity.getEntityWorld().getServer();
		if (server == null) return;
		UUID ownerUuid = extractShadowOwnerUuid(shadowEntity);
		String suid = extractTagWithPrefix(shadowEntity, SHADOW_UID_PREFIX);
		if (ownerUuid == null || suid == null) return;
		RuntimeTracker tracker = TRACKERS.get(ownerUuid);
		if (tracker != null) {
			tracker.activeShadowEntities.remove(suid);
			tracker.shadowRegenReadyTick.put(suid, server.getTicks() + 20L * 15L); // 15s Mana Regen
		}
	}

	private static void creditShadowKillIfApplicable(DamageSource source, PlayerProfile profile) {
		if (source == null || source.getAttacker() == null) return;
		String suid = extractTagWithPrefix(source.getAttacker(), SHADOW_UID_PREFIX);
		if (suid == null) return;
		for (ShadowSoldierEntry s : profile.shadowArmy) {
			if (suid.equals(s.uid)) {
				s.kills++;
				break;
			}
		}
	}

	private static UUID extractShadowOwnerUuid(Entity entity) {
		String raw = extractTagWithPrefix(entity, SHADOW_OWNER_PREFIX);
		if (raw == null) return null;
		try {
			return UUID.fromString(raw);
		} catch (IllegalArgumentException ignored) {
			return null;
		}
	}

	private static String extractTagWithPrefix(Entity entity, String prefix) {
		if (entity == null) return null;
		for (String tag : entity.getCommandTags()) {
			if (tag.startsWith(prefix)) {
				return tag.substring(prefix.length());
			}
		}
		return null;
	}

	// =========================================================================
	// #4: Active Hunter Rune Skills ([X] Keybind)
	// =========================================================================

	private static String castEquippedRuneSkill(
			MinecraftServer server,
			ServerWorld world,
			ServerPlayerEntity player,
			PlayerProfile profile
	) {
		ensureStarterUnlocks(profile);
		String runeId = profile.equippedRuneId;
		if (!profile.unlockedRunes.contains(runeId)) {
			runeId = "bloodlust";
			profile.equippedRuneId = "bloodlust";
		}
		RuneDef def = getRuneDef(runeId);
		RuntimeTracker tracker = TRACKERS.computeIfAbsent(player.getUuid(), k -> new RuntimeTracker());
		long nowTick = server.getTicks();

		if (nowTick < tracker.runeCooldownEndTick) {
			int left = (int) Math.ceil((tracker.runeCooldownEndTick - nowTick) / 20.0);
			playServerSound(world, player, "block.note_block.bass", 0.55F, 0.85F);
			player.sendMessage(
					Text.literal("« " + def.name() + " » Cooldown: " + left + "s")
							.formatted(Formatting.GRAY),
					true
			);
			return "";
		}

		tracker.runeCooldownEndTick = nowTick + 20L * def.cooldownSecs();

		switch (runeId) {
			case "bloodlust" -> {
				List<LivingEntity> targets = world.getEntitiesByClass(
						LivingEntity.class,
						player.getBoundingBox().expand(14.0),
						e -> e.isAlive()
								&& (e instanceof Monster || e instanceof HostileEntity || isBossEntity(e))
								&& !e.getCommandTags().contains(SHADOW_SOLDIER_TAG)
				);
				float shockDmg = 4.0F + Math.max(0, profile.statStr - BASE_STAT_VALUE) * 0.25F;
				for (LivingEntity t : targets) {
					t.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 20 * 6, 3, false, true));
					t.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 20 * 6, 1, false, true));
					t.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 20 * 6, 0, false, false));
					t.damage(world, world.getDamageSources().playerAttack(player), shockDmg);
				}
				world.spawnParticles(ParticleTypes.SCULK_SOUL, player.getX(), player.getBodyY(0.5), player.getZ(),
						22, 1.2, 0.4, 1.2, 0.06);
				playServerSound(world, player, "entity.warden.roar", 0.65F, 1.35F);
				playServerSound(world, player, "block.respawn_anchor.deplete", 0.80F, 0.72F);
				player.sendMessage(
						Text.literal("« BLOODLUST » Intimidasi Monarch melumpuhkan " + targets.size() + " musuh!")
								.formatted(Formatting.RED, Formatting.BOLD),
						true
				);
			}
			case "quicksilver" -> {
				Vec3d look = player.getRotationVec(1.0F).normalize();
				Vec3d dashVel = new Vec3d(look.x * 1.95D, Math.max(0.28D, look.y * 0.85D + 0.22D), look.z * 1.95D);
				player.setVelocity(dashVel);
				player.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(player));
				tracker.noFallUntilTick = nowTick + 20L * 5L;
				player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 20 * 5, 2, false, false, true));

				// Slash enemies along dash trajectory!
				Box slashBox = player.getBoundingBox().stretch(look.multiply(5.0D)).expand(1.6D);
				List<LivingEntity> hitMobs = world.getEntitiesByClass(
						LivingEntity.class,
						slashBox,
						e -> e.isAlive()
								&& e != player
								&& (e instanceof Monster || e instanceof HostileEntity || isBossEntity(e))
								&& !e.getCommandTags().contains(SHADOW_SOLDIER_TAG)
				);
				float slashDmg = 8.0F + Math.max(0, profile.statStr - BASE_STAT_VALUE) * 0.55F;
				for (LivingEntity m : hitMobs) {
					m.damage(world, world.getDamageSources().playerAttack(player), slashDmg);
				}
				world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getBodyY(0.5), player.getZ(),
						18, 0.4, 0.4, 0.4, 0.12);
				playServerSound(world, player, "entity.breeze.wind_burst", 0.85F, 1.35F);
				playServerSound(world, player, "entity.player.attack.sweep", 0.85F, 1.25F);
				player.sendMessage(
						Text.literal("« QUICKSILVER DASH » +Speed III & Anti-Fall (5s)!")
								.formatted(Formatting.AQUA, Formatting.BOLD),
						true
				);
			}
			case "stealth" -> {
				player.addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, 20 * 8, 0, false, false, true));
				player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 20 * 8, 1, false, false, true));
				tracker.stealthAmbushUntilTick = nowTick + 20L * 8L;

				// Erase aggro on nearby mobs!
				List<MobEntity> mobs = world.getEntitiesByClass(
						MobEntity.class,
						player.getBoundingBox().expand(18.0),
						m -> m.isAlive() && m.getTarget() == player
				);
				for (MobEntity m : mobs) {
					m.setTarget(null);
				}
				world.spawnParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getBodyY(0.4), player.getZ(),
						12, 0.3, 0.4, 0.3, 0.02);
				playServerSound(world, player, "entity.enderman.teleport", 0.70F, 0.72F);
				player.sendMessage(
						Text.literal("« SHADOW STEALTH » Hawa keberadaan lenyap (8s · Serangan berikutnya 2.4× Crit)!")
								.formatted(Formatting.LIGHT_PURPLE, Formatting.BOLD),
						true
				);
			}
			case "rulers_authority" -> {
				boolean vortexPull = player.isSneaking();
				Vec3d look = player.getRotationVec(1.0F).normalize();
				Vec3d pullPoint = player.getEntityPos().add(look.multiply(3.2D));

				// 1. Telekinetic Vacuum of nearby dropped items straight into inventory!
				List<ItemEntity> drops = world.getEntitiesByClass(
						ItemEntity.class,
						player.getBoundingBox().expand(18.0),
						Entity::isAlive
				);
				for (ItemEntity ie : drops) {
					if (ie.getCommandTags().contains(ReturnByDeathFeature.GHOST_DROP_TAG)) continue;
					deliverItemToPlayer(world, player, ie.getStack());
					ie.discard();
				}

				// 2. Telekinetic Crush / Vortex on hostile monsters!
				List<LivingEntity> foes = world.getEntitiesByClass(
						LivingEntity.class,
						player.getBoundingBox().expand(14.0),
						e -> e.isAlive()
								&& e != player
								&& (e instanceof Monster || e instanceof HostileEntity || isBossEntity(e))
								&& !e.getCommandTags().contains(SHADOW_SOLDIER_TAG)
				);
				float tkDmg = 10.0F + Math.max(0, profile.statStr - BASE_STAT_VALUE) * 0.75F;
				int affected = 0;
				for (LivingEntity foe : foes) {
					Vec3d toFoe = foe.getEntityPos().subtract(player.getEntityPos());
					if (!vortexPull && toFoe.lengthSquared() > 4.0 && toFoe.normalize().dotProduct(look) < 0.15D) {
						continue; // Forward wide cone for Slam
					}
					affected++;
					if (vortexPull) {
						Vec3d pullVec = pullPoint.subtract(foe.getEntityPos()).multiply(0.42D);
						foe.setVelocity(pullVec.x, 0.25D, pullVec.z);
						foe.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 50, 2, false, false));
					} else {
						Vec3d push = toFoe.lengthSquared() > 0.01 ? toFoe.normalize() : look;
						foe.setVelocity(push.x * 1.45D, 0.58D, push.z * 1.45D);
						foe.damage(world, world.getDamageSources().magic(), tkDmg);
					}
					world.spawnParticles(ParticleTypes.PORTAL, foe.getX(), foe.getBodyY(0.5), foe.getZ(),
							8, 0.25, 0.3, 0.25, 0.1);
				}
				playServerSound(world, player, "entity.warden.sonic_boom", 0.55F, 1.38F);
				player.sendMessage(
						Text.literal(vortexPull
								? ("« RULER'S AUTHORITY » Vortex menarik " + affected + " musuh & seluruh drop!")
								: ("« RULER'S AUTHORITY » Telekinesis menghantam " + affected + " musuh & menarik loot!"))
								.formatted(Formatting.GOLD, Formatting.BOLD),
						true
				);
			}
			default -> {
			}
		}

		sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
		return "";
	}

	// =========================================================================
	// Titles, Runes, Attributes, Leveling & Mystery Boxes
	// =========================================================================

	private static void ensureStarterUnlocks(PlayerProfile profile) {
		if (!profile.unlockedTitles.contains("awakened_one")) {
			profile.unlockedTitles.add("awakened_one");
		}
		if (!profile.unlockedTitles.contains(profile.activeTitleId)) {
			profile.activeTitleId = "awakened_one";
		}
		for (RuneDef r : RUNE_DEFS) {
			if (profile.systemLevel >= r.unlockLevel() && !profile.unlockedRunes.contains(r.id())) {
				profile.unlockedRunes.add(r.id());
			}
		}
		if (!profile.unlockedRunes.contains(profile.equippedRuneId) && !profile.unlockedRunes.isEmpty()) {
			profile.equippedRuneId = profile.unlockedRunes.get(0);
		}
	}

	private static boolean unlockTitleIfAbsent(
			ServerPlayerEntity player,
			PlayerProfile profile,
			String titleId,
			boolean announce
	) {
		if (profile.unlockedTitles.contains(titleId)) {
			return false;
		}
		profile.unlockedTitles.add(titleId);
		TitleDef def = getTitleDef(titleId);
		if (announce) {
			playServerSound(player.getEntityWorld(), player, "ui.toast.challenge_complete", 0.9F, 1.28F);
			sendLiveUpdate(player, profile, "title_unlock",
					"[ ! ] SECRET TITLE ACQUIRED!",
					"« " + def.name() + " »",
					"Passive: " + def.bonusDesc() + " (Equip in [J] → SKILLS)",
					ACCENT_GOLD);
		}
		return true;
	}

	private static void unlockRuneAndEquip(
			ServerPlayerEntity player,
			PlayerProfile profile,
			String runeId,
			boolean announce
	) {
		boolean wasNew = !profile.unlockedRunes.contains(runeId);
		if (wasNew) {
			profile.unlockedRunes.add(runeId);
		}
		profile.equippedRuneId = runeId;
		if (announce && wasNew) {
			RuneDef def = getRuneDef(runeId);
			sendLiveUpdate(player, profile, "rune_unlock",
					"[ ! ] RUNE STONE ABSORBED!",
					"Skill Unlocked: « " + def.name() + " »",
					"Press [X] in combat to unleash this Rune Skill!",
					ACCENT_MONARCH_VIOLET);
		}
	}

	public static void applyHunterAttributes(ServerPlayerEntity player, PlayerProfile profile) {
		if (player == null || profile == null) return;
		boolean active = isSystemActive(profile);

		int dStr = active ? Math.max(0, profile.statStr - BASE_STAT_VALUE) : 0;
		int dVit = active ? Math.max(0, profile.statVit - BASE_STAT_VALUE) : 0;
		int dAgi = active ? Math.max(0, profile.statAgi - BASE_STAT_VALUE) : 0;
		int dLuk = active ? Math.max(0, profile.statLuk - BASE_STAT_VALUE) : 0;

		double extraMine = (active && "ore_sovereign".equals(profile.activeTitleId)
				&& profile.unlockedTitles.contains("ore_sovereign")) ? 0.25D : 0.0D;

		setEntityAttrModifier(player, "attack_damage", MOD_STR_ATK, dStr * 0.35D, EntityAttributeModifier.Operation.ADD_VALUE);
		setEntityAttrModifier(player, "max_health", MOD_VIT_HP, dVit * 0.50D, EntityAttributeModifier.Operation.ADD_VALUE);
		setEntityAttrModifier(player, "armor", MOD_VIT_ARMOR, dVit * 0.15D, EntityAttributeModifier.Operation.ADD_VALUE);
		setEntityAttrModifier(player, "armor_toughness", MOD_VIT_TOUGH, dVit * 0.08D, EntityAttributeModifier.Operation.ADD_VALUE);
		setEntityAttrModifier(player, "movement_speed", MOD_AGI_SPD, Math.min(0.65D, dAgi * 0.006D), EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		setEntityAttrModifier(player, "attack_speed", MOD_AGI_ATK_SPD, Math.min(1.50D, dAgi * 0.010D), EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		setEntityAttrModifier(player, "block_break_speed", MOD_AGI_MINE, Math.min(2.25D, dAgi * 0.008D + extraMine), EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		setEntityAttrModifier(player, "luck", MOD_LUK_LUCK, dLuk * 0.20D, EntityAttributeModifier.Operation.ADD_VALUE);

		if (player.getHealth() > player.getMaxHealth()) {
			player.setHealth(player.getMaxHealth());
		}
	}

	private static void setEntityAttrModifier(
			LivingEntity entity,
			String vanillaAttrPath,
			Identifier modId,
			double amount,
			EntityAttributeModifier.Operation op
	) {
		RegistryEntry<EntityAttribute> entry = Registries.ATTRIBUTE.getEntry(Identifier.ofVanilla(vanillaAttrPath)).orElse(null);
		if (entry == null) return;
		EntityAttributeInstance inst = entity.getAttributeInstance(entry);
		if (inst == null) return;
		inst.removeModifier(modId);
		if (Math.abs(amount) > 1e-6D) {
			inst.addTemporaryModifier(new EntityAttributeModifier(modId, amount, op));
		}
	}

	private static boolean grantSystemExp(ServerPlayerEntity player, PlayerProfile profile, int gainedExp, boolean announcePopup) {
		if (gainedExp <= 0) return false;
		double expMult = ("awakened_one".equals(profile.activeTitleId)
				&& profile.unlockedTitles.contains("awakened_one")) ? 1.12D : 1.0D;
		int scaledExp = Math.max(1, (int) Math.round(gainedExp * expMult));

		int oldRank = getRankIndex(profile.systemLevel);
		int oldLevel = profile.systemLevel;
		profile.systemExp += scaledExp;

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
			String newlyUnlockedSkill = null;
			for (RuneDef r : RUNE_DEFS) {
				if (profile.systemLevel >= r.unlockLevel() && !profile.unlockedRunes.contains(r.id())) {
					profile.unlockedRunes.add(r.id());
					newlyUnlockedSkill = r.name();
				}
			}
			applyHunterAttributes(player, profile);
			grantFullStatusRecovery(player);
			ServerWorld world = player.getEntityWorld();
			world.playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.95F, 1.15F);
			int newRank = getRankIndex(profile.systemLevel);
			if (announcePopup) {
				String skillSuffix = newlyUnlockedSkill != null ? (" · Unlocked « " + newlyUnlockedSkill + " » [X]!") : "";
				if (newRank > oldRank) {
					sendLiveUpdate(player, profile, "rank_up",
							"[ RANK ASCENSION! ]",
							RANK_CODES[newRank] + " — " + RANK_TITLES[newRank],
							"Reached Lv. " + profile.systemLevel + " (+" + ((profile.systemLevel - oldLevel) * 5) + " SP)" + skillSuffix,
							ACCENT_MONARCH_VIOLET);
				} else {
					sendLiveUpdate(player, profile, "level_up",
							"[ LEVEL UP! ]",
							"Lv. " + oldLevel + " → Lv. " + profile.systemLevel,
							"Full Recovery · +" + ((profile.systemLevel - oldLevel) * 5) + " SP" + skillSuffix,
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

	private static void ensureDailyInitialized(MinecraftServer server, ServerPlayerEntity player, PlayerProfile profile, boolean silent) {
		long currentDay = Math.max(0L, server.getOverworld().getTimeOfDay() / 24000L);
		if (profile.dailyQuestDay != currentDay) {
			resetDailyForDay(profile, currentDay);
			HardcoreStateManager.save(server);
			if (!silent) {
				sendLiveUpdate(player, profile, "quest_new",
						"[ ! ] DAILY QUEST ARRIVED",
						"Preparation to Become Strong",
						"Complete today's training before dawn for full recovery & boxes.",
						ACCENT_CYAN);
			}
		}
	}

	private static void resetDailyForDay(PlayerProfile profile, long day) {
		int rank = getRankIndex(profile.systemLevel);
		profile.dailyQuestDay = day;
		profile.dailyRunMeters = 0;
		profile.dailyRunGoal = 250 + rank * 75;
		profile.dailyMobKills = 0;
		profile.dailyMobGoal = 8 + rank * 4;
		profile.dailyBlocksMined = 0;
		profile.dailyBlocksGoal = 20 + rank * 10;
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
		if (roll < 18) {
			// Check if any Rune Stone is still locked -> grant it!
			for (RuneDef r : RUNE_DEFS) {
				if (!profile.unlockedRunes.contains(r.id())) {
					unlockRuneAndEquip(player, profile, r.id(), false);
					return "RUNE STONE: « " + r.name() + " » [X]!";
				}
			}
			deliverItemToPlayer(world, player, new ItemStack(Items.NETHERITE_INGOT, 2));
			return "2× Netherite Ingot";
		} else if (roll < 38) {
			deliverItemToPlayer(world, player, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 2));
			return "2× Enchanted Golden Apple";
		} else if (roll < 56) {
			deliverItemToPlayer(world, player, new ItemStack(Items.TOTEM_OF_UNDYING, 2));
			return "2× Totem of Undying";
		} else if (roll < 74) {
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
		double titleBonus = ("ore_sovereign".equals(profile.activeTitleId)
				&& profile.unlockedTitles.contains("ore_sovereign")) ? 0.35D : 0.0D;
		double mult = 1.0 + extraLuk * 0.015 + rank * 0.05 + titleBonus;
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
		MinecraftServer server = victim.getEntityWorld().getServer();
		if (source != null) {
			if (source.getAttacker() instanceof ServerPlayerEntity sp) {
				return sp;
			}
			if (source.getSource() instanceof ServerPlayerEntity sp) {
				return sp;
			}
			// Check if killed by one of a Monarch's Shadow Soldiers!
			UUID ownerUuid = extractShadowOwnerUuid(source.getAttacker());
			if (ownerUuid != null && server != null) {
				ServerPlayerEntity owner = server.getPlayerManager().getPlayer(ownerUuid);
				if (owner != null) return owner;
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
		return buildSystemJsonForPlayer(server, null, p);
	}

	public static JsonObject buildSystemJsonForPlayer(MinecraftServer server, ServerPlayerEntity player, PlayerProfile p) {
		long ticks = server != null ? server.getTicks() : 0L;
		long timeOfDay = (server != null && server.getOverworld() != null) ? server.getOverworld().getTimeOfDay() : 0L;
		int dawnSecsLeft = (int) Math.max(0L, (24000L - (timeOfDay % 24000L)) / 20L);
		int urgentSecsLeft = (!p.urgentQuestType.isEmpty() && p.urgentEndTick > ticks)
				? (int) Math.ceil((p.urgentEndTick - ticks) / 20.0) : 0;
		int penaltySecsLeft = (p.penaltyEndTick > ticks)
				? (int) Math.ceil((p.penaltyEndTick - ticks) / 20.0) : 0;

		RuntimeTracker tracker = player != null ? TRACKERS.get(player.getUuid()) : null;
		int runeCdSecs = (tracker != null && tracker.runeCooldownEndTick > ticks)
				? (int) Math.ceil((tracker.runeCooldownEndTick - ticks) / 20.0) : 0;

		JsonObject s = new JsonObject();
		s.addProperty("masterEnabled", p.systemMasterEnabled);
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
		s.addProperty("blocksMined", p.systemTotalBlocksMined);
		s.addProperty("shadowsExtracted", p.systemTotalShadowsExtracted);

		// Titles & Active Rune Skill
		s.addProperty("activeTitle", p.activeTitleId);
		JsonArray titlesArr = new JsonArray();
		if (p.unlockedTitles != null) {
			for (String tid : p.unlockedTitles) titlesArr.add(tid);
		}
		s.add("unlockedTitles", titlesArr);

		s.addProperty("equippedRune", p.equippedRuneId);
		s.addProperty("runeCdSecs", runeCdSecs);
		JsonArray runesArr = new JsonArray();
		if (p.unlockedRunes != null) {
			for (String rid : p.unlockedRunes) runesArr.add(rid);
		}
		s.add("unlockedRunes", runesArr);

		// Shadow Army & Extractable « ARISE » Souls
		s.addProperty("shadowsSummoned", p.shadowsSummoned);
		s.addProperty("maxShadows", getMaxShadowCapacity(p));
		JsonArray shadowsArr = new JsonArray();
		if (p.shadowArmy != null) {
			for (ShadowSoldierEntry se : p.shadowArmy) {
				JsonObject so = new JsonObject();
				so.addProperty("uid", se.uid);
				so.addProperty("type", se.entityTypeId);
				so.addProperty("name", se.name);
				so.addProperty("grade", se.grade);
				so.addProperty("kills", se.kills);
				int regenSecs = 0;
				if (tracker != null) {
					Long ready = tracker.shadowRegenReadyTick.get(se.uid);
					if (ready != null && ready > ticks) {
						regenSecs = (int) Math.ceil((ready - ticks) / 20.0);
					}
				}
				so.addProperty("regenSecs", regenSecs);
				shadowsArr.add(so);
			}
		}
		s.add("shadows", shadowsArr);

		JsonArray shadowEntIds = new JsonArray();
		if (tracker != null && player != null && !tracker.activeShadowEntities.isEmpty()) {
			ServerWorld pw = player.getEntityWorld();
			for (UUID entUuid : tracker.activeShadowEntities.values()) {
				Entity ent = pw.getEntity(entUuid);
				if (ent != null && ent.isAlive()) {
					shadowEntIds.add(ent.getId());
				}
			}
		}
		s.add("shadowEntityIds", shadowEntIds);

		JsonArray soulsArr = new JsonArray();
		if (tracker != null && player != null && !tracker.ariseSouls.isEmpty()) {
			String curDim = player.getEntityWorld().getRegistryKey().getValue().toString();
			for (AriseSoul soul : tracker.ariseSouls) {
				if (!curDim.equals(soul.dimId) || ticks >= soul.expireTick) continue;
				JsonObject ao = new JsonObject();
				ao.addProperty("id", soul.soulId);
				ao.addProperty("name", soul.mobName);
				ao.addProperty("grade", soul.grade);
				ao.addProperty("x", soul.pos.x);
				ao.addProperty("y", soul.pos.y);
				ao.addProperty("z", soul.pos.z);
				ao.addProperty("tries", soul.attemptsLeft);
				ao.addProperty("chance", soul.chancePct);
				ao.addProperty("secsLeft", (int) Math.ceil((soul.expireTick - ticks) / 20.0));
				soulsArr.add(ao);
			}
		}
		s.add("ariseSouls", soulsArr);

		// Quests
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
		JsonObject sys = buildSystemJsonForPlayer(server, player, profile);
		sys.addProperty("event", eventKind == null ? "" : eventKind);
		sys.addProperty("header", header == null ? "" : header);
		sys.addProperty("title", title == null ? "" : title);
		sys.addProperty("subtitle", subtitle == null ? "" : subtitle);
		sys.addProperty("accent", accentKind);
		HardcoreNetworking.sendSystemEvent(player, sys.toString());
	}
}
