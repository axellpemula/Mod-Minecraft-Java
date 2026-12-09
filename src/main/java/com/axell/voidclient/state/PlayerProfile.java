package com.axell.voidclient.state;

import java.util.ArrayList;
import java.util.List;

import com.axell.voidclient.feature.ItemUpgraderFeature;

public class PlayerProfile {
	/**
	 * Optimization: sanitize() walks every list (adaptations, waypoints, shadow army, ...)
	 * and was previously executed on EVERY getProfile() call — including per-damage-event
	 * mixin hot-paths. It now runs only once per profile until a mutation re-arms it.
	 * Gson ignores transient fields, so this never touches the save format.
	 */
	public transient boolean needsSanitize = true;

	// Protection & Vision
	public boolean immortal = false;
	public boolean fullbright = false;
	public boolean autoTotem = false;
	public boolean autoTotemOffhand = true;
	public boolean panicSaver = true;
	public int panicHpThreshold = 6; // 3.0 hearts
	public boolean returnByDeath = false;
	public int returnByDeathSeconds = 60; // 15..60s (1 minute default)
	public int returnByDeathCooldown = 0; // 0..300s (0 = always ready)
	public transient long returnByDeathReadyTick = 0L;
	public boolean timeStopEnabled = false;

	// Vein Miner & Tree Capitator
	public boolean veinMiner = false;
	public boolean treeCapitator = false;
	public int veinMaxBlocks = 64;
	public boolean veinAutoCollect = true;
	public boolean veinAutoSmelt = false;
	public boolean fastLeafDecay = true;

	// Auto Pilot (AI miner driven on the client). The ON flag is never persisted.
	public transient boolean autoPilot = false;
	public int apOreMask = com.axell.voidclient.autopilot.AutoPilotOre.DEFAULT_MASK;
	public int apPriorityMask = com.axell.voidclient.autopilot.AutoPilotOre.DEFAULT_PRIORITY;
	public int apRadius = 32;   // 16..64 blocks
	public int apMinY = -64;    // -64..320
	public int apMaxY = 64;     // -64..320
	public int apTarget = 0;    // 0 = unlimited, 1..256 ores
	public int apFleeHp = 8;    // 2..16 HP
	public boolean apFight = true;
	public boolean apEat = true;
	public boolean apTorch = true;
	public boolean apTrash = true;
	public boolean apBackpack = true;
	public boolean apCraft = true;

	// Sneak Grow
	public boolean sneakGrow = false;
	public boolean sneakGrowInstant = false;
	public int sneakGrowRadius = 4;
	public int sneakGrowSpeed = 5;
	public boolean sneakGrowParticles = true;

	// Enchantments & Upgrader
	public boolean bypassEnchantConflicts = false;
	public double upgraderPity = 0.0;
	public int upgraderFailStreak = 0;
	public transient int selectedEnchantSlot = -1;
	public transient int selectedWeaponSlot = -1;
	public transient long lastUpgradeRollSeq = 0L;
	public transient ItemUpgraderFeature.RollOutcome pendingRollOutcome = null;

	// Combat Aim (Aimbot, Silent Aim, FOV Circle, Line-of-Sight & Mob Exclusion Filter)
	public boolean aimbotEnabled = false;
	public boolean aimSilentEnabled = false;
	public boolean aimShowFovCircle = true;
	public boolean aimVisibleOnly = true;
	public boolean aimWeaponOnly = true;
	public boolean autoCritEnabled = false; // every melee hit is a critical hit
	public int aimFovDegrees = 30;   // 5..90 degrees half-angle cone
	public int aimSmoothSpeed = 50;  // 5..100 (100 = instant lock)
	public int aimMaxReach = 6;      // 3..16 blocks melee reach (ranged auto up to 48m)
	public boolean aimProtectPets = true;
	public boolean aimProtectVillagers = true;
	public boolean aimProtectPassive = true;
	public boolean aimProtectNeutral = false;
	public boolean aimProtectNamed = true;
	public boolean aimProtectPlayers = true;
	public List<String> aimExcludedMobs = new ArrayList<>();

	// Wheel of Adaptation & Head Pop-out Sub-Slot
	public static class AdaptationEntry {
		public String key = "";
		public String category = "mob"; // "mob", "proj", "effect", "env"
		public String label = "";
		public int turns = 0;
		public int needed = 4;
		public int tierIndex = 3; // 0..7 (Simple..Fundamental)
		public double points = 0.0; // Pending points toward next turn (need = 55 * needed)
		public int evoTurns = 0;
		public int evoNeeded = 4;
		public double evoPoints = 0.0; // Pending points toward next Tier II Evolution turn
		public boolean adapted = false;
		public boolean evolved = false;
		public boolean locked = false;
		public long updatedAt = 0L;
	}

	public static class AttackAdaptEntry {
		public String key = "";
		public String label = "";
		public int turns = 0; // Completed attack spins (0..needed)
		public int needed = 4; // Target turns (1..8 based on target power)
		public int subHits = 0; // 0..3 hits toward next attack spin (4 hits = +1 turn)
		public int hits = 0; // Legacy/total field kept for backward save compatibility
		public boolean locked = false;
		public long updatedAt = 0L;
	}

	public boolean wheelEquipped = false;
	public int adaptationMode = 1; // 0=Defense, 1=Balance, 2=Attack
	public int adaptationMaxSlots = 8; // 4..24
	public boolean wheelKeepOnDeath = true;
	public boolean wheelUndyingEnabled = true;
	public int totalWheelSteps = 0;
	public boolean wheelSeenFirstSpin = false;
	public transient long wheelUndyingReadyTick = 0L;
	public List<AdaptationEntry> adaptations = new ArrayList<>();
	public List<AttackAdaptEntry> attackAdaptations = new ArrayList<>();

	public static class ShadowSoldierEntry {
		public String uid = "";
		public String entityTypeId = "minecraft:zombie";
		public String name = "Shadow Soldier";
		public String grade = "Normal"; // Normal, Elite, Knight, Commander
		public int kills = 0;

		public ShadowSoldierEntry() {
		}

		public ShadowSoldierEntry(String uid, String entityTypeId, String name, String grade) {
			this.uid = uid;
			this.entityTypeId = entityTypeId;
			this.name = name;
			this.grade = grade;
		}
	}

	// Hunter System Quest ("THE SYSTEM" — Solo Leveling / Manhwa Progression)
	public boolean systemMasterEnabled = true; // Master ON/OFF switch (Pure Vanilla if false)
	public boolean systemAwakened = false;
	public int systemAwakenCountdownSecs = -1;
	public boolean systemEnabled = false;
	public boolean systemPenaltyEnabled = true;
	public boolean systemPinHud = true;
	public int systemPinnedCategory = 0; // 0=Auto, 1=Daily, 2=Main, 3=Urgent
	public int systemLevel = 1;
	public int systemExp = 0;
	public int systemStatPoints = 0;
	public int statStr = 10;
	public int statVit = 10;
	public int statAgi = 10;
	public int statLuk = 10;
	public long systemCoins = 100L;
	public int systemBlessedBoxes = 0;
	public int systemSovereignBoxes = 0;
	public int systemTotalQuestsCleared = 0;
	public int systemTotalMonstersSlain = 0;
	public int systemTotalBlocksMined = 0;
	public int systemTotalShadowsExtracted = 0;

	// Secret Titles & Active Hunter Rune Skills
	public String activeTitleId = "awakened_one";
	public List<String> unlockedTitles = new ArrayList<>();
	public String equippedRuneId = "bloodlust";
	public List<String> unlockedRunes = new ArrayList<>();

	// Shadow Extraction ("« ARISE »") Army
	public boolean shadowsSummoned = true;
	public List<ShadowSoldierEntry> shadowArmy = new ArrayList<>();

	// Daily Quest (Dynamic Randomized 3-Slot Hunter Regimen)
	public long dailyQuestDay = -1L;
	public String dailyTitle = "Preparation to Become Strong";
	public int dailyTier = 0; // 0 = Normal, 1 = Blessed (1.5x), 2 = Mythic (2.0x + Bonus Box)
	public String dailyTypeA = "";
	public String dailyTypeB = "";
	public String dailyTypeC = "";
	public String prevDailyCombo = "";
	public int dailyFreeRerolls = 1;
	public int dailyRunMeters = 0;
	public int dailyRunGoal = 250;
	public int dailyMobKills = 0;
	public int dailyMobGoal = 8;
	public int dailyBlocksMined = 0;
	public int dailyBlocksGoal = 20;
	public boolean dailyClaimed = false;

	// Main Scenario (Multi-Branch Randomized Path of the Sovereign)
	public int mainChapter = 1;
	public int mainVariant = -1;
	public int mainProgressA = 0;
	public int mainProgressB = 0;
	public boolean mainClaimed = false;

	// Rotating Random Hunter Bounty Contract
	public String bountyType = "";
	public int bountyRarity = 0; // 0 = Common, 1 = Rare, 2 = Epic, 3 = Mythic
	public int bountyProg = 0;
	public int bountyGoal = 10;
	public String prevBountyType = "";

	// Urgent / Sudden Quest & Optional Penalty Zone
	public String urgentQuestType = ""; // "", "BOSS", "SURVIVE_LOW_HP", "HORDE"
	public String urgentTargetLabel = "";
	public int urgentProgress = 0;
	public int urgentGoal = 1;
	public long urgentEndTick = 0L;
	public long urgentCooldownEndTick = 0L;
	public long penaltyEndTick = 0L;

	// Misc & UI Theme
	public int uiTheme = 5; // 0=Crimson Obsidian, 1=Witch's Amethyst, 2=Cyber Emerald, 3=Solar Gold, 4=Arctic Sapphire, 5=Stealth Emerald, 6=Stealth Light
	public boolean welcomed = false;
	public WaypointEntry lastTeleportOrigin = null;
	public List<WaypointEntry> waypoints = new ArrayList<>();
	public boolean waypointBeacons = true;
	public boolean autoDeathWaypoint = true;

	// Void Backpack (5 Pages x 54 Slots = 270 Dimensional Slots)
	public boolean backpackAutoOverflow = true;
	public boolean backpackAutoRefill = true;
	public boolean backpackFilterJunk = false;

	// Merchant Decree (Villager Trade & Breeding Master)
	public boolean merchantInfiniteRestock = false;
	public boolean merchantDiscountAura = false;

	// House Builder (Builder Wand, Blueprint Scanner & v2 Settings)
	public String builderStructureId = "house_1";
	public boolean builderConsumeInventory = false; // false = Free/Infinite, true = Consume from Player Inventory
	public boolean builderAutoFoundation = true;    // Automatic downward support pillars on sloped terrain
	public boolean builderPullContainers = true;    // Pull missing blocks from Void Backpack & nearby Chests/Barrels
	public int builderSpeed = 3; // 1=x1, 2=x2, 3=x3, 5=x5, 6=Instant
	public boolean builderParticles = true;
	public boolean builderClearAir = true;
	public int builderRotation = 0; // 0, 90, 180, 270

	public void sanitize() {
		if (!needsSanitize) {
			return;
		}
		needsSanitize = false;
		if (uiTheme < 0 || uiTheme > 6) uiTheme = 5;
		if (adaptationMode < 0 || adaptationMode > 2) adaptationMode = 1;
		if (adaptationMaxSlots < 4) adaptationMaxSlots = 4;
		if (adaptationMaxSlots > 24) adaptationMaxSlots = 24;
		if (totalWheelSteps < 0) totalWheelSteps = 0;
		if (adaptations == null) adaptations = new ArrayList<>();
		adaptations.removeIf(a -> a == null || a.key == null || a.key.isBlank());
		for (AdaptationEntry a : adaptations) {
			if (a.needed < 1) a.needed = 1;
			if (a.needed > 8) a.needed = 8;
			if (a.tierIndex < 0) a.tierIndex = 0;
			if (a.tierIndex > 7) a.tierIndex = 7;
			if (Double.isNaN(a.points) || a.points < 0.0) a.points = 0.0;
			if (Double.isNaN(a.evoPoints) || a.evoPoints < 0.0) a.evoPoints = 0.0;
			if (a.evoNeeded < 2) a.evoNeeded = Math.max(2, a.needed);
			if (a.turns < 0) a.turns = 0;
			if (a.turns >= a.needed) {
				a.turns = a.needed;
				a.points = 0.0;
				a.adapted = true;
			}
			if (a.evoTurns < 0) a.evoTurns = 0;
			if (a.evoTurns >= a.evoNeeded) {
				a.evoTurns = a.evoNeeded;
				a.evoPoints = 0.0;
				a.evolved = true;
			}
		}
		if (attackAdaptations == null) attackAdaptations = new ArrayList<>();
		attackAdaptations.removeIf(a -> a == null || a.key == null || a.key.isBlank());
		for (AttackAdaptEntry a : attackAdaptations) {
			if (a.needed < 1) a.needed = 1;
			if (a.needed > 8) a.needed = 8;
			if (a.turns < 0) a.turns = 0;
			if (a.turns > a.needed) a.turns = a.needed;
			if (a.subHits < 0) a.subHits = 0;
			if (a.subHits > 3) a.subHits = 3;
			if (a.hits < 0) a.hits = 0;
			if (a.hits > 8) a.hits = 8;
			if (a.turns == 0 && a.hits > 0) {
				a.turns = Math.min(a.needed, (a.hits + 1) / 2);
			}
		}
		if (panicHpThreshold < 2) panicHpThreshold = 2;
		if (panicHpThreshold > 18) panicHpThreshold = 18;
		if (returnByDeathSeconds < 15) returnByDeathSeconds = 15;
		if (returnByDeathSeconds > 60) returnByDeathSeconds = 60;
		if (returnByDeathCooldown < 0) returnByDeathCooldown = 0;
		if (returnByDeathCooldown > 300) returnByDeathCooldown = 300;
		if (veinMaxBlocks < 4) veinMaxBlocks = 4;
		if (veinMaxBlocks > 128) veinMaxBlocks = 128;
		apOreMask &= com.axell.voidclient.autopilot.AutoPilotOre.ALL_MASK;
		apPriorityMask &= apOreMask;
		if (apRadius < 16) apRadius = 16;
		if (apRadius > 64) apRadius = 64;
		if (apMinY < -64) apMinY = -64;
		if (apMinY > 320) apMinY = 320;
		if (apMaxY < -64) apMaxY = -64;
		if (apMaxY > 320) apMaxY = 320;
		if (apMaxY < apMinY) apMaxY = apMinY;
		if (apTarget < 0) apTarget = 0;
		if (apTarget > 256) apTarget = 256;
		if (apFleeHp < 2) apFleeHp = 2;
		if (apFleeHp > 16) apFleeHp = 16;
		if (sneakGrowRadius < 1) sneakGrowRadius = 1;
		if (sneakGrowRadius > 10) sneakGrowRadius = 10;
		if (sneakGrowSpeed < 1) sneakGrowSpeed = 1;
		if (sneakGrowSpeed > 20) sneakGrowSpeed = 20;
		if (Double.isNaN(upgraderPity) || upgraderPity < 0.0) upgraderPity = 0.0;
		if (upgraderPity > 100.0) upgraderPity = 100.0;
		if (upgraderFailStreak < 0) upgraderFailStreak = 0;
		if (aimFovDegrees < 5) aimFovDegrees = 5;
		if (aimFovDegrees > 90) aimFovDegrees = 90;
		if (aimSmoothSpeed < 5) aimSmoothSpeed = 5;
		if (aimSmoothSpeed > 100) aimSmoothSpeed = 100;
		if (aimMaxReach < 3) aimMaxReach = 3;
		if (aimMaxReach > 16) aimMaxReach = 16;
		if (aimExcludedMobs == null) aimExcludedMobs = new ArrayList<>();
		aimExcludedMobs.removeIf(s -> s == null || s.isBlank());
		if (waypoints == null) waypoints = new ArrayList<>();
		if (builderStructureId == null || builderStructureId.isBlank()) builderStructureId = "house_1";
		if (builderSpeed < 1) builderSpeed = 1;
		if (builderSpeed > 6) builderSpeed = 6;
		builderRotation = (((builderRotation % 360) + 360) % 360 / 90) * 90;

		// System Quest sanitization
		if (systemPinnedCategory < 0 || systemPinnedCategory > 3) systemPinnedCategory = 0;
		if (systemLevel < 1) systemLevel = 1;
		if (systemLevel > 999) systemLevel = 999;
		if (systemExp < 0) systemExp = 0;
		if (systemStatPoints < 0) systemStatPoints = 0;
		if (statStr < 10) statStr = 10;
		if (statStr > 250) statStr = 250;
		if (statVit < 10) statVit = 10;
		if (statVit > 250) statVit = 250;
		if (statAgi < 10) statAgi = 10;
		if (statAgi > 250) statAgi = 250;
		if (statLuk < 10) statLuk = 10;
		if (statLuk > 250) statLuk = 250;
		if (systemCoins < 0L) systemCoins = 0L;
		if (systemBlessedBoxes < 0) systemBlessedBoxes = 0;
		if (systemSovereignBoxes < 0) systemSovereignBoxes = 0;
		if (systemTotalQuestsCleared < 0) systemTotalQuestsCleared = 0;
		if (systemTotalMonstersSlain < 0) systemTotalMonstersSlain = 0;
		if (dailyTitle == null || dailyTitle.isBlank()) dailyTitle = "Preparation to Become Strong";
		if (dailyTier < 0 || dailyTier > 2) dailyTier = 0;
		if (dailyTypeA == null) dailyTypeA = "";
		if (dailyTypeB == null) dailyTypeB = "";
		if (dailyTypeC == null) dailyTypeC = "";
		if (prevDailyCombo == null) prevDailyCombo = "";
		if (dailyFreeRerolls < 0 || dailyFreeRerolls > 5) dailyFreeRerolls = 1;
		if (dailyRunMeters < 0) dailyRunMeters = 0;
		if (dailyRunGoal < 1) dailyRunGoal = 1;
		if (dailyMobKills < 0) dailyMobKills = 0;
		if (dailyMobGoal < 1) dailyMobGoal = 1;
		if (dailyBlocksMined < 0) dailyBlocksMined = 0;
		if (dailyBlocksGoal < 1) dailyBlocksGoal = 1;
		if (mainChapter < 1) mainChapter = 1;
		if (mainVariant < -1 || mainVariant > 2) mainVariant = -1;
		if (mainProgressA < 0) mainProgressA = 0;
		if (mainProgressB < 0) mainProgressB = 0;
		if (bountyType == null) bountyType = "";
		if (bountyRarity < 0 || bountyRarity > 3) bountyRarity = 0;
		if (bountyProg < 0) bountyProg = 0;
		if (bountyGoal < 1) bountyGoal = 1;
		if (prevBountyType == null) prevBountyType = "";
		if (urgentQuestType == null) urgentQuestType = "";
		if (urgentTargetLabel == null) urgentTargetLabel = "";
		if (urgentProgress < 0) urgentProgress = 0;
		if (urgentGoal < 1) urgentGoal = 1;
		if (systemTotalBlocksMined < 0) systemTotalBlocksMined = 0;
		if (systemTotalShadowsExtracted < 0) systemTotalShadowsExtracted = 0;
		if (activeTitleId == null || activeTitleId.isBlank()) activeTitleId = "awakened_one";
		if (unlockedTitles == null) unlockedTitles = new ArrayList<>();
		unlockedTitles.removeIf(s -> s == null || s.isBlank());
		if (equippedRuneId == null || equippedRuneId.isBlank()) equippedRuneId = "bloodlust";
		if (unlockedRunes == null) unlockedRunes = new ArrayList<>();
		unlockedRunes.removeIf(s -> s == null || s.isBlank());
		if (shadowArmy == null) shadowArmy = new ArrayList<>();
		shadowArmy.removeIf(e -> e == null || e.entityTypeId == null || e.entityTypeId.isBlank());
		for (ShadowSoldierEntry e : shadowArmy) {
			if (e.uid == null || e.uid.isBlank()) e.uid = java.util.UUID.randomUUID().toString();
			if (e.name == null || e.name.isBlank()) e.name = "Shadow Soldier";
			if (e.grade == null || e.grade.isBlank()) e.grade = "Normal";
			if (e.kills < 0) e.kills = 0;
		}
	}
}
