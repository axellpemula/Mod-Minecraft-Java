package com.axell.hardcoretools.feature;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
import net.minecraft.block.CropBlock;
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
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.passive.WaterAnimalEntity;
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
import net.minecraft.util.math.random.Random;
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
	private static final TagKey<EntityType<?>> UNDEAD_ENTITY_TAG = TagKey.of(RegistryKeys.ENTITY_TYPE, Identifier.ofVanilla("undead"));
	private static final TagKey<EntityType<?>> ARTHROPOD_ENTITY_TAG = TagKey.of(RegistryKeys.ENTITY_TYPE, Identifier.ofVanilla("arthropod"));
	private static final TagKey<EntityType<?>> RAIDERS_ENTITY_TAG = TagKey.of(RegistryKeys.ENTITY_TYPE, Identifier.ofVanilla("raiders"));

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
			new RuneDef("bloodlust", "Bloodlust", "14m Aura: Slow IV, Weak II & Glow", 1, 16),
			new RuneDef("quicksilver", "Quicksilver Dash", "Dash slash + Speed III & No Fall DMG", 10, 7),
			new RuneDef("stealth", "Shadow Stealth", "8s Invisibility + 2.4× Ambush Crit", 18, 18),
			new RuneDef("rulers_authority", "Ruler's Authority", "Telekinetic Slam + Vacuum · Sneak: Pull", 25, 13)
	);

	public static final List<ShopEntry> SHOP_ITEMS = List.of(
			new ShopEntry("full_recovery", "Status Recovery", "Restore 100% HP, Hunger & clear debuffs", "minecraft:potion", 1, 100L),
			new ShopEntry("stat_elixir", "Elixir of Awakening", "Grants +2 Stat Points", "minecraft:experience_bottle", 1, 450L),
			new ShopEntry("rune_quicksilver", "Rune: Quicksilver", "Unlocks « Quicksilver Dash »", "minecraft:amethyst_shard", 1, 550L),
			new ShopEntry("rune_stealth", "Rune: Shadow Stealth", "Unlocks « Shadow Stealth »", "minecraft:echo_shard", 1, 720L),
			new ShopEntry("rune_rulers", "Rune: Ruler's Authority", "Unlocks « Ruler's Authority »", "minecraft:ender_eye", 1, 980L),
			new ShopEntry("blessed_box", "Blessed Mystery Box", "Random rare gear or +4 SP", "minecraft:ender_chest", 1, 380L),
			new ShopEntry("sovereign_box", "Sovereign Relic Box", "Netherite, Notch Apple, Rune or +7 SP", "minecraft:nether_star", 1, 1150L),
			new ShopEntry("golden_apples", "Golden Apple ×4", "4× Golden Apples", "minecraft:golden_apple", 4, 240L),
			new ShopEntry("notch_apple", "Enchanted Golden Apple", "1× Enchanted Golden Apple", "minecraft:enchanted_golden_apple", 1, 900L),
			new ShopEntry("totem", "Totem of Undying", "1× Totem of Undying", "minecraft:totem_of_undying", 1, 700L),
			new ShopEntry("diamonds", "Diamond Cache ×8", "8× Diamonds", "minecraft:diamond", 8, 500L),
			new ShopEntry("reroll_daily", "Daily Reset Ticket", "Roll a fresh Daily Quest", "minecraft:clock", 1, 200L)
	);

	public record DailyTaskDef(String id, String label, String unit, int baseGoal, int perRank) {
	}

	public record BountyDef(String id, String title, String objLabel, String unit, int baseGoal, int perRank) {
	}

	public record BountyReward(long gold, int exp, int sp, int blessedBoxes, int sovereignBoxes) {
	}

	public static final String[] DAILY_OP_TITLES = {
			"Preparation to Become Strong",
			"Vanguard Conditioning",
			"Moonlight Reconnaissance",
			"Sovereign's Daily Regimen",
			"Abyssal Field Drill",
			"Wilderness Survival Trial",
			"Shadow Hunter Routine",
			"Guild Frontier Patrol"
	};

	public static final String[] DAILY_TIER_BADGES = {
			"DAILY QUEST",
			"✦ BLESSED DAILY (1.5×)",
			"❖ MYTHIC DAILY (2×)"
	};

	public static final String[] BOUNTY_RARITY_NAMES = {
			"COMMON", "RARE", "EPIC", "MYTHIC"
	};

	// Slot A Pool: Exploration, Traversal & Agility (6 distinct tasks)
	public static final List<DailyTaskDef> DAILY_POOL_A = List.of(
			new DailyTaskDef("RUN_EXPLORE", "Traverse Distance", "m", 220, 65),
			new DailyTaskDef("SPRINT_DASH", "Sprint Across Terrain", "m", 130, 45),
			new DailyTaskDef("SWIM_SAIL", "Swim or Sail Waters", "m", 65, 25),
			new DailyTaskDef("CLIMB_ASCEND", "Ascend / Climb Elevation", "m", 26, 10),
			new DailyTaskDef("BIOME_SCOUT", "Explore Distinct Biomes", "", 2, 1),
			new DailyTaskDef("NIGHT_PATROL", "Night / Nether Patrol", "m", 115, 40)
	);

	// Slot B Pool: Combat & Tactical Monster Hunts (7 distinct tasks)
	public static final List<DailyTaskDef> DAILY_POOL_B = List.of(
			new DailyTaskDef("SLAY_ANY", "Slay Hostile Monsters", "", 8, 4),
			new DailyTaskDef("SLAY_UNDEAD", "Purge Undead Monsters", "", 6, 3),
			new DailyTaskDef("SLAY_PESTS", "Slay Creepers or Spiders", "", 5, 2),
			new DailyTaskDef("RANGED_CRIT_SKILL", "Ranged, Crit or Skill Kills", "", 4, 2),
			new DailyTaskDef("DARK_NIGHT_HUNT", "Slay Foes at Night / Caves", "", 6, 3),
			new DailyTaskDef("FLAWLESS_STREAK", "Unscathed Kill-Streak", "", 4, 1),
			new DailyTaskDef("ELITE_OR_SHADOW", "Elite or Shadow-Army Kills", "", 4, 2)
	);

	// Slot C Pool: Resource Gathering, Mining & Harvest (6 distinct tasks)
	public static final List<DailyTaskDef> DAILY_POOL_C = List.of(
			new DailyTaskDef("MINE_ORES", "Excavate Mineral Ores", "", 8, 4),
			new DailyTaskDef("FELL_TIMBER", "Harvest Timber Logs", "", 12, 5),
			new DailyTaskDef("EXCAVATE_ROCK", "Mine Stone / Deepslate / Nether", "", 24, 10),
			new DailyTaskDef("HARVEST_CROPS", "Harvest Crops, Berries or Cane", "", 10, 4),
			new DailyTaskDef("DEEP_DELVE", "Mine Deep (Y<32 or Nether)", "", 16, 7),
			new DailyTaskDef("FORAGE_SUPPLIES", "Hunt Livestock/Fish or Mine Coal", "", 6, 3)
	);

	// Rotating Random Guild/System Bounty Contracts (14 diverse archetypes)
	public static final List<BountyDef> BOUNTY_DEFS = List.of(
			new BountyDef("BNT_UNDEAD", "Undead Purge", "Undead Monsters Slain", "", 10, 4),
			new BountyDef("BNT_PESTS", "Volatile Extermination", "Creepers or Spiders Slain", "", 7, 3),
			new BountyDef("BNT_SNIPER", "Marksman Commission", "Projectile / Ranged Kills", "", 5, 2),
			new BountyDef("BNT_EXECUTIONER", "Executioner's Blitz", "Crit or Rune Skill Kills", "", 6, 2),
			new BountyDef("BNT_ELITE", "Apex Monster Hunt", "High-HP / Elite Foes Slain", "", 5, 2),
			new BountyDef("BNT_ORES", "Guild Mineral Quota", "Any Mineral Ores Mined", "", 12, 5),
			new BountyDef("BNT_GEMS", "Crystalline Mana", "Redstone/Lapis/Gold/Gem Ores", "", 8, 3),
			new BountyDef("BNT_ABYSS", "Abyssal Deepslate", "Blocks/Ores Mined (Y<12/Nether)", "", 24, 10),
			new BountyDef("BNT_TIMBER", "Frontier Timber Supply", "Wood Logs Harvested", "", 18, 6),
			new BountyDef("BNT_HARVEST", "Alchemist's Harvest", "Crops, Melons, Berries or Cane", "", 14, 5),
			new BountyDef("BNT_SPRINT", "Windrunner Courier", "Distance Sprinted", "m", 180, 60),
			new BountyDef("BNT_BIOMES", "Cartographer's Recon", "Distinct Biomes Visited", "", 3, 1),
			new BountyDef("BNT_NIGHT", "Midnight Nightwatch", "Monsters Slain in Darkness/Night", "", 8, 4),
			new BountyDef("BNT_STREAK", "Untouched Duelist", "Flawless Kill-Streak (No Hit)", "", 5, 1)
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
		double sprintBuffer = 0.0;
		double swimBuffer = 0.0;
		double climbBuffer = 0.0;
		double nightPatrolBuffer = 0.0;
		double mainDistBuffer = 0.0;
		double bountyDistBuffer = 0.0;
		final Set<String> dailyBiomes = new HashSet<>();
		final Set<String> mainBiomes = new HashSet<>();
		final Set<String> bountyBiomes = new HashSet<>();
		long lastProgressPacketTick = 0L;

		// Rune Skill & Combat tracking states
		long runeCooldownEndTick = 0L;
		long noFallUntilTick = 0L;
		long stealthAmbushUntilTick = 0L;
		long lastRuneCastTick = -9999L;
		long lastCritHitTick = -9999L;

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
			RuntimeTracker tracker = TRACKERS.computeIfAbsent(player.getUuid(), k -> new RuntimeTracker());
			if (ensureQuestStateInitialized(player.getEntityWorld().random, profile, tracker)) {
				HardcoreStateManager.save(server);
			}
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

	public static DailyTaskDef getDailyTaskDef(String id, int slotIndex) {
		List<DailyTaskDef> pool = switch (slotIndex) {
			case 0 -> DAILY_POOL_A;
			case 1 -> DAILY_POOL_B;
			default -> DAILY_POOL_C;
		};
		if (id != null && !id.isBlank()) {
			for (DailyTaskDef d : pool) {
				if (d.id().equals(id)) return d;
			}
		}
		return pool.get(0);
	}

	public static BountyDef getBountyDef(String id) {
		if (id != null && !id.isBlank()) {
			for (BountyDef b : BOUNTY_DEFS) {
				if (b.id().equals(id)) return b;
			}
		}
		return BOUNTY_DEFS.get(0);
	}

	public static BountyReward computeBountyReward(int rarity, int rankIdx) {
		int r = MathHelper.clamp(rarity, 0, 3);
		double mult = switch (r) {
			case 1 -> 1.65D;
			case 2 -> 2.60D;
			case 3 -> 4.20D;
			default -> 1.00D;
		};
		long gold = Math.round((135L + rankIdx * 48L) * mult);
		int exp = (int) Math.round((105 + rankIdx * 42) * mult);
		int sp = switch (r) {
			case 1 -> 2;
			case 2 -> 4;
			case 3 -> 6;
			default -> 1;
		};
		int blessed = (r == 2) ? 1 : 0;
		int sovereign = (r == 3) ? 1 : 0;
		return new BountyReward(gold, exp, sp, blessed, sovereign);
	}

	public static ScenarioDef getMainScenarioDef(int chapter) {
		return getMainScenarioDef(chapter, 0);
	}

	public static ScenarioDef getMainScenarioDef(int chapter, int variant) {
		int v = Math.floorMod(variant < 0 ? 0 : variant, 3);
		return switch (chapter) {
			case 1 -> switch (v) {
				case 1 -> new ScenarioDef(1, "Scenario #1: First Blood",
						"Test your instincts against night beasts while scouting the frontier.",
						"Hostile Monsters Slain", 8, "Distance Traversed (m)", 180, 165L, 130, 3, 1, 0);
				case 2 -> new ScenarioDef(1, "Scenario #1: Frontier Scout",
						"Chart unfamiliar biomes and gather timber for a forward camp.",
						"Distinct Biomes Visited", 2, "Logs Harvested", 10, 165L, 130, 3, 1, 0);
				default -> new ScenarioDef(1, "Scenario #1: Timber & Stone",
						"Harvest timber and stone to forge your initial survival arsenal.",
						"Logs Harvested", 14, "Stone / Cobble Mined", 20, 155L, 125, 3, 1, 0);
			};
			case 2 -> switch (v) {
				case 1 -> new ScenarioDef(2, "Scenario #2: Cavern Sweep",
						"Purge lurking cave pests while extracting subterranean minerals.",
						"Spiders / Creepers / Undead Slain", 10, "Any Ores Mined", 6, 275L, 215, 4, 1, 0);
				case 2 -> new ScenarioDef(2, "Scenario #2: Into the Abyss",
						"Descend below Y=24 to mine deep strata and fend off darkness.",
						"Deep Blocks Mined (Y<24)", 24, "Hostile Monsters Slain", 6, 275L, 215, 4, 1, 0);
				default -> new ScenarioDef(2, "Scenario #2: Veins of the Earth",
						"Extract metallic or carbon ores buried beneath the surface.",
						"Basic Ores Mined (Coal/Iron/Copper)", 12, "", 0, 260L, 200, 4, 1, 0);
			};
			case 3 -> switch (v) {
				case 1 -> new ScenarioDef(3, "Scenario #3: Precision Hunter",
						"Execute enemies using ranged sniping, critical strikes, or Rune Skills.",
						"Ranged / Crit / Skill Kills", 6, "Hostile Monsters Slain", 12, 380L, 320, 5, 1, 0);
				case 2 -> new ScenarioDef(3, "Scenario #3: Unbroken Vanguard",
						"Achieve a flawless kill-streak without taking a single hit.",
						"Unscathed Kill-Streak", 5, "Hostile Monsters Slain", 14, 390L, 330, 5, 1, 0);
				default -> new ScenarioDef(3, "Scenario #3: Culling the Night",
						"Prove your combat dominance against undead & creatures of the dark.",
						"Hostile Monsters Slain", 16, "", 0, 360L, 300, 5, 1, 0);
			};
			case 4 -> switch (v) {
				case 1 -> new ScenarioDef(4, "Scenario #4: Mana Conduits",
						"Harvest conductive Redstone, Lapis, or Gold veins alongside rare gems.",
						"Redstone / Lapis / Gold Ores", 14, "Diamond or Emerald Ores", 2, 540L, 465, 5, 1, 0);
				case 2 -> new ScenarioDef(4, "Scenario #4: Deepslate Delver",
						"Carve through ancient Deepslate below Y=0 in search of pure gems.",
						"Abyssal Blocks Mined (Y<0)", 32, "Diamond or Emerald Ores", 3, 540L, 465, 5, 1, 0);
				default -> new ScenarioDef(4, "Scenario #4: Azure Brilliance",
						"Unearth high-purity crystalline mana deep underground.",
						"Diamond or Emerald Ores Mined", 5, "", 0, 520L, 450, 5, 1, 0);
			};
			case 5 -> switch (v) {
				case 1 -> new ScenarioDef(5, "Scenario #5: Crimson Harvester",
						"Breach the Nether dimension and strip its fiery mineral veins.",
						"Enter The Nether", 1, "Nether Quartz / Gold Ores", 14, 770L, 670, 6, 1, 0);
				case 2 -> new ScenarioDef(5, "Scenario #5: Hellwalker Recon",
						"March across the Nether wastes while cutting down hellish foes.",
						"Nether Distance Traversed (m)", 260, "Nether Monsters Slain", 8, 770L, 670, 6, 1, 0);
				default -> new ScenarioDef(5, "Scenario #5: Into the Red Gate",
						"Step through a Nether Portal and subjugate hellish denizens.",
						"Enter The Nether", 1, "Nether Monsters Slain", 10, 750L, 650, 6, 1, 0);
			};
			case 6 -> switch (v) {
				case 1 -> new ScenarioDef(6, "Scenario #6: Bastion & Citadel",
						"Crush Piglin garrisons, Hoglins, or fiery Fortress sentinels.",
						"Nether Elites / Piglins / Blazes", 12, "", 0, 1020L, 870, 6, 0, 1);
				case 2 -> new ScenarioDef(6, "Scenario #6: Soulfire Execution",
						"Eliminate Fortress guardians alongside tactical skill/crit finishers.",
						"Blazes or Wither Skeletons", 6, "Ranged / Crit / Skill Kills", 6, 1040L, 880, 6, 0, 1);
				default -> new ScenarioDef(6, "Scenario #6: Fortress of Ash",
						"Hunt down the fiery sentinels guarding the Nether Citadel.",
						"Blazes or Wither Skeletons Slain", 8, "", 0, 1000L, 850, 6, 0, 1);
			};
			case 7 -> switch (v) {
				case 1 -> new ScenarioDef(7, "Scenario #7: Volcanic Core",
						"Shatter volcanic Obsidian & unearth indestructible Ancient Debris.",
						"Obsidian / Crying Obsidian", 10, "Ancient Debris Mined", 2, 1320L, 1120, 8, 0, 1);
				case 2 -> new ScenarioDef(7, "Scenario #7: Hellforge Plunder",
						"Strip deep Nether ore beds while fending off infernal packs.",
						"Nether Ores / Ancient Debris", 18, "Nether Monsters Slain", 10, 1320L, 1120, 8, 0, 1);
				default -> new ScenarioDef(7, "Scenario #7: Primordial Remnant",
						"Excavate indestructible Ancient Debris from the depths of Hell.",
						"Ancient Debris Mined", 4, "", 0, 1300L, 1100, 8, 0, 1);
			};
			case 8 -> switch (v) {
				case 1 -> new ScenarioDef(8, "Scenario #8: Monarch's Legion",
						"Lead your summoned Shadow Army in a relentless monster purge.",
						"Shadow-Assisted or Skill Kills", 18, "Hostile Monsters Slain", 25, 1680L, 1430, 8, 1, 1);
				case 2 -> new ScenarioDef(8, "Scenario #8: Elite Extermination",
						"Hunt dangerous high-HP threats (Endermen, Raiders, Witches, Brutes).",
						"High-Threat / Elite Foes Slain", 14, "Hostile Monsters Slain", 20, 1680L, 1430, 8, 1, 1);
				default -> new ScenarioDef(8, "Scenario #8: Dungeon Sweep",
						"Clear an entire wave of hostile monsters without faltering.",
						"Hostile Monsters Slain", 40, "", 0, 1650L, 1400, 8, 1, 1);
			};
			case 9 -> switch (v) {
				case 1 -> new ScenarioDef(9, "Scenario #9: Overworld Raid",
						"Topple an Overworld calamity or crush an army of Raiders & Elites.",
						"Apex Guardian or 12 Raiders/Elites", 12, "", 0, 2320L, 2120, 10, 0, 2);
				case 2 -> new ScenarioDef(9, "Scenario #9: Sovereign's Trial",
						"Land lethal Crit/Skill strikes and conquer an Overworld Apex Guardian.",
						"Warden / Elder / Ravager / Evoker", 1, "Ranged / Crit / Skill Kills", 10, 2350L, 2150, 10, 0, 2);
				default -> new ScenarioDef(9, "Scenario #9: Ruler of the Deep",
						"Conquer an apex guardian of the Overworld's darkest depths.",
						"Warden / Elder Guardian / Ravager / Evoker", 1, "", 0, 2300L, 2100, 10, 0, 2);
			};
			case 10 -> new ScenarioDef(10, "Scenario #10: Calamity Undead",
					"Summon and annihilate the three-headed avatar of decay.",
					"Slay The Wither", 1, v == 0 ? "" : "Undead Monsters Slain", v == 0 ? 0 : 15, 3200L, 3000, 12, 0, 2);
			case 11 -> new ScenarioDef(11, "Scenario #11: Fall of the Dragon",
					"Slay the Sovereign of The End and claim the throne.",
					"Slay The Ender Dragon", 1, "", 0, 5000L, 4500, 15, 0, 3);
			default -> {
				int tier = Math.max(1, chapter - 11);
				yield switch (v) {
					case 1 -> new ScenarioDef(
							chapter,
							"Crimson Tactical Gate " + toRoman(tier),
							"Randomized S-Rank Gate: Precision combat & deep crystalline harvest.",
							"Ranged / Crit / Skill Kills", 18 + tier * 8,
							"Gem / Deep Ores Mined", 14 + tier * 6,
							1850L + tier * 460L, 1550 + tier * 410, 6 + Math.min(10, tier), 1, 1
					);
					case 2 -> new ScenarioDef(
							chapter,
							"Abyssal Monarch Gate " + toRoman(tier),
							"Randomized S-Rank Gate: Lead your Shadow Army across hostile territory.",
							"Elite or Shadow-Army Kills", 20 + tier * 9,
							"Distance Sprinted (m)", 350 + tier * 120,
							1850L + tier * 460L, 1550 + tier * 410, 6 + Math.min(10, tier), 1, 1
					);
					default -> new ScenarioDef(
							chapter,
							"Sovereign Annihilation Gate " + toRoman(tier),
							"Endless S-Rank Dungeon clearance for the Void Monarch.",
							"Hostile Monsters Slain", 35 + tier * 15,
							"Any Ores Mined", 20 + tier * 10,
							1800L + tier * 450L, 1500 + tier * 400, 6 + Math.min(10, tier), 1, 1
					);
				};
			}
		};
	}

	public static boolean isDailyComplete(PlayerProfile p) {
		return p.dailyRunMeters >= p.dailyRunGoal
				&& p.dailyMobKills >= p.dailyMobGoal
				&& p.dailyBlocksMined >= p.dailyBlocksGoal;
	}

	public static boolean isMainScenarioComplete(PlayerProfile p) {
		ScenarioDef def = getMainScenarioDef(p.mainChapter, p.mainVariant);
		boolean okA = p.mainProgressA >= def.goalA();
		boolean okB = def.goalB() <= 0 || p.mainProgressB >= def.goalB();
		return okA && okB;
	}

	public static boolean isBountyComplete(PlayerProfile p) {
		return p.bountyType != null && !p.bountyType.isBlank() && p.bountyProg >= p.bountyGoal;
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

			if (ensureQuestStateInitialized(world.random, profile, tracker)) {
				dirtySave = true;
				progressChanged = true;
			}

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

			// 1. Check Day rollover -> Randomized Daily Quest Reset (+ Optional Penalty Trial if yesterday's daily was missed!)
			if (profile.dailyQuestDay != currentDay) {
				boolean missedYesterday = profile.dailyQuestDay >= 0L
						&& !profile.dailyClaimed
						&& !isDailyComplete(profile);
				resetDailyForDay(world.random, profile, currentDay, true, tracker);
				dirtySave = true;
				progressChanged = true;

				if (missedYesterday && profile.systemPenaltyEnabled && !player.isCreative()) {
					startPenaltyTrial(server, player, profile);
				} else {
					String tierBadge = DAILY_TIER_BADGES[MathHelper.clamp(profile.dailyTier, 0, 2)];
					int dailyAccent = profile.dailyTier == 2 ? ACCENT_GOLD : (profile.dailyTier == 1 ? ACCENT_EMERALD : ACCENT_CYAN);
					sendLiveUpdate(player, profile, "quest_new",
							"[ ! ] " + tierBadge + " ARRIVED",
							profile.dailyTitle,
							getDailySummaryLine(profile),
							dailyAccent);
				}
			}

			// 2. Track real movement, elevation, swimming/sailing, sprinting & biome exploration!
			boolean wasDailyDoneTick = isDailyComplete(profile);
			boolean wasMainDoneTick = isMainScenarioComplete(profile);
			boolean wasBountyDoneTick = isBountyComplete(profile);

			BlockPos playerBlockPos = player.getBlockPos();
			String biomeId = world.getBiome(playerBlockPos).getKey().map(k -> k.getValue().toString()).orElse("");
			if (!biomeId.isEmpty()) {
				if ("BIOME_SCOUT".equals(profile.dailyTypeA)
						&& profile.dailyRunMeters < profile.dailyRunGoal
						&& tracker.dailyBiomes.add(biomeId)) {
					profile.dailyRunMeters = Math.min(profile.dailyRunGoal, profile.dailyRunMeters + 1);
					progressChanged = true;
					dirtySave = true;
				}
				if (profile.mainChapter == 1 && Math.floorMod(profile.mainVariant, 3) == 2) {
					ScenarioDef mDef = getMainScenarioDef(1, profile.mainVariant);
					if (profile.mainProgressA < mDef.goalA() && tracker.mainBiomes.add(biomeId)) {
						profile.mainProgressA = Math.min(mDef.goalA(), profile.mainProgressA + 1);
						progressChanged = true;
						dirtySave = true;
					}
				}
				if ("BNT_BIOMES".equals(profile.bountyType)
						&& profile.bountyProg < profile.bountyGoal
						&& tracker.bountyBiomes.add(biomeId)) {
					profile.bountyProg = Math.min(profile.bountyGoal, profile.bountyProg + 1);
					progressChanged = true;
					dirtySave = true;
				}
			}

			Vec3d pos = player.getEntityPos();
			if (tracker.lastPos != null && dimId.equals(tracker.lastDim)) {
				double dx = pos.x - tracker.lastPos.x;
				double dy = pos.y - tracker.lastPos.y;
				double dz = pos.z - tracker.lastPos.z;
				double horiz = Math.hypot(dx, dz);
				double vertUp = dy > 0.05 && dy < 16.0 ? dy : 0.0;

				if ((horiz > 0.05 && horiz < 24.0) || vertUp > 0.05) {
					boolean sprinting = player.isSprinting() || horiz > 4.6;
					boolean inWaterOrBoat = player.isTouchingWater()
							|| player.isSubmergedInWater()
							|| (player.hasVehicle() && player.getVehicle() != null && player.getVehicle().isTouchingWater())
							|| (world.isRaining() && sprinting);
					long tod = world.getTimeOfDay() % 24000L;
					boolean nightOrDark = (tod >= 12500L && tod <= 23500L)
							|| !World.OVERWORLD.equals(world.getRegistryKey())
							|| world.getLightLevel(playerBlockPos) <= 7;

					// Daily Slot A movement variants
					if (profile.dailyRunMeters < profile.dailyRunGoal) {
						int gain = 0;
						switch (profile.dailyTypeA) {
							case "RUN_EXPLORE" -> {
								tracker.distanceBuffer += horiz;
								gain = (int) tracker.distanceBuffer;
								tracker.distanceBuffer -= gain;
							}
							case "SPRINT_DASH" -> {
								if (sprinting) {
									tracker.sprintBuffer += horiz;
									gain = (int) tracker.sprintBuffer;
									tracker.sprintBuffer -= gain;
								}
							}
							case "SWIM_SAIL" -> {
								if (inWaterOrBoat) {
									tracker.swimBuffer += horiz;
									gain = (int) tracker.swimBuffer;
									tracker.swimBuffer -= gain;
								}
							}
							case "CLIMB_ASCEND" -> {
								if (vertUp > 0.0) {
									tracker.climbBuffer += vertUp;
									gain = (int) tracker.climbBuffer;
									tracker.climbBuffer -= gain;
								}
							}
							case "NIGHT_PATROL" -> {
								if (nightOrDark) {
									tracker.nightPatrolBuffer += horiz;
									gain = (int) tracker.nightPatrolBuffer;
									tracker.nightPatrolBuffer -= gain;
								}
							}
							default -> {
							}
						}
						if (gain > 0) {
							profile.dailyRunMeters = Math.min(profile.dailyRunGoal, profile.dailyRunMeters + gain);
							progressChanged = true;
							dirtySave = true;
						}
					}

					// Main Scenario traversal variants
					int mVar = Math.floorMod(profile.mainVariant < 0 ? 0 : profile.mainVariant, 3);
					if (profile.mainChapter == 1 && mVar == 1 && horiz > 0.05) {
						ScenarioDef mDef = getMainScenarioDef(1, mVar);
						if (profile.mainProgressB < mDef.goalB()) {
							tracker.mainDistBuffer += horiz;
							int g = (int) tracker.mainDistBuffer;
							if (g > 0) {
								tracker.mainDistBuffer -= g;
								profile.mainProgressB = Math.min(mDef.goalB(), profile.mainProgressB + g);
								progressChanged = true;
								dirtySave = true;
							}
						}
					} else if (profile.mainChapter == 5 && mVar == 2 && World.NETHER.equals(world.getRegistryKey()) && horiz > 0.05) {
						ScenarioDef mDef = getMainScenarioDef(5, mVar);
						if (profile.mainProgressA < mDef.goalA()) {
							tracker.mainDistBuffer += horiz;
							int g = (int) tracker.mainDistBuffer;
							if (g > 0) {
								tracker.mainDistBuffer -= g;
								profile.mainProgressA = Math.min(mDef.goalA(), profile.mainProgressA + g);
								progressChanged = true;
								dirtySave = true;
							}
						}
					} else if (profile.mainChapter >= 12 && mVar == 2 && sprinting && horiz > 0.05) {
						ScenarioDef mDef = getMainScenarioDef(profile.mainChapter, mVar);
						if (profile.mainProgressB < mDef.goalB()) {
							tracker.mainDistBuffer += horiz;
							int g = (int) tracker.mainDistBuffer;
							if (g > 0) {
								tracker.mainDistBuffer -= g;
								profile.mainProgressB = Math.min(mDef.goalB(), profile.mainProgressB + g);
								progressChanged = true;
								dirtySave = true;
							}
						}
					}

					// Bounty sprint commission
					if ("BNT_SPRINT".equals(profile.bountyType) && sprinting && profile.bountyProg < profile.bountyGoal) {
						tracker.bountyDistBuffer += horiz;
						int g = (int) tracker.bountyDistBuffer;
						if (g > 0) {
							tracker.bountyDistBuffer -= g;
							profile.bountyProg = Math.min(profile.bountyGoal, profile.bountyProg + g);
							progressChanged = true;
							dirtySave = true;
						}
					}
				}
			}
			tracker.lastPos = pos;
			tracker.lastDim = dimId;

			// 3. Main Scenario #5 check: Entering The Nether (variants 0 & 1)
			int curMainVar = Math.floorMod(profile.mainVariant < 0 ? 0 : profile.mainVariant, 3);
			if (profile.mainChapter == 5 && curMainVar != 2 && profile.mainProgressA == 0 && World.NETHER.equals(world.getRegistryKey())) {
				profile.mainProgressA = 1;
				dirtySave = true;
				progressChanged = true;
			}

			if (!wasDailyDoneTick && isDailyComplete(profile)) {
				notifyDailyReadyToClaim(player, profile);
			} else if (!wasMainDoneTick && isMainScenarioComplete(profile)) {
				notifyMainReadyToClaim(player, profile);
			} else if (!wasBountyDoneTick && isBountyComplete(profile)) {
				notifyBountyReadyToClaim(player, profile);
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

			// 5. Active Urgent / Sudden Quest (+ Expanded Dynamic World Anomaly Triggers!)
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
						player.getBoundingBox().expand(22.0),
						e -> e.isAlive()
								&& !e.getCommandTags().contains(PENALTY_STALKER_TAG)
								&& !e.getCommandTags().contains(SHADOW_SOLDIER_TAG)
				);
				long tod = world.getTimeOfDay() % 24000L;
				if (nearbyHostiles.size() >= 5) {
					int goal = Math.min(10, Math.max(5, nearbyHostiles.size()));
					triggerUrgentQuest(player, profile, "HORDE", "Hostile Pack", goal, 20L * 95L, ticks);
					dirtySave = true;
					progressChanged = true;
				} else if (world.isThundering() && nearbyHostiles.size() >= 2 && world.random.nextInt(3) == 0) {
					int goal = 5 + world.random.nextInt(4);
					triggerUrgentQuest(player, profile, "STORM_TRIAL", "Tempest Monsters", goal, 20L * 110L, ticks);
					dirtySave = true;
					progressChanged = true;
				} else if (World.NETHER.equals(world.getRegistryKey()) && nearbyHostiles.size() >= 3 && world.random.nextInt(5) == 0) {
					int goal = 6 + world.random.nextInt(4);
					triggerUrgentQuest(player, profile, "HELLGATE_BLITZ", "Crimson Denizens", goal, 20L * 105L, ticks);
					dirtySave = true;
					progressChanged = true;
				} else if (World.OVERWORLD.equals(world.getRegistryKey())
						&& tod >= 13500L && tod <= 21500L
						&& nearbyHostiles.size() >= 3
						&& world.random.nextInt(6) == 0) {
					int goal = 6 + world.random.nextInt(4);
					triggerUrgentQuest(player, profile, "MOONLIGHT_HUNT", "Blood Moon Beasts", goal, 20L * 105L, ticks);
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
			// Passive Livestock / Fish Forage check for Daily Slot C ("FORAGE_SUPPLIES")
			if ((entity instanceof AnimalEntity || entity instanceof WaterAnimalEntity)
					&& "FORAGE_SUPPLIES".equals(profile.dailyTypeC)
					&& profile.dailyBlocksMined < profile.dailyBlocksGoal) {
				boolean wasDailyDone = isDailyComplete(profile);
				profile.dailyBlocksMined = Math.min(profile.dailyBlocksGoal, profile.dailyBlocksMined + 1);
				HardcoreStateManager.save(server);
				if (!wasDailyDone && isDailyComplete(profile)) {
					notifyDailyReadyToClaim(killer, profile);
				} else {
					sendLiveUpdate(killer, profile, "", "", "", "", ACCENT_CYAN);
				}
			}
			return;
		}

		// Credit kill to attacking Shadow Soldier if a Shadow dealt the final blow
		creditShadowKillIfApplicable(killer, source, profile);

		RuntimeTracker tracker = TRACKERS.computeIfAbsent(killer.getUuid(), k -> new RuntimeTracker());
		long nowTick = server.getTicks();
		ServerWorld world = killer.getEntityWorld();

		profile.systemTotalMonstersSlain++;
		boolean wasDailyDone = isDailyComplete(profile);
		boolean wasMainDone = isMainScenarioComplete(profile);
		boolean wasBountyDone = isBountyComplete(profile);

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
			spawnAriseSoulForMonarch(killer, profile, (MobEntity) entity, isBoss, nowTick);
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

		// Classify monster & combat technique for varied Quests & Bounties
		String entPath = Registries.ENTITY_TYPE.getId(entity.getType()).getPath();
		boolean isUndead = entity.getType().isIn(UNDEAD_ENTITY_TAG)
				|| entity instanceof WitherEntity
				|| entity instanceof AbstractSkeletonEntity
				|| entity instanceof HuskEntity;
		boolean isPest = entity.getType().isIn(ARTHROPOD_ENTITY_TAG)
				|| entity instanceof CreeperEntity
				|| entPath.contains("spider")
				|| entPath.contains("slime")
				|| entPath.contains("silverfish")
				|| entPath.contains("phantom");
		boolean isProjectileKill = source != null && source.getSource() instanceof ProjectileEntity;
		boolean isCritOrSkillKill = (nowTick - tracker.lastCritHitTick <= 35L)
				|| (nowTick - tracker.lastRuneCastTick <= 20L * 8L);
		boolean isShadowKill = (source != null && extractShadowOwnerUuid(source.getAttacker()) != null);
		boolean hasActiveShadows = isShadowKill || (profile.shadowsSummoned && profile.shadowArmy != null && !profile.shadowArmy.isEmpty());
		boolean isElite = isBoss
				|| entity.getMaxHealth() >= 26.0F
				|| entity.getType().isIn(RAIDERS_ENTITY_TAG)
				|| entity instanceof BlazeEntity
				|| entity instanceof WitherSkeletonEntity
				|| entity instanceof RavagerEntity
				|| entity instanceof EvokerEntity
				|| entPath.contains("enderman")
				|| entPath.contains("piglin_brute")
				|| entPath.contains("witch")
				|| entPath.contains("breeze")
				|| entPath.contains("guardian");
		long tod = world.getTimeOfDay() % 24000L;
		boolean isDarkOrNight = (tod >= 12500L && tod <= 23500L)
				|| !World.OVERWORLD.equals(world.getRegistryKey())
				|| world.getLightLevel(entity.getBlockPos()) <= 7;

		// 4. Randomized Daily Slot B Kill Objective
		if (profile.dailyMobKills < profile.dailyMobGoal) {
			boolean countsDailyB = switch (profile.dailyTypeB) {
				case "SLAY_UNDEAD" -> isUndead;
				case "SLAY_PESTS" -> isPest;
				case "RANGED_CRIT_SKILL" -> isProjectileKill || isCritOrSkillKill;
				case "DARK_NIGHT_HUNT" -> isDarkOrNight;
				case "ELITE_OR_SHADOW" -> isElite || hasActiveShadows;
				default -> true; // SLAY_ANY & FLAWLESS_STREAK
			};
			if (countsDailyB) {
				profile.dailyMobKills = Math.min(profile.dailyMobGoal, profile.dailyMobKills + 1);
			}
		}

		// 5. Multi-Branch Main Scenario Kill Objectives
		int mVar = Math.floorMod(profile.mainVariant < 0 ? 0 : profile.mainVariant, 3);
		ScenarioDef mDef = getMainScenarioDef(profile.mainChapter, mVar);
		switch (profile.mainChapter) {
			case 1 -> {
				if (mVar == 1) {
					profile.mainProgressA = Math.min(mDef.goalA(), profile.mainProgressA + 1);
				}
			}
			case 2 -> {
				if (mVar == 1 && (isPest || isUndead)) {
					profile.mainProgressA = Math.min(mDef.goalA(), profile.mainProgressA + 1);
				} else if (mVar == 2) {
					profile.mainProgressB = Math.min(mDef.goalB(), profile.mainProgressB + 1);
				}
			}
			case 3 -> {
				if (mVar == 0) {
					profile.mainProgressA = Math.min(mDef.goalA(), profile.mainProgressA + 1);
				} else if (mVar == 1) {
					if (isProjectileKill || isCritOrSkillKill) {
						profile.mainProgressA = Math.min(mDef.goalA(), profile.mainProgressA + 1);
					}
					profile.mainProgressB = Math.min(mDef.goalB(), profile.mainProgressB + 1);
				} else {
					profile.mainProgressA = Math.min(mDef.goalA(), profile.mainProgressA + 1);
					profile.mainProgressB = Math.min(mDef.goalB(), profile.mainProgressB + 1);
				}
			}
			case 5 -> {
				if (World.NETHER.equals(world.getRegistryKey())) {
					if (mVar == 0) {
						profile.mainProgressA = 1;
						profile.mainProgressB = Math.min(mDef.goalB(), profile.mainProgressB + 1);
					} else if (mVar == 2) {
						profile.mainProgressB = Math.min(mDef.goalB(), profile.mainProgressB + 1);
					}
				}
			}
			case 6 -> {
				boolean isFortressSentinel = entity instanceof BlazeEntity || entity instanceof WitherSkeletonEntity;
				if (mVar == 0 && isFortressSentinel) {
					profile.mainProgressA = Math.min(mDef.goalA(), profile.mainProgressA + 1);
				} else if (mVar == 1 && (isFortressSentinel || World.NETHER.equals(world.getRegistryKey())
						|| entPath.contains("piglin") || entPath.contains("hoglin") || entPath.contains("ghast"))) {
					profile.mainProgressA = Math.min(mDef.goalA(), profile.mainProgressA + 1);
				} else if (mVar == 2) {
					if (isFortressSentinel) {
						profile.mainProgressA = Math.min(mDef.goalA(), profile.mainProgressA + 1);
					}
					if (isProjectileKill || isCritOrSkillKill) {
						profile.mainProgressB = Math.min(mDef.goalB(), profile.mainProgressB + 1);
					}
				}
			}
			case 7 -> {
				if (mVar == 2 && World.NETHER.equals(world.getRegistryKey())) {
					profile.mainProgressB = Math.min(mDef.goalB(), profile.mainProgressB + 1);
				}
			}
			case 8 -> {
				if (mVar == 0) {
					profile.mainProgressA = Math.min(mDef.goalA(), profile.mainProgressA + 1);
				} else if (mVar == 1) {
					if (hasActiveShadows || isCritOrSkillKill) {
						profile.mainProgressA = Math.min(mDef.goalA(), profile.mainProgressA + 1);
					}
					profile.mainProgressB = Math.min(mDef.goalB(), profile.mainProgressB + 1);
				} else {
					if (isElite) {
						profile.mainProgressA = Math.min(mDef.goalA(), profile.mainProgressA + 1);
					}
					profile.mainProgressB = Math.min(mDef.goalB(), profile.mainProgressB + 1);
				}
			}
			case 9 -> {
				boolean isApex = entity instanceof WardenEntity || entity instanceof ElderGuardianEntity
						|| entity instanceof RavagerEntity || entity instanceof EvokerEntity || isBoss;
				if (mVar == 0 && isApex) {
					profile.mainProgressA = 1;
				} else if (mVar == 1) {
					if (isApex) {
						profile.mainProgressA = mDef.goalA();
					} else if (isElite) {
						profile.mainProgressA = Math.min(mDef.goalA(), profile.mainProgressA + 1);
					}
				} else if (mVar == 2) {
					if (isApex) profile.mainProgressA = 1;
					if (isProjectileKill || isCritOrSkillKill) {
						profile.mainProgressB = Math.min(mDef.goalB(), profile.mainProgressB + 1);
					}
				}
			}
			case 10 -> {
				if (entity instanceof WitherEntity) {
					profile.mainProgressA = 1;
				}
				if (mVar != 0 && isUndead) {
					profile.mainProgressB = Math.min(mDef.goalB(), profile.mainProgressB + 1);
				}
			}
			case 11 -> {
				if (entity instanceof EnderDragonEntity) {
					profile.mainProgressA = 1;
				}
			}
			default -> {
				if (profile.mainChapter >= 12) {
					boolean okGateKill = switch (mVar) {
						case 1 -> isProjectileKill || isCritOrSkillKill;
						case 2 -> isElite || hasActiveShadows;
						default -> true;
					};
					if (okGateKill) {
						profile.mainProgressA = Math.min(mDef.goalA(), profile.mainProgressA + 1);
					}
				}
			}
		}

		// 6. Rotating Bounty Contract Kill Objectives
		if (profile.bountyProg < profile.bountyGoal) {
			boolean countsBounty = switch (profile.bountyType) {
				case "BNT_UNDEAD" -> isUndead;
				case "BNT_PESTS" -> isPest;
				case "BNT_SNIPER" -> isProjectileKill;
				case "BNT_EXECUTIONER" -> isCritOrSkillKill;
				case "BNT_ELITE" -> isElite;
				case "BNT_NIGHT" -> isDarkOrNight;
				case "BNT_STREAK" -> true;
				default -> false;
			};
			if (countsBounty) {
				profile.bountyProg = Math.min(profile.bountyGoal, profile.bountyProg + 1);
			}
		}

		// 7. Urgent Quest Kill Objectives
		boolean urgentCompletedNow = false;
		if (!profile.urgentQuestType.isEmpty()) {
			if ("BOSS".equals(profile.urgentQuestType) && isBoss) {
				profile.urgentProgress = profile.urgentGoal;
				completeUrgentQuest(killer, profile);
				urgentCompletedNow = true;
			} else if ("HORDE".equals(profile.urgentQuestType)
					|| "SURVIVE_LOW_HP".equals(profile.urgentQuestType)
					|| "STORM_TRIAL".equals(profile.urgentQuestType)
					|| "MOONLIGHT_HUNT".equals(profile.urgentQuestType)
					|| "HELLGATE_BLITZ".equals(profile.urgentQuestType)) {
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
		} else if (!wasBountyDone && isBountyComplete(profile)) {
			notifyBountyReadyToClaim(killer, profile);
		} else if (!urgentCompletedNow && !leveledUp && !unlockedSecretTitle) {
			sendLiveUpdate(killer, profile, "", "", "", "", ACCENT_CYAN);
		}
	}

	// =========================================================================
	// Block Broken -> Daily, Main Scenario, Bounty & « Vein Sovereign » Title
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
		boolean isStoneOrRock = state.isIn(BlockTags.BASE_STONE_OVERWORLD)
				|| state.isIn(BlockTags.BASE_STONE_NETHER)
				|| state.isOf(Blocks.COBBLESTONE)
				|| state.isOf(Blocks.COBBLED_DEEPSLATE)
				|| state.isOf(Blocks.OBSIDIAN)
				|| state.isOf(Blocks.CRYING_OBSIDIAN)
				|| state.isOf(Blocks.BLACKSTONE)
				|| state.isOf(Blocks.END_STONE);
		boolean isMatureCropOrPlant = (state.getBlock() instanceof CropBlock crop && crop.isMature(state))
				|| state.isOf(Blocks.SUGAR_CANE)
				|| state.isOf(Blocks.BAMBOO)
				|| state.isOf(Blocks.PUMPKIN)
				|| state.isOf(Blocks.MELON)
				|| state.isOf(Blocks.NETHER_WART)
				|| state.isOf(Blocks.COCOA)
				|| state.isOf(Blocks.SWEET_BERRY_BUSH)
				|| state.isOf(Blocks.CACTUS)
				|| state.isOf(Blocks.BROWN_MUSHROOM)
				|| state.isOf(Blocks.RED_MUSHROOM)
				|| state.isOf(Blocks.KELP);
		boolean isGemOrConduitOre = state.isIn(BlockTags.DIAMOND_ORES)
				|| state.isIn(BlockTags.EMERALD_ORES)
				|| state.isIn(BlockTags.LAPIS_ORES)
				|| state.isIn(BlockTags.REDSTONE_ORES)
				|| state.isIn(BlockTags.GOLD_ORES)
				|| state.isOf(Blocks.NETHER_QUARTZ_ORE)
				|| state.isOf(Blocks.NETHER_GOLD_ORE)
				|| state.isOf(Blocks.ANCIENT_DEBRIS);

		if (!isLog && !isOre && !isStoneOrRock && !isMatureCropOrPlant) {
			return;
		}

		boolean changed = false;
		boolean wasDailyDone = isDailyComplete(profile);
		boolean wasMainDone = isMainScenarioComplete(profile);
		boolean wasBountyDone = isBountyComplete(profile);

		if (isLog || isOre || isStoneOrRock) {
			profile.systemTotalBlocksMined++;
		}
		boolean unlockedMiningTitle = false;
		if (profile.systemTotalBlocksMined >= 120) {
			unlockedMiningTitle = unlockTitleIfAbsent(player, profile, "ore_sovereign", true);
			if (unlockedMiningTitle) {
				applyHunterAttributes(player, profile);
				changed = true;
			}
		}

		// 1. Randomized Daily Slot C Resource Objective
		if (profile.dailyBlocksMined < profile.dailyBlocksGoal) {
			boolean countsDailyC = switch (profile.dailyTypeC) {
				case "MINE_ORES" -> isOre;
				case "FELL_TIMBER" -> isLog;
				case "HARVEST_CROPS" -> isMatureCropOrPlant;
				case "DEEP_DELVE" -> (pos.getY() < 32 || !World.OVERWORLD.equals(world.getRegistryKey())) && (isStoneOrRock || isOre);
				case "FORAGE_SUPPLIES" -> state.isIn(BlockTags.COAL_ORES) || isMatureCropOrPlant;
				default -> isStoneOrRock || isOre || isLog; // EXCAVATE_ROCK
			};
			if (countsDailyC) {
				profile.dailyBlocksMined = Math.min(profile.dailyBlocksGoal, profile.dailyBlocksMined + 1);
				changed = true;
			}
		}

		// 2. Multi-Branch Main Scenario Block Objectives
		int mVar = Math.floorMod(profile.mainVariant < 0 ? 0 : profile.mainVariant, 3);
		ScenarioDef def = getMainScenarioDef(profile.mainChapter, mVar);
		switch (profile.mainChapter) {
			case 1 -> {
				if (mVar == 0) {
					if (isLog && profile.mainProgressA < def.goalA()) {
						profile.mainProgressA = Math.min(def.goalA(), profile.mainProgressA + 1);
						changed = true;
					} else if ((isStoneOrRock || isOre) && profile.mainProgressB < def.goalB()) {
						profile.mainProgressB = Math.min(def.goalB(), profile.mainProgressB + 1);
						changed = true;
					}
				} else if (mVar == 2 && isLog && profile.mainProgressB < def.goalB()) {
					profile.mainProgressB = Math.min(def.goalB(), profile.mainProgressB + 1);
					changed = true;
				}
			}
			case 2 -> {
				if (mVar == 0 && (state.isIn(BlockTags.COAL_ORES) || state.isIn(BlockTags.IRON_ORES)
						|| state.isIn(BlockTags.COPPER_ORES) || isOre)) {
					if (profile.mainProgressA < def.goalA()) {
						profile.mainProgressA = Math.min(def.goalA(), profile.mainProgressA + 1);
						changed = true;
					}
				} else if (mVar == 1 && isOre && profile.mainProgressB < def.goalB()) {
					profile.mainProgressB = Math.min(def.goalB(), profile.mainProgressB + 1);
					changed = true;
				} else if (mVar == 2 && pos.getY() < 24 && (isStoneOrRock || isOre) && profile.mainProgressA < def.goalA()) {
					profile.mainProgressA = Math.min(def.goalA(), profile.mainProgressA + 1);
					changed = true;
				}
			}
			case 4 -> {
				boolean isDiamondOrEmerald = state.isIn(BlockTags.DIAMOND_ORES) || state.isIn(BlockTags.EMERALD_ORES);
				if (mVar == 0 && isDiamondOrEmerald && profile.mainProgressA < def.goalA()) {
					profile.mainProgressA = Math.min(def.goalA(), profile.mainProgressA + 1);
					changed = true;
				} else if (mVar == 1) {
					if ((state.isIn(BlockTags.REDSTONE_ORES) || state.isIn(BlockTags.LAPIS_ORES)
							|| state.isIn(BlockTags.GOLD_ORES) || state.isOf(Blocks.NETHER_GOLD_ORE))
							&& profile.mainProgressA < def.goalA()) {
						profile.mainProgressA = Math.min(def.goalA(), profile.mainProgressA + 1);
						changed = true;
					}
					if (isDiamondOrEmerald && profile.mainProgressB < def.goalB()) {
						profile.mainProgressB = Math.min(def.goalB(), profile.mainProgressB + 1);
						changed = true;
					}
				} else if (mVar == 2) {
					if (pos.getY() < 0 && (isStoneOrRock || isOre) && profile.mainProgressA < def.goalA()) {
						profile.mainProgressA = Math.min(def.goalA(), profile.mainProgressA + 1);
						changed = true;
					}
					if (isDiamondOrEmerald && profile.mainProgressB < def.goalB()) {
						profile.mainProgressB = Math.min(def.goalB(), profile.mainProgressB + 1);
						changed = true;
					}
				}
			}
			case 5 -> {
				if (mVar == 1 && (state.isOf(Blocks.NETHER_QUARTZ_ORE) || state.isOf(Blocks.NETHER_GOLD_ORE)
						|| state.isIn(BlockTags.GOLD_ORES) || state.isOf(Blocks.ANCIENT_DEBRIS))) {
					if (World.NETHER.equals(world.getRegistryKey())) {
						profile.mainProgressA = 1;
					}
					if (profile.mainProgressB < def.goalB()) {
						profile.mainProgressB = Math.min(def.goalB(), profile.mainProgressB + 1);
						changed = true;
					}
				}
			}
			case 7 -> {
				if (mVar == 0 && state.isOf(Blocks.ANCIENT_DEBRIS) && profile.mainProgressA < def.goalA()) {
					profile.mainProgressA = Math.min(def.goalA(), profile.mainProgressA + 1);
					changed = true;
				} else if (mVar == 1) {
					if ((state.isOf(Blocks.OBSIDIAN) || state.isOf(Blocks.CRYING_OBSIDIAN))
							&& profile.mainProgressA < def.goalA()) {
						profile.mainProgressA = Math.min(def.goalA(), profile.mainProgressA + 1);
						changed = true;
					}
					if (state.isOf(Blocks.ANCIENT_DEBRIS) && profile.mainProgressB < def.goalB()) {
						profile.mainProgressB = Math.min(def.goalB(), profile.mainProgressB + 1);
						changed = true;
					}
				} else if (mVar == 2 && ((World.NETHER.equals(world.getRegistryKey()) && isOre) || state.isOf(Blocks.ANCIENT_DEBRIS))) {
					if (profile.mainProgressA < def.goalA()) {
						profile.mainProgressA = Math.min(def.goalA(), profile.mainProgressA + 1);
						changed = true;
					}
				}
			}
			default -> {
				if (profile.mainChapter >= 12) {
					if (mVar == 0 && isOre && profile.mainProgressB < def.goalB()) {
						profile.mainProgressB = Math.min(def.goalB(), profile.mainProgressB + 1);
						changed = true;
					} else if (mVar == 1 && (isGemOrConduitOre || (pos.getY() < 16 && isOre)) && profile.mainProgressB < def.goalB()) {
						profile.mainProgressB = Math.min(def.goalB(), profile.mainProgressB + 1);
						changed = true;
					}
				}
			}
		}

		// 3. Rotating Bounty Contract Mining / Foraging Objectives
		if (profile.bountyProg < profile.bountyGoal) {
			boolean countsBounty = switch (profile.bountyType) {
				case "BNT_ORES" -> isOre;
				case "BNT_GEMS" -> isGemOrConduitOre;
				case "BNT_ABYSS" -> (pos.getY() < 12 || !World.OVERWORLD.equals(world.getRegistryKey())) && (isStoneOrRock || isOre);
				case "BNT_TIMBER" -> isLog;
				case "BNT_HARVEST" -> isMatureCropOrPlant;
				default -> false;
			};
			if (countsBounty) {
				profile.bountyProg = Math.min(profile.bountyGoal, profile.bountyProg + 1);
				changed = true;
			}
		}

		// 4. Urgent Quest ("ABYSS_VEIN" Subterranean Mana Surge!)
		long nowTick = server.getTicks();
		boolean urgentDoneNow = false;
		if ("ABYSS_VEIN".equals(profile.urgentQuestType)) {
			if (isOre || (pos.getY() < 24 && isStoneOrRock)) {
				profile.urgentProgress = Math.min(profile.urgentGoal, profile.urgentProgress + 1);
				changed = true;
				if (profile.urgentProgress >= profile.urgentGoal) {
					completeUrgentQuest(player, profile);
					urgentDoneNow = true;
				}
			}
		} else if (profile.urgentQuestType.isEmpty()
				&& isOre
				&& (pos.getY() < 16 || World.NETHER.equals(world.getRegistryKey()))
				&& nowTick >= profile.urgentCooldownEndTick
				&& world.random.nextInt(14) == 0) {
			triggerUrgentQuest(player, profile, "ABYSS_VEIN", "Mana-Infused Veins", 8 + world.random.nextInt(5), 20L * 95L, nowTick);
			HardcoreStateManager.save(server);
			return;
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
		} else if (!wasBountyDone && isBountyComplete(profile)) {
			HardcoreStateManager.save(server);
			notifyBountyReadyToClaim(player, profile);
		} else if (!unlockedMiningTitle && !urgentDoneNow) {
			RuntimeTracker tracker = TRACKERS.computeIfAbsent(player.getUuid(), k -> new RuntimeTracker());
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

		// Vanilla Jump-Crit detection -> counts toward tactical Crit/Skill quests & bounties!
		if (player.fallDistance > 0.0D && !player.isOnGround() && !player.isTouchingWater() && !player.hasVehicle()) {
			tracker.lastCritHitTick = nowTick;
		}

		// Shadow Stealth Ambush Critical Strike (2.4x Damage!)
		if (tracker.stealthAmbushUntilTick > nowTick) {
			tracker.stealthAmbushUntilTick = 0L;
			tracker.lastCritHitTick = nowTick;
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
				tracker.lastCritHitTick = nowTick;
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

			// Reset incomplete Flawless Streak objectives when struck by an enemy!
			if ((livingAttacker instanceof Monster || livingAttacker instanceof HostileEntity || isBossEntity(livingAttacker))
					&& finalAmount >= 0.5F) {
				boolean streakReset = false;
				if ("FLAWLESS_STREAK".equals(profile.dailyTypeB)
						&& profile.dailyMobKills > 0
						&& profile.dailyMobKills < profile.dailyMobGoal) {
					profile.dailyMobKills = 0;
					streakReset = true;
				}
				if ("BNT_STREAK".equals(profile.bountyType)
						&& profile.bountyProg > 0
						&& profile.bountyProg < profile.bountyGoal) {
					profile.bountyProg = 0;
					streakReset = true;
				}
				if (profile.mainChapter == 3 && Math.floorMod(profile.mainVariant, 3) == 2) {
					ScenarioDef sDef = getMainScenarioDef(3, 2);
					if (profile.mainProgressA > 0 && profile.mainProgressA < sDef.goalA()) {
						profile.mainProgressA = 0;
						streakReset = true;
					}
				}
				if (streakReset) {
					MinecraftServer srv = victim.getEntityWorld().getServer();
					if (srv != null) HardcoreStateManager.save(srv);
				}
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
			return "System Quest: " + (profile.systemMasterEnabled ? "ON" : "OFF");
		}

		if (!profile.systemMasterEnabled) {
			return "System Quest is OFF · Enable in {KEY_MENU} → System Quest";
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
							"Unlocked « Bloodlust » {KEY_SKILL} · Open System {KEY_SYSTEM}",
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
					int tier = MathHelper.clamp(profile.dailyTier, 0, 2);
					double tierMult = tier == 2 ? 2.2D : (tier == 1 ? 1.5D : 1.0D);
					long gold = scaleGoldWithBonuses(profile, Math.round((200L + rank * 65L) * tierMult));
					int exp = (int) Math.round((150 + rank * 55) * tierMult);
					int sp = tier == 2 ? 6 : (tier == 1 ? 4 : 3);
					profile.systemCoins += gold;
					profile.systemStatPoints += sp;
					String boxLabel;
					if (tier == 2) {
						profile.systemBlessedBoxes += 1;
						profile.systemSovereignBoxes += 1;
						boxLabel = "+1× Sovereign Box & +1× Blessed Box";
					} else if (tier == 1) {
						profile.systemBlessedBoxes += 2;
						boxLabel = "+2× Blessed Mystery Boxes";
					} else {
						profile.systemBlessedBoxes += 1;
						boxLabel = "+1× Blessed Mystery Box";
					}
					grantFullStatusRecovery(player);
					grantSystemExp(player, profile, exp, false);
					HardcoreStateManager.save(server);
					world.playSound(null, player.getX(), player.getY(), player.getZ(),
							SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.85F, 1.25F);
					sendLiveUpdate(player, profile, "quest_done",
							"[ DAILY QUEST CLEARED ]",
							"Full Recovery + " + sp + " SP + " + gold + "G",
							"Bonus Reward: " + boxLabel,
							tier == 2 ? ACCENT_GOLD : ACCENT_EMERALD);
				}
				return "";
			}
			case "system_reroll_daily" -> {
				if (profile.dailyClaimed) {
					return "Today's Daily Quest is already claimed (Buy Daily Reset Ticket in STORE to run another!)";
				}
				boolean usedFree = false;
				if (profile.dailyFreeRerolls > 0) {
					profile.dailyFreeRerolls--;
					usedFree = true;
				} else {
					long cost = 75L;
					if (profile.systemCoins < cost) {
						playServerSound(world, player, "block.note_block.bass", 0.7F, 0.75F);
						return "Need 75G to reroll today's Daily Quest";
					}
					profile.systemCoins -= cost;
				}
				long day = Math.max(0L, server.getOverworld().getTimeOfDay() / 24000L);
				RuntimeTracker tracker = TRACKERS.computeIfAbsent(player.getUuid(), k -> new RuntimeTracker());
				resetDailyForDay(world.random, profile, day, false, tracker);
				HardcoreStateManager.save(server);
				playServerSound(world, player, "block.enchantment_table.use", 0.85F, 1.35F);
				sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
				return (usedFree ? "Free Reroll → " : "Rerolled (-75G) → ") + profile.dailyTitle;
			}
			case "system_claim_main" -> {
				if (isMainScenarioComplete(profile)) {
					ScenarioDef def = getMainScenarioDef(profile.mainChapter, profile.mainVariant);
					long gold = scaleGoldWithBonuses(profile, def.goldReward());
					profile.systemCoins += gold;
					profile.systemStatPoints += def.spReward();
					profile.systemBlessedBoxes += def.blessedBoxes();
					profile.systemSovereignBoxes += def.sovereignBoxes();
					profile.systemTotalQuestsCleared++;
					int clearedChap = profile.mainChapter;
					profile.mainChapter++;
					profile.mainVariant = world.random.nextInt(3);
					profile.mainProgressA = 0;
					profile.mainProgressB = 0;
					profile.mainClaimed = false;
					RuntimeTracker tracker = TRACKERS.computeIfAbsent(player.getUuid(), k -> new RuntimeTracker());
					tracker.mainBiomes.clear();
					tracker.mainDistBuffer = 0.0;
					if (profile.mainChapter == 5 && profile.mainVariant != 2 && World.NETHER.equals(world.getRegistryKey())) {
						profile.mainProgressA = 1;
					}
					grantSystemExp(player, profile, def.expReward(), false);
					HardcoreStateManager.save(server);
					world.playSound(null, player.getX(), player.getY(), player.getZ(),
							SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.95F, 1.1F);
					ScenarioDef nextDef = getMainScenarioDef(profile.mainChapter, profile.mainVariant);
					sendLiveUpdate(player, profile, "quest_done",
							"[ SCENARIO #" + clearedChap + " CLEARED ]",
							"+" + gold + "G · +" + def.spReward() + " SP · +" + def.expReward() + " EXP",
							"Next: " + nextDef.title(),
							ACCENT_GOLD);
				}
				return "";
			}
			case "system_claim_bounty" -> {
				if (isBountyComplete(profile)) {
					BountyDef finishedDef = getBountyDef(profile.bountyType);
					int rank = getRankIndex(profile.systemLevel);
					BountyReward rw = computeBountyReward(profile.bountyRarity, rank);
					long gold = scaleGoldWithBonuses(profile, rw.gold());
					profile.systemCoins += gold;
					profile.systemStatPoints += rw.sp();
					profile.systemBlessedBoxes += rw.blessedBoxes();
					profile.systemSovereignBoxes += rw.sovereignBoxes();
					profile.systemTotalQuestsCleared++;
					int clearedRarity = profile.bountyRarity;

					RuntimeTracker tracker = TRACKERS.computeIfAbsent(player.getUuid(), k -> new RuntimeTracker());
					rollNewBountyContract(world.random, profile, tracker);
					grantSystemExp(player, profile, rw.exp(), false);
					HardcoreStateManager.save(server);
					world.playSound(null, player.getX(), player.getY(), player.getZ(),
							SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.88F, 1.3F);

					BountyDef nextBounty = getBountyDef(profile.bountyType);
					sendLiveUpdate(player, profile, "quest_done",
							"[ BOUNTY CONTRACT CLEARED ]",
							finishedDef.title() + " — +" + gold + "G & +" + rw.sp() + " SP",
							"New [" + BOUNTY_RARITY_NAMES[profile.bountyRarity] + "] Contract: " + nextBounty.title(),
							clearedRarity >= 2 ? ACCENT_GOLD : ACCENT_EMERALD);
				}
				return "";
			}
			case "system_reroll_bounty" -> {
				long cost = 40L;
				if (profile.systemCoins < cost) {
					playServerSound(world, player, "block.note_block.bass", 0.7F, 0.75F);
					return "Need 40G to refresh Bounty Contract";
				}
				profile.systemCoins -= cost;
				RuntimeTracker tracker = TRACKERS.computeIfAbsent(player.getUuid(), k -> new RuntimeTracker());
				rollNewBountyContract(world.random, profile, tracker);
				HardcoreStateManager.save(server);
				playServerSound(world, player, "block.amethyst_block.chime", 0.85F, 1.28F);
				sendLiveUpdate(player, profile, "", "", "", "", ACCENT_CYAN);
				return "New [" + BOUNTY_RARITY_NAMES[profile.bountyRarity] + "] Bounty: " + getBountyDef(profile.bountyType).title();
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
						RuntimeTracker tr = TRACKERS.computeIfAbsent(player.getUuid(), k -> new RuntimeTracker());
						resetDailyForDay(world.random, profile, day, false, tr);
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
					return "Equipped {KEY_SKILL}: « " + getRuneDef(runeId).name() + " »";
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
					Text.literal("« ARISE » Army Full " + maxCap + "/" + maxCap + " · Dismiss in [")
							.append(Text.keybind("key.hardcore_tools.system_quest"))
							.append(Text.literal("] → SHADOWS"))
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

			world.spawnParticles(ParticleTypes.LARGE_SMOKE, nearest.pos.x, nearest.pos.y + 0.35, nearest.pos.z,
					22, 0.40, 0.35, 0.40, 0.03);
			world.spawnParticles(ParticleTypes.REVERSE_PORTAL, nearest.pos.x, nearest.pos.y + 0.75, nearest.pos.z,
					28, 0.35, 0.65, 0.35, 0.06);
			world.spawnParticles(ParticleTypes.WITCH, nearest.pos.x, nearest.pos.y + 0.55, nearest.pos.z,
					18, 0.38, 0.50, 0.38, 0.03);
			world.spawnParticles(ParticleTypes.SCULK_SOUL, nearest.pos.x, nearest.pos.y + 0.8, nearest.pos.z,
					14, 0.35, 0.55, 0.35, 0.04);
			playServerSound(world, player, "block.beacon.power_select", 0.95F, 0.72F);
			playServerSound(world, player, "block.end_portal_frame.fill", 0.90F, 0.85F);

			if (profile.systemTotalShadowsExtracted >= 3) {
				unlockTitleIfAbsent(player, profile, "monarch_of_shadows", true);
			}
			HardcoreStateManager.save(server);
			sendLiveUpdate(player, profile, "shadow_arise",
					"[ « ARISE! » EXTRACTION SUCCESS ]",
					"Shadow " + entry.name + " [" + entry.grade + "]",
					"Shadow Army: " + profile.shadowArmy.size() + " / " + getMaxShadowCapacity(profile),
					ACCENT_MONARCH_VIOLET);
		} else {
			nearest.attemptsLeft--;
			world.spawnParticles(ParticleTypes.SMOKE, nearest.pos.x, nearest.pos.y + 0.6, nearest.pos.z,
					10, 0.25, 0.35, 0.25, 0.02);
			playServerSound(world, player, "block.respawn_anchor.deplete", 0.75F, 0.65F);
			if (nearest.attemptsLeft <= 0) {
				tracker.ariseSouls.remove(nearest);
				player.sendMessage(
						Text.literal("« EXTRACTION FAILED » " + nearest.mobName + "'s shadow faded.")
								.formatted(Formatting.GRAY),
						true
				);
			} else {
				player.sendMessage(
						Text.literal("« ARISE... » Failed · " + nearest.attemptsLeft + " tries left")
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
					Text.literal("« SHADOW » No shadows yet · Slay a mob and press [")
							.append(Text.keybind("key.hardcore_tools.shadow_arise"))
							.append(Text.literal("] near its soul"))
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
					Text.literal("« COME FORTH » Summoned " + profile.shadowArmy.size() + " Shadow Soldiers!")
							.formatted(Formatting.LIGHT_PURPLE),
					true
			);
		} else {
			despawnPlayerShadows(server, tracker);
			world.spawnParticles(ParticleTypes.SCULK_SOUL, player.getX(), player.getY() + 0.3, player.getZ(),
					10, 0.4, 0.2, 0.4, 0.02);
			playServerSound(world, player, "block.beacon.deactivate", 0.75F, 0.80F);
			player.sendMessage(
					Text.literal("« RETURN » Shadow Army recalled.")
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

		mob.setCustomName(formatShadowCustomName(entry));
		mob.setCustomNameVisible(false); // Shown cleanly when hovered, keeping screen uncluttered!

		equipShadowWeaponIfEmpty(mob, entry.grade);
		applyShadowSoldierStats(mob, profile, entry);
		mob.setHealth(mob.getMaxHealth());

		if (world.spawnEntity(mob)) {
			tracker.activeShadowEntities.put(entry.uid, mob.getUuid());
			world.spawnParticles(ParticleTypes.LARGE_SMOKE, pos.x, pos.y + 0.25, pos.z, 12, 0.30, 0.25, 0.30, 0.02);
			world.spawnParticles(ParticleTypes.REVERSE_PORTAL, pos.x, pos.y + 0.60, pos.z, 16, 0.28, 0.45, 0.28, 0.04);
			world.spawnParticles(ParticleTypes.WITCH, pos.x, pos.y + 0.45, pos.z, 10, 0.28, 0.35, 0.28, 0.02);
			return mob;
		}
		return null;
	}

	private static Text formatShadowCustomName(ShadowSoldierEntry entry) {
		String grade = entry.grade == null ? "Normal" : entry.grade;
		Formatting gradeColor = switch (grade) {
			case "Commander" -> Formatting.LIGHT_PURPLE;
			case "Knight" -> Formatting.DARK_PURPLE;
			case "Elite" -> Formatting.BLUE;
			default -> Formatting.DARK_AQUA;
		};
		String rankSuffix = "Normal".equals(grade) ? "" : (" [" + grade + "]");
		return Text.literal("« Shadow " + entry.name + rankSuffix + " »")
				.formatted(gradeColor, Formatting.BOLD);
	}

	public static int shadowGradeToTier(String grade) {
		if (grade == null) return 1;
		return switch (grade) {
			case "Commander" -> 4;
			case "Knight" -> 3;
			case "Elite" -> 2;
			default -> 1;
		};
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

	private static void creditShadowKillIfApplicable(ServerPlayerEntity owner, DamageSource source, PlayerProfile profile) {
		if (source == null || source.getAttacker() == null) return;
		Entity attacker = source.getAttacker();
		String suid = extractTagWithPrefix(attacker, SHADOW_UID_PREFIX);
		if (suid == null) return;
		for (ShadowSoldierEntry s : profile.shadowArmy) {
			if (suid.equals(s.uid)) {
				s.kills++;
				String nextGrade = null;
				if ("Normal".equals(s.grade) && s.kills >= 10) {
					nextGrade = "Elite";
				} else if ("Elite".equals(s.grade) && s.kills >= 25) {
					nextGrade = "Knight";
				} else if ("Knight".equals(s.grade) && s.kills >= 60) {
					nextGrade = "Commander";
				}
				if (nextGrade != null) {
					s.grade = nextGrade;
					if (attacker instanceof MobEntity shadowMob && shadowMob.isAlive()) {
						shadowMob.setCustomName(formatShadowCustomName(s));
						equipShadowWeaponIfEmpty(shadowMob, s.grade);
						applyShadowSoldierStats(shadowMob, profile, s);
						shadowMob.setHealth(shadowMob.getMaxHealth());
						if (shadowMob.getEntityWorld() instanceof ServerWorld sw) {
							sw.spawnParticles(ParticleTypes.REVERSE_PORTAL, shadowMob.getX(), shadowMob.getY() + 0.9, shadowMob.getZ(),
									30, 0.35, 0.65, 0.35, 0.08);
							sw.spawnParticles(ParticleTypes.WITCH, shadowMob.getX(), shadowMob.getY() + 0.7, shadowMob.getZ(),
									20, 0.35, 0.50, 0.35, 0.04);
						}
					}
					if (owner != null) {
						playServerSound(owner.getEntityWorld(), owner, "block.beacon.power_select", 0.9F, 1.15F);
						sendLiveUpdate(owner, profile, "shadow_arise",
								"[ « SHADOW EVOLUTION » ]",
								"Shadow " + s.name + " -> [" + s.grade + "]",
								"Slain: " + s.kills + " · Aura & Stats Evolved!",
								ACCENT_MONARCH_VIOLET);
					}
				}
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
		tracker.lastRuneCastTick = nowTick;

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
						Text.literal("« BLOODLUST » Suppressed " + targets.size() + " enemies!")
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
						Text.literal("« QUICKSILVER DASH » Speed III · No Fall DMG")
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
						Text.literal("« SHADOW STEALTH » Invisible 8s · Next Hit 2.4× Crit")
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
								? ("« RULER'S AUTHORITY » Pulled " + affected + " foes & loot!")
								: ("« RULER'S AUTHORITY » Slammed " + affected + " foes & loot!"))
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
					def.bonusDesc() + " · Equip in {KEY_SYSTEM} → SKILLS",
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
					"Press {KEY_SKILL} in combat to cast!",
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
				String skillSuffix = newlyUnlockedSkill != null ? (" · Unlocked « " + newlyUnlockedSkill + " » {KEY_SKILL}") : "";
				if (newRank > oldRank) {
					sendLiveUpdate(player, profile, "rank_up",
							"[ RANK ASCENSION! ]",
							RANK_CODES[newRank] + " — " + RANK_TITLES[newRank],
							"Lv. " + profile.systemLevel + " · +" + ((profile.systemLevel - oldLevel) * 5) + " SP" + skillSuffix,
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

	private static boolean ensureQuestStateInitialized(Random rng, PlayerProfile profile, RuntimeTracker tracker) {
		boolean changed = false;
		if (profile.mainVariant < 0 || profile.mainVariant > 2) {
			profile.mainVariant = rng.nextInt(3);
			changed = true;
		}
		if (profile.dailyTypeA == null || profile.dailyTypeA.isBlank()
				|| profile.dailyTypeB == null || profile.dailyTypeB.isBlank()
				|| profile.dailyTypeC == null || profile.dailyTypeC.isBlank()) {
			DailyTaskDef a = pickRandomDailyTask(rng, DAILY_POOL_A, "");
			DailyTaskDef b = pickRandomDailyTask(rng, DAILY_POOL_B, "");
			DailyTaskDef c = pickRandomDailyTask(rng, DAILY_POOL_C, "");
			profile.dailyTypeA = a.id();
			profile.dailyTypeB = b.id();
			profile.dailyTypeC = c.id();
			profile.prevDailyCombo = a.id() + "|" + b.id() + "|" + c.id();
			if (profile.dailyTitle == null || profile.dailyTitle.isBlank()) {
				profile.dailyTitle = DAILY_OP_TITLES[rng.nextInt(DAILY_OP_TITLES.length)];
			}
			int rank = getRankIndex(profile.systemLevel);
			if (profile.dailyRunMeters == 0 && profile.dailyMobKills == 0 && profile.dailyBlocksMined == 0) {
				profile.dailyRunGoal = computeDailyGoal(rng, a, rank);
				profile.dailyMobGoal = computeDailyGoal(rng, b, rank);
				profile.dailyBlocksGoal = computeDailyGoal(rng, c, rank);
			}
			changed = true;
		}
		if (profile.bountyType == null || profile.bountyType.isBlank()) {
			rollNewBountyContract(rng, profile, tracker);
			changed = true;
		}
		return changed;
	}

	private static DailyTaskDef pickRandomDailyTask(Random rng, List<DailyTaskDef> pool, String avoidId) {
		List<DailyTaskDef> candidates = new ArrayList<>(pool.size());
		for (DailyTaskDef d : pool) {
			if (!d.id().equals(avoidId)) {
				candidates.add(d);
			}
		}
		if (candidates.isEmpty()) {
			candidates = pool;
		}
		return candidates.get(rng.nextInt(candidates.size()));
	}

	private static int computeDailyGoal(Random rng, DailyTaskDef def, int rank) {
		if ("BIOME_SCOUT".equals(def.id())) {
			return MathHelper.clamp(2 + (rank / 2) + rng.nextInt(2), 2, 5);
		}
		if ("FLAWLESS_STREAK".equals(def.id())) {
			return MathHelper.clamp(3 + (rank / 2) + rng.nextInt(3), 3, 10);
		}
		int raw = def.baseGoal() + rank * def.perRank();
		double jitter = 0.86D + rng.nextDouble() * 0.28D;
		int scaled = (int) Math.round(raw * jitter);
		if ("m".equals(def.unit())) {
			scaled = Math.max(20, (scaled / 5) * 5);
		}
		return Math.max(2, scaled);
	}

	private static void ensureDailyInitialized(MinecraftServer server, ServerPlayerEntity player, PlayerProfile profile, boolean silent) {
		RuntimeTracker tracker = TRACKERS.computeIfAbsent(player.getUuid(), k -> new RuntimeTracker());
		Random rng = player.getEntityWorld().random;
		boolean initChanged = ensureQuestStateInitialized(rng, profile, tracker);
		long currentDay = Math.max(0L, server.getOverworld().getTimeOfDay() / 24000L);
		if (profile.dailyQuestDay != currentDay) {
			resetDailyForDay(rng, profile, currentDay, true, tracker);
			HardcoreStateManager.save(server);
			if (!silent) {
				String tierBadge = DAILY_TIER_BADGES[MathHelper.clamp(profile.dailyTier, 0, 2)];
				int accent = profile.dailyTier == 2 ? ACCENT_GOLD : (profile.dailyTier == 1 ? ACCENT_EMERALD : ACCENT_CYAN);
				sendLiveUpdate(player, profile, "quest_new",
						"[ ! ] " + tierBadge + " ARRIVED",
						profile.dailyTitle,
						getDailySummaryLine(profile),
						accent);
			}
		} else if (initChanged) {
			HardcoreStateManager.save(server);
		}
	}

	private static void resetDailyForDay(Random rng, PlayerProfile profile, long day, boolean refreshFreeReroll, RuntimeTracker tracker) {
		int rank = getRankIndex(profile.systemLevel);
		String prevA = profile.dailyTypeA == null ? "" : profile.dailyTypeA;
		String prevB = profile.dailyTypeB == null ? "" : profile.dailyTypeB;
		String prevC = profile.dailyTypeC == null ? "" : profile.dailyTypeC;
		if ((prevA.isBlank() || prevB.isBlank() || prevC.isBlank()) && profile.prevDailyCombo != null && profile.prevDailyCombo.contains("|")) {
			String[] parts = profile.prevDailyCombo.split("\\|");
			if (parts.length >= 3) {
				prevA = parts[0];
				prevB = parts[1];
				prevC = parts[2];
			}
		}

		DailyTaskDef a = pickRandomDailyTask(rng, DAILY_POOL_A, prevA);
		DailyTaskDef b = pickRandomDailyTask(rng, DAILY_POOL_B, prevB);
		DailyTaskDef c = pickRandomDailyTask(rng, DAILY_POOL_C, prevC);

		// Roll Daily Rarity Tier: 62% Normal (0), 28% Blessed 1.5x (1), 10% Mythic 2.2x (2)
		int tierRoll = rng.nextInt(100);
		int tier = tierRoll >= 90 ? 2 : (tierRoll >= 62 ? 1 : 0);

		// Pick non-repeating Operation Title
		String prevTitle = profile.dailyTitle == null ? "" : profile.dailyTitle;
		String chosenTitle = DAILY_OP_TITLES[rng.nextInt(DAILY_OP_TITLES.length)];
		if (chosenTitle.equals(prevTitle) && DAILY_OP_TITLES.length > 1) {
			chosenTitle = DAILY_OP_TITLES[(rng.nextInt(DAILY_OP_TITLES.length - 1) + 1) % DAILY_OP_TITLES.length];
		}

		profile.dailyQuestDay = day;
		profile.dailyTitle = chosenTitle;
		profile.dailyTier = tier;
		profile.dailyTypeA = a.id();
		profile.dailyTypeB = b.id();
		profile.dailyTypeC = c.id();
		profile.prevDailyCombo = a.id() + "|" + b.id() + "|" + c.id();
		if (refreshFreeReroll) {
			profile.dailyFreeRerolls = 1;
		}

		profile.dailyRunMeters = 0;
		profile.dailyRunGoal = computeDailyGoal(rng, a, rank);
		profile.dailyMobKills = 0;
		profile.dailyMobGoal = computeDailyGoal(rng, b, rank);
		profile.dailyBlocksMined = 0;
		profile.dailyBlocksGoal = computeDailyGoal(rng, c, rank);
		profile.dailyClaimed = false;

		if (tracker != null) {
			tracker.dailyBiomes.clear();
			tracker.distanceBuffer = 0.0;
			tracker.sprintBuffer = 0.0;
			tracker.swimBuffer = 0.0;
			tracker.climbBuffer = 0.0;
			tracker.nightPatrolBuffer = 0.0;
		}
	}

	private static void rollNewBountyContract(Random rng, PlayerProfile profile, RuntimeTracker tracker) {
		int rank = getRankIndex(profile.systemLevel);
		String avoid = (profile.bountyType != null && !profile.bountyType.isBlank())
				? profile.bountyType : (profile.prevBountyType == null ? "" : profile.prevBountyType);
		List<BountyDef> candidates = new ArrayList<>(BOUNTY_DEFS.size());
		for (BountyDef b : BOUNTY_DEFS) {
			if (!b.id().equals(avoid)) {
				candidates.add(b);
			}
		}
		if (candidates.isEmpty()) {
			candidates = BOUNTY_DEFS;
		}
		BountyDef chosen = candidates.get(rng.nextInt(candidates.size()));

		// Roll Bounty Rarity: 48% Common (0), 30% Rare (1), 16% Epic (2), 6% Mythic (3)
		int rRoll = rng.nextInt(100);
		int rarity = rRoll >= 94 ? 3 : (rRoll >= 78 ? 2 : (rRoll >= 48 ? 1 : 0));

		int goal;
		if ("BNT_BIOMES".equals(chosen.id())) {
			goal = MathHelper.clamp(2 + (rarity / 2) + (rank >= 3 ? 1 : 0), 2, 5);
		} else if ("BNT_STREAK".equals(chosen.id())) {
			goal = MathHelper.clamp(4 + rarity + (rank / 3), 4, 11);
		} else {
			double mult = (1.0D + rarity * 0.22D) * (0.88D + rng.nextDouble() * 0.24D);
			goal = Math.max(3, (int) Math.round((chosen.baseGoal() + rank * chosen.perRank()) * mult));
			if ("m".equals(chosen.unit())) {
				goal = Math.max(40, (goal / 10) * 10);
			}
		}

		profile.prevBountyType = avoid;
		profile.bountyType = chosen.id();
		profile.bountyRarity = rarity;
		profile.bountyProg = 0;
		profile.bountyGoal = goal;

		if (tracker != null) {
			tracker.bountyBiomes.clear();
			tracker.bountyDistBuffer = 0.0;
		}
	}

	private static String getDailySummaryLine(PlayerProfile p) {
		DailyTaskDef a = getDailyTaskDef(p.dailyTypeA, 0);
		DailyTaskDef b = getDailyTaskDef(p.dailyTypeB, 1);
		DailyTaskDef c = getDailyTaskDef(p.dailyTypeC, 2);
		return a.label() + " · " + b.label() + " · " + c.label();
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
		int tier = MathHelper.clamp(profile.dailyTier, 0, 2);
		int sp = tier == 2 ? 6 : (tier == 1 ? 4 : 3);
		playServerSound(player.getEntityWorld(), player, "block.note_block.chime", 0.95F, 1.35F);
		sendLiveUpdate(player, profile, "quest_done",
				"[ ! ] DAILY QUEST COMPLETE",
				profile.dailyTitle,
				"Press {KEY_SYSTEM} to claim +" + sp + " SP & " + (tier == 2 ? "Sovereign Box!" : "Mystery Box!"),
				tier == 2 ? ACCENT_GOLD : ACCENT_EMERALD);
	}

	private static void notifyMainReadyToClaim(ServerPlayerEntity player, PlayerProfile profile) {
		ScenarioDef def = getMainScenarioDef(profile.mainChapter, profile.mainVariant);
		playServerSound(player.getEntityWorld(), player, "block.note_block.chime", 0.95F, 1.2F);
		sendLiveUpdate(player, profile, "quest_done",
				"[ ! ] SCENARIO CLEAR",
				def.title(),
				"Press {KEY_SYSTEM} to claim +" + def.goldReward() + "G & +" + def.spReward() + " SP!",
				ACCENT_GOLD);
	}

	private static void notifyBountyReadyToClaim(ServerPlayerEntity player, PlayerProfile profile) {
		BountyDef bDef = getBountyDef(profile.bountyType);
		BountyReward rw = computeBountyReward(profile.bountyRarity, getRankIndex(profile.systemLevel));
		playServerSound(player.getEntityWorld(), player, "block.amethyst_block.chime", 0.95F, 1.32F);
		sendLiveUpdate(player, profile, "quest_done",
				"[ ! ] BOUNTY COMPLETE",
				"[" + BOUNTY_RARITY_NAMES[MathHelper.clamp(profile.bountyRarity, 0, 3)] + "] " + bDef.title(),
				"Press {KEY_SYSTEM} to claim +" + scaleGoldWithBonuses(profile, rw.gold()) + "G & +" + rw.sp() + " SP!",
				profile.bountyRarity >= 2 ? ACCENT_GOLD : ACCENT_EMERALD);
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
		boolean wasEliteAnomaly = "STORM_TRIAL".equals(finishedType) || "HELLGATE_BLITZ".equals(finishedType);
		long gold = scaleGoldWithBonuses(profile, wasBoss ? 900L : (wasEliteAnomaly ? 540L : 420L));
		int exp = wasBoss ? 650 : (wasEliteAnomaly ? 380 : 300);
		int sp = wasBoss ? 6 : (wasEliteAnomaly ? 4 : 3);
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
				"Endure the Penalty Stalkers · Toggle Penalty in {KEY_SYSTEM}",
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
					return "RUNE STONE: « " + r.name() + " » {KEY_SKILL}!";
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
			case "STORM_TRIAL" -> "Tempest Anomaly: Thunder Cull";
			case "MOONLIGHT_HUNT" -> "Blood Moon: Midnight Purge";
			case "HELLGATE_BLITZ" -> "Crimson Breach: Nether Blitz";
			case "ABYSS_VEIN" -> "Mana Surge: Deep Vein Rush";
			default -> "Urgent Quest";
		};
	}

	public static String getUrgentSubtitle(PlayerProfile profile) {
		return switch (profile.urgentQuestType) {
			case "BOSS" -> "Eliminate " + profile.urgentTargetLabel + " (" + profile.urgentProgress + "/" + profile.urgentGoal + ")";
			case "SURVIVE_LOW_HP" -> "Survive 45s or slay " + profile.urgentGoal + " hostiles (" + profile.urgentProgress + "/" + profile.urgentGoal + ")";
			case "HORDE" -> "Slay " + profile.urgentGoal + " nearby hostiles (" + profile.urgentProgress + "/" + profile.urgentGoal + ")";
			case "STORM_TRIAL" -> "Slay " + profile.urgentGoal + " storm-charged foes (" + profile.urgentProgress + "/" + profile.urgentGoal + ")";
			case "MOONLIGHT_HUNT" -> "Slay " + profile.urgentGoal + " midnight beasts (" + profile.urgentProgress + "/" + profile.urgentGoal + ")";
			case "HELLGATE_BLITZ" -> "Slay " + profile.urgentGoal + " Nether denizens (" + profile.urgentProgress + "/" + profile.urgentGoal + ")";
			case "ABYSS_VEIN" -> "Excavate " + profile.urgentGoal + " deep ores/rock (" + profile.urgentProgress + "/" + profile.urgentGoal + ")";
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
		JsonObject shadowEntGrades = new JsonObject();
		if (tracker != null && player != null && !tracker.activeShadowEntities.isEmpty()) {
			ServerWorld pw = player.getEntityWorld();
			for (Map.Entry<String, UUID> activeEntry : tracker.activeShadowEntities.entrySet()) {
				Entity ent = pw.getEntity(activeEntry.getValue());
				if (ent != null && ent.isAlive()) {
					shadowEntIds.add(ent.getId());
					int tier = 1;
					if (p.shadowArmy != null) {
						String targetUid = activeEntry.getKey();
						for (ShadowSoldierEntry se : p.shadowArmy) {
							if (targetUid.equals(se.uid)) {
								tier = shadowGradeToTier(se.grade);
								break;
							}
						}
					}
					shadowEntGrades.addProperty(String.valueOf(ent.getId()), tier);
				}
			}
		}
		s.add("shadowEntityIds", shadowEntIds);
		s.add("shadowEntityGrades", shadowEntGrades);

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

		// Quests — Randomized Daily, Multi-Branch Main Scenario & Rotating Bounty Contracts
		DailyTaskDef dA = getDailyTaskDef(p.dailyTypeA, 0);
		DailyTaskDef dB = getDailyTaskDef(p.dailyTypeB, 1);
		DailyTaskDef dC = getDailyTaskDef(p.dailyTypeC, 2);
		s.addProperty("dailyTitle", (p.dailyTitle == null || p.dailyTitle.isBlank()) ? "Preparation to Become Strong" : p.dailyTitle);
		s.addProperty("dailyTier", MathHelper.clamp(p.dailyTier, 0, 2));
		s.addProperty("dailyFreeRerolls", Math.max(0, p.dailyFreeRerolls));
		s.addProperty("dailyLabelA", dA.label());
		s.addProperty("dailyUnitA", dA.unit());
		s.addProperty("dailyLabelB", dB.label());
		s.addProperty("dailyUnitB", dB.unit());
		s.addProperty("dailyLabelC", dC.label());
		s.addProperty("dailyUnitC", dC.unit());
		s.addProperty("dailyRun", p.dailyRunMeters);
		s.addProperty("dailyRunGoal", p.dailyRunGoal);
		s.addProperty("dailyKills", p.dailyMobKills);
		s.addProperty("dailyKillsGoal", p.dailyMobGoal);
		s.addProperty("dailyMine", p.dailyBlocksMined);
		s.addProperty("dailyMineGoal", p.dailyBlocksGoal);
		s.addProperty("dailyClaimed", p.dailyClaimed);
		s.addProperty("dawnSecsLeft", dawnSecsLeft);

		int resolvedMainVar = p.mainVariant < 0 ? 0 : Math.floorMod(p.mainVariant, 3);
		s.addProperty("mainChapter", p.mainChapter);
		s.addProperty("mainVariant", resolvedMainVar);
		s.addProperty("mainProgA", p.mainProgressA);
		s.addProperty("mainProgB", p.mainProgressB);

		BountyDef bDef = getBountyDef(p.bountyType);
		BountyReward bRw = computeBountyReward(p.bountyRarity, getRankIndex(p.systemLevel));
		s.addProperty("bountyType", bDef.id());
		s.addProperty("bountyTitle", bDef.title());
		s.addProperty("bountyObj", bDef.objLabel());
		s.addProperty("bountyUnit", bDef.unit());
		s.addProperty("bountyRarity", MathHelper.clamp(p.bountyRarity, 0, 3));
		s.addProperty("bountyProg", p.bountyProg);
		s.addProperty("bountyGoal", Math.max(1, p.bountyGoal));
		s.addProperty("bountyGold", scaleGoldWithBonuses(p, bRw.gold()));
		s.addProperty("bountySp", bRw.sp());
		s.addProperty("bountyExp", bRw.exp());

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
