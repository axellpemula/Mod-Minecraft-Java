package com.axell.voidclient.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.axell.voidclient.client.gui.BlueprintScannerScreen;
import com.axell.voidclient.client.gui.BuilderWandScreen;
import com.axell.voidclient.client.gui.CrimsonTheme;
import com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen;
import com.axell.voidclient.client.gui.VoidBackpackScreen;
import com.axell.voidclient.feature.CombatAimFeature;
import com.axell.voidclient.feature.UncraftFeature;
import com.axell.voidclient.state.VoidStateManager;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

public class ClientStateSnapshot {
	private static final Gson GSON = new Gson();
	public static final ClientStateSnapshot INSTANCE = new ClientStateSnapshot();

	public static class EnchantItem {
		public String id = "";
		public String name = "";
		public int maxLevel = 1;
		public int currentLevel = 0;
		public String currentRoman = "";
		public boolean fitsHeld = false;
		public boolean curse = false;
	}

	public static class GearSlotItem {
		public int slot = -1;
		public String tag = "";
		public String name = "";
		public int enchantCount = 0;
	}

	public static class WeaponCatalogItem {
		public String id = "";
		public String name = "";
		public String category = "sword";
		public double vanillaDamage = 1.0;
		public double vanillaSpeed = 1.6;
		public double activeDamage = 1.0;
		public double activeSpeed = 1.6;
		public boolean overridden = false;
	}

	public static class BagWeaponItem {
		public int slot = -1;
		public String tag = "";
		public String itemId = "";
		public String name = "";
		public double vanillaDamage = 1.0;
		public double vanillaSpeed = 1.6;
		public double currentDamage = 1.0;
		public double currentSpeed = 1.6;
		public boolean customItem = false;
		public boolean catalogOverridden = false;
	}

	public static class AimMobItem {
		public String id = "";
		public String name = "";
		public String group = "hostile";
		public boolean excluded = false;
	}

	public static class WaypointItem {
		public String id = "";
		public String name = "";
		public String dimension = "minecraft:overworld";
		public double x;
		public double y;
		public double z;
		public int color = 0xFFDC1E36;
	}

	public static class NearbyVillagerItem {
		public int id = -1;
		public String prof = "none";
		public String profName = "Unemployed";
		public int level = 1;
		public boolean baby = false;
		public double dist = 0.0;
		public String trade = "";
	}

	public static class AdaptationItem {
		public String key = "";
		public String category = "mob";
		public String label = "";
		public int turns = 0;
		public int needed = 4;
		public double points = 0.0;
		public double needPoints = 220.0;
		public int tierIndex = 3;
		public String tierName = "Advanced";
		public int evoTurns = 0;
		public int evoNeeded = 4;
		public double evoPoints = 0.0;
		public double needEvoPoints = 220.0;
		public boolean adapted = false;
		public boolean evolved = false;
		public boolean locked = false;
		public boolean active = false;
		public boolean spinning = false;
	}

	public static class AttackAdaptItem {
		public String key = "";
		public String label = "";
		public int turns = 0;
		public int needed = 4;
		public int subHits = 0;
		public int hits = 0;
		public boolean locked = false;
	}

	public static class ShadowSoldierItem {
		public String uid = "";
		public String entityTypeId = "minecraft:zombie";
		public String name = "Shadow Soldier";
		public String grade = "Normal";
		public int kills = 0;
		public int regenSecs = 0;
	}

	public static class AriseSoulItem {
		public String id = "";
		public String name = "Monster";
		public String grade = "Normal";
		public double x = 0.0;
		public double y = 0.0;
		public double z = 0.0;
		public int tries = 3;
		public int chance = 65;
		public int secsLeft = 16;
	}

	// Persistent UI navigation state across sync packets
	public int activeTab = 0;
	public int uiTheme = 0;
	public int customEnchantLevel = 25;
	public int customBookLevel = 25;
	public boolean showOnlyCompatibleEnchants = false;
	public int effectSeconds = 300;
	public int effectAmplifier = 1; // Level II (0-based = 1)
	public boolean effectInfinite = true;
	public int teleportSubTab = 0; // 0=Biomes, 1=Structures, 2=Players, 3=Coords
	public boolean locatorAutoTp = true;
	public String selectedCoordDim = "minecraft:overworld";
	public int selectedWaypointColor = 0xFFDC1E36;

	// Item Upgrader UI & Arcane Altar Ritual state
	public static final long RITUAL_DURATION_MS = 3400L;
	public int upgraderSelectedSlot = 0;
	public int upgraderAmount = 1;
	public String upgraderTargetId = "minecraft:netherite_ingot";
	public String upgraderLastSacrificeItemId = "";
	public String upgraderSacrificeName = "Offering";
	public boolean upgraderModalOpen = false;
	public boolean upgraderSkipRequested = false;
	public long upgraderSpinStartMs = 0L;
	public long upgraderSpinEndMs = 0L;
	public long upgraderRevealStartMs = 0L;
	public int upgraderLastTickBucket = -1;
	public boolean upgraderHasResult = false;
	public boolean upgraderResultRevealed = true;
	public long upgraderRollSeq = 0L;
	public boolean upgraderWon = false;
	public double upgraderChance = 50.0;
	public double upgraderRolled = 0.0;
	public String upgraderResultTargetId = "minecraft:netherite_ingot";
	public String upgraderTargetName = "Netherite Ingot";
	public int upgraderSacrificedAmount = 1;
	public int upgraderXpRefund = 0;
	public int upgraderInheritedEnchants = 0;
	public double upgraderPity = 0.0;
	public int upgraderFailStreak = 0;
	public double upgraderPendingPity = -1.0;
	public int upgraderPendingFailStreak = -1;
	public boolean upgraderStartedWithFullPity = false;
	public boolean upgraderPityTriggered = false;
	public double upgraderPityBefore = 0.0;
	public double upgraderPityAfter = 0.0;
	public double upgraderPityGain = 0.0;
	public ItemStack upgraderSacrificeStack = ItemStack.EMPTY;
	public ItemStack upgraderRewardStack = ItemStack.EMPTY;

	// Uncrafter UI state
	public int uncraftSelectedSlot = -1;
	public int uncraftBatches = 1;
	public boolean uncraftSplitBooks = true;

	// Weapon Damage Studio UI state
	public int weaponStudioSubMode = 0; // 0 = All-Weapons Live Catalog, 1 = Bag & Hand Item Forge
	public int weaponCategoryFilter = 0; // 0 = All, 1 = Swords, 2 = Axes & Mace, 3 = Ranged & Trident, 4 = Tools
	public String selectedCatalogWeaponId = "minecraft:diamond_sword";
	public double pendingCatalogDamage = 7.0;
	public double pendingBagDamage = 7.0;
	public double pendingBagSpeed = 1.6;
	public int lastLoadedBagWeaponSlot = -99;
	public boolean weaponStudioEnabled = true;
	public double globalWeaponMultiplier = 1.0;
	public int selectedWeaponSlot = -1;
	public String selectedWeaponSlotLabel = "None";
	public List<BagWeaponItem> bagWeapons = new ArrayList<>();
	public List<WeaponCatalogItem> weaponCatalog = new ArrayList<>();

	// Combat Aim UI & Synced State
	public boolean serverModSynced = false;
	public boolean aimbotEnabled = false;
	public boolean aimSilentEnabled = false;
	public boolean aimShowFovCircle = true;
	public boolean aimVisibleOnly = true;
	public boolean aimWeaponOnly = true;
	public boolean autoCritEnabled = false;
	public int aimFovDegrees = 30;
	public int aimSmoothSpeed = 50;
	public int aimMaxReach = 6;
	public boolean aimProtectPets = true;
	public boolean aimProtectVillagers = true;
	public boolean aimProtectPassive = true;
	public boolean aimProtectNeutral = false;
	public boolean aimProtectNamed = true;
	public boolean aimProtectPlayers = true;
	public Set<String> aimExcludedMobs = new HashSet<>();
	public List<AimMobItem> aimMobCatalog = new ArrayList<>();
	public int aimMobGroupFilter = 0; // 0=All, 1=Excluded, 2=Friendly/Neutral, 3=Hostile

	public CombatAimFeature.AimConfig toAimConfig() {
		return new CombatAimFeature.AimConfig(
				aimbotEnabled,
				aimSilentEnabled,
				aimShowFovCircle,
				aimVisibleOnly,
				aimWeaponOnly,
				aimFovDegrees,
				aimSmoothSpeed,
				aimMaxReach,
				aimProtectPets,
				aimProtectVillagers,
				aimProtectPassive,
				aimProtectNeutral,
				aimProtectNamed,
				aimProtectPlayers,
				aimExcludedMobs
		);
	}

	// Void Backpack Client State (5 Pages x 54 Slots = 270 Slots)
	public List<ItemStack> backpackItems = new ArrayList<>();
	public int backpackUsed = 0;
	public boolean backpackAutoOverflow = true;
	public boolean backpackAutoRefill = true;
	public boolean backpackFilterJunk = false;
	public int backpackActivePage = 0; // 0..4
	public int backpackCategoryFilter = 0; // 0=All, 1=Gear, 2=Ores, 3=Blocks, 4=Food/Misc

	// Waypoint 3D World Markers & Auto Death Pin
	public boolean waypointBeacons = true;
	public boolean autoDeathWaypoint = true;

	// Merchant Decree Client State
	public boolean merchantInfiniteRestock = false;
	public boolean merchantDiscountAura = false;
	public List<NearbyVillagerItem> nearbyVillagers = new ArrayList<>();
	public int merchantBookIdx = 0;
	public int merchantProfIdx = 0;

	// House Builder Studio, Blueprint Scanner & 3D Preview State
	public String builderStructureId = "house_1";
	public boolean builderConsumeInventory = false;
	public boolean builderAutoFoundation = true;
	public boolean builderPullContainers = true;
	public int builderSpeed = 3;
	public boolean builderParticles = true;
	public boolean builderClearAir = true;
	public int builderRotation = 0;
	public boolean builderHasWand = false;
	public boolean builderHasScanner = false;
	public boolean builderPreviewActive = false;
	public String builderPreviewDim = "minecraft:overworld";
	public int builderPreviewX = 0;
	public int builderPreviewY = 64;
	public int builderPreviewZ = 0;
	public int builderPreviewRot = 0;
	public boolean builderScanActive = false;
	public String builderScanDim = "minecraft:overworld";
	public boolean builderScanHasPos1 = false;
	public int builderScanX1 = 0;
	public int builderScanY1 = 64;
	public int builderScanZ1 = 0;
	public boolean builderScanHasPos2 = false;
	public int builderScanX2 = 0;
	public int builderScanY2 = 64;
	public int builderScanZ2 = 0;
	public boolean builderScanHasEntrance = false;
	public int builderScanEx = 0;
	public int builderScanEy = 64;
	public int builderScanEz = 0;
	public String builderScanFacing = "north";
	public boolean builderBuildingActive = false;
	public String builderBuildingStructureId = "";
	public String builderBuildingDim = "minecraft:overworld";
	public int builderBuildingX = 0;
	public int builderBuildingY = 64;
	public int builderBuildingZ = 0;
	public int builderBuildingRot = 0;
	public int builderBuildingLayer = 0;
	public int builderBuildingTotalLayers = 1;
	public int builderUndoCount = 0;
	public String builderLastUndoName = "";

	// Persistent Builder UI state
	public int builderCategoryIdx = 0; // 0=Single, 1=Mega, 2=Plot, 3=General, 4=Nature, 5=Custom
	public String builderSubFilter = "all";
	public boolean builderInspectMode = false;

	public synchronized void resetOnDisconnect() {
		this.serverModSynced = false;
		this.autoPilot = false;
		this.backpackItems.clear();
		this.backpackUsed = 0;
		this.builderPreviewActive = false;
		this.builderScanActive = false;
		this.builderScanHasPos1 = false;
		this.builderScanHasPos2 = false;
		this.builderScanHasEntrance = false;
		this.builderBuildingActive = false;
		this.builderUndoCount = 0;
		this.builderLastUndoName = "";
		this.aimbotEnabled = false;
		this.aimSilentEnabled = false;
		this.autoCritEnabled = false;
		this.timeStopActive = false;
		this.wheelEquipped = false;
		this.wheelFireAdapted = false;
		this.adaptations.clear();
		this.attackAdaptations.clear();
		this.systemMasterEnabled = true;
		this.systemAwakened = false;
		this.systemEnabled = false;
		this.urgentQuestType = "";
		this.penaltySecsLeft = 0;
		this.urgentSecsLeft = 0;
		this.shadowArmy.clear();
		this.activeShadowEntityIds.clear();
		this.activeShadowEntityGrades.clear();
		this.ariseSouls.clear();
		this.unlockedTitles.clear();
		this.unlockedRunes.clear();
		this.nearbyVillagers.clear();
		WheelClientController.clearAll();
		UncraftFeature.updateClientRecipeCache(null);
	}

	public boolean shouldSuppressFireOnClient(net.minecraft.entity.Entity entity) {
		if (!this.serverModSynced || entity == null) {
			return false;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.player == null || entity != mc.player) {
			return false;
		}
		return this.immortal || (this.wheelEquipped && this.wheelFireAdapted);
	}

	// Wheel of Adaptation & Inventory Head Pop-out Sub-Slot UI State
	public boolean headSubSlotOpen = false;
	public int adaptationSubFilter = 0; // 0=All, 1=Adapted & Evolved, 2=Analysing, 3=Attack Pierce
	public boolean wheelEquipped = false;
	public boolean wheelFireAdapted = false;
	public int adaptationMode = 1; // 0=Defense, 1=Balance, 2=Attack
	public int adaptationMaxSlots = 8;
	public boolean wheelKeepOnDeath = true;
	public boolean wheelUndyingEnabled = true;
	public int wheelUndyingCooldownLeft = 0;
	public int totalWheelSteps = 0;
	public List<AdaptationItem> adaptations = new ArrayList<>();
	public List<AttackAdaptItem> attackAdaptations = new ArrayList<>();

	// Hunter System Quest ("THE SYSTEM") Client State
	public int systemActiveSubTab = 0; // 0=Status, 1=Quests, 2=Shadows, 3=Skills & Titles, 4=Store
	public boolean systemMasterEnabled = true;
	public boolean systemAwakened = false;
	public boolean systemEnabled = false;
	public boolean systemPenaltyEnabled = true;
	public boolean systemPinHud = true;
	public int systemPinnedCategory = 0; // 0=Auto, 1=Daily, 2=Main, 3=Urgent
	public int systemLevel = 1;
	public int systemExp = 0;
	public int systemNeedExp = 100;
	public int systemStatPoints = 0;
	public int statStr = 10;
	public int statVit = 10;
	public int statAgi = 10;
	public int statLuk = 10;
	public long systemCoins = 100L;
	public int systemBlessedBoxes = 0;
	public int systemSovereignBoxes = 0;
	public int systemQuestsCleared = 0;
	public int systemMonstersSlain = 0;
	public int systemBlocksMined = 0;
	public int systemShadowsExtracted = 0;
	public String activeTitleId = "awakened_one";
	public Set<String> unlockedTitles = new HashSet<>();
	public String equippedRuneId = "bloodlust";
	public int runeCooldownSecs = 0;
	public Set<String> unlockedRunes = new HashSet<>();
	public boolean shadowsSummoned = true;
	public int maxShadows = 3;
	public List<ShadowSoldierItem> shadowArmy = new ArrayList<>();
	public Set<Integer> activeShadowEntityIds = new HashSet<>();
	public Map<Integer, Integer> activeShadowEntityGrades = new HashMap<>();
	public List<AriseSoulItem> ariseSouls = new ArrayList<>();
	public String dailyTitle = "Preparation to Become Strong";
	public int dailyTier = 0;
	public int dailyFreeRerolls = 1;
	public String dailyLabelA = "Traverse Distance";
	public String dailyUnitA = "m";
	public String dailyLabelB = "Slay Hostile Monsters";
	public String dailyUnitB = "";
	public String dailyLabelC = "Excavate Mineral Ores";
	public String dailyUnitC = "";
	public int dailyRun = 0;
	public int dailyRunGoal = 300;
	public int dailyKills = 0;
	public int dailyKillsGoal = 8;
	public int dailyMine = 0;
	public int dailyMineGoal = 20;
	public boolean dailyClaimed = false;
	public int dawnSecsLeft = 600;
	public int mainChapter = 1;
	public int mainVariant = 0;
	public int mainProgA = 0;
	public int mainProgB = 0;
	public String bountyType = "BNT_UNDEAD";
	public String bountyTitle = "Undead Purge";
	public String bountyObj = "Undead Monsters Slain";
	public String bountyUnit = "";
	public int bountyRarity = 0;
	public int bountyProg = 0;
	public int bountyGoal = 10;
	public long bountyGold = 135L;
	public int bountySp = 1;
	public int bountyExp = 105;
	public String urgentQuestType = "";
	public String urgentTargetLabel = "";
	public int urgentProg = 0;
	public int urgentGoal = 1;
	public int urgentSecsLeft = 0;
	public int penaltySecsLeft = 0;
	public long systemSyncTimestampMs = 0L;

	// Toast banner
	public String toastText = "";
	public boolean toastOk = true;
	public long toastExpireMs = 0L;

	// Synced Server State
	public int totemCount = 0;
	public int xpLevel = 0;
	public int xpTotal = 0;
	public float health = 20.0F;
	public float maxHealth = 20.0F;
	public String dimension = "minecraft:overworld";
	public double posX;
	public double posY;
	public double posZ;
	public boolean worldHardcore = false;
	public boolean hasSyncedWorldHardcore = false;
	public String gameMode = "survival";

	public boolean immortal;
	public boolean fullbright = false;
	public boolean autoTotem;
	public boolean autoTotemOffhand = true;
	public boolean panicSaver = true;
	public int panicHpThreshold = 6;
	public boolean returnByDeath = false;
	public int returnByDeathSeconds = 60;
	public int returnByDeathCooldown = 0;
	public int returnByDeathCooldownLeft = 0;
	public boolean timeStopEnabled = false;
	public boolean timeStopActive = false;

	public boolean veinMiner;
	public boolean treeCapitator;
	public int veinMaxBlocks = 64;
	public boolean veinAutoCollect = true;
	public boolean instantSmelt = false;
	public boolean fastLeafDecay = true;

	public boolean autoPilot = false;
	public int apOreMask = com.axell.voidclient.autopilot.AutoPilotOre.DEFAULT_MASK;
	public int apPriorityMask = com.axell.voidclient.autopilot.AutoPilotOre.DEFAULT_PRIORITY;
	public int apRadius = 32;
	public int apMinY = -64;
	public int apMaxY = 64;
	public int apTarget = 0;
	public int apFleeHp = 8;
	public boolean apFight = true;
	public boolean apEat = true;
	public boolean apTorch = true;
	public boolean apCraft = true;
	public boolean apTrash = true;
	public boolean apBackpack = true;

	public boolean sneakGrow;
	public boolean sneakGrowInstant;
	public int sneakGrowRadius = 4;
	public int sneakGrowSpeed = 5;
	public boolean sneakGrowParticles = true;

	public boolean orePlusEnabled;
	public int orePlusMultiplier = 2;
	public Map<String, Boolean> ores = new LinkedHashMap<>();

	public boolean bypassEnchantConflicts;
	public int selectedEnchantSlot = -1;
	public String targetSlotLabel = "None";
	public List<GearSlotItem> gearSlots = new ArrayList<>();
	public boolean heldEmpty = true;
	public String heldName = "";
	public int heldDamage = 0;
	public int heldMaxDamage = 0;
	public boolean heldDamageable = false;
	public int damagedCount = 0;

	public List<EnchantItem> enchantCatalog = new ArrayList<>();
	public List<String> onlinePlayers = new ArrayList<>();
	public boolean hasBackLocation = false;
	public String backLabel = "Previous Position";
	public String backDimension = "minecraft:overworld";
	public double backX;
	public double backY;
	public double backZ;
	public List<WaypointItem> waypoints = new ArrayList<>();
	public Map<String, Boolean> gamerules = new LinkedHashMap<>();

	private ClientStateSnapshot() {
		for (String k : VoidStateManager.ALL_ORE_KEYS) {
			ores.put(k, true);
		}
	}

	public synchronized void applyJson(String json) {
		if (json == null || json.isBlank()) return;
		try {
			JsonObject r = GSON.fromJson(json, JsonObject.class);
			if (r == null) return;

			String incomingToast = VoidModClient.resolveDynamicKeyTokens(str(r, "toast", ""));
			if (!incomingToast.isEmpty()) {
				this.toastText = incomingToast;
				this.toastOk = bool(r, "toastOk", true);
				this.toastExpireMs = System.currentTimeMillis() + 3400L;
				if (!this.toastOk && this.upgraderModalOpen && !this.upgraderHasResult) {
					this.upgraderModalOpen = false;
				}
				MinecraftClient mc = MinecraftClient.getInstance();
				if (mc != null && mc.inGameHud != null
						&& !(mc.currentScreen instanceof VoidDashboardScreen)
						&& !(mc.currentScreen instanceof BuilderWandScreen)
						&& !(mc.currentScreen instanceof BlueprintScannerScreen)
						&& !(mc.currentScreen instanceof VoidBackpackScreen)) {
					mc.inGameHud.setOverlayMessage(
							Text.literal(incomingToast).formatted(this.toastOk ? Formatting.GREEN : Formatting.RED),
							false
					);
				}
			}

			if (r.has("uiTheme")) {
				this.uiTheme = Math.max(0, Math.min(4, numInt(r, "uiTheme", this.uiTheme)));
				CrimsonTheme.applyTheme(this.uiTheme);
			}

			this.totemCount = numInt(r, "totemCount", totemCount);
			this.xpLevel = numInt(r, "xpLevel", xpLevel);
			this.xpTotal = numInt(r, "xpTotal", xpTotal);
			this.health = (float) numDouble(r, "health", health);
			this.maxHealth = (float) numDouble(r, "maxHealth", maxHealth);
			this.dimension = str(r, "dimension", dimension);
			this.posX = numDouble(r, "posX", posX);
			this.posY = numDouble(r, "posY", posY);
			this.posZ = numDouble(r, "posZ", posZ);
			if (r.has("worldHardcore")) {
				this.worldHardcore = bool(r, "worldHardcore", worldHardcore);
				this.hasSyncedWorldHardcore = true;
			}
			this.gameMode = str(r, "gameMode", gameMode);

			this.immortal = bool(r, "immortal", immortal);
			this.fullbright = bool(r, "fullbright", fullbright);
			this.autoTotem = bool(r, "autoTotem", autoTotem);
			this.autoTotemOffhand = bool(r, "autoTotemOffhand", autoTotemOffhand);
			this.panicSaver = bool(r, "panicSaver", panicSaver);
			this.panicHpThreshold = numInt(r, "panicHpThreshold", panicHpThreshold);
			this.returnByDeath = bool(r, "returnByDeath", returnByDeath);
			this.returnByDeathSeconds = numInt(r, "returnByDeathSeconds", returnByDeathSeconds);
			this.returnByDeathCooldown = numInt(r, "returnByDeathCooldown", returnByDeathCooldown);
			this.returnByDeathCooldownLeft = numInt(r, "returnByDeathCooldownLeft", returnByDeathCooldownLeft);
			this.timeStopEnabled = bool(r, "timeStopEnabled", timeStopEnabled);
			this.timeStopActive = bool(r, "timeStopActive", timeStopActive);

			this.veinMiner = bool(r, "veinMiner", veinMiner);
			this.treeCapitator = bool(r, "treeCapitator", treeCapitator);
			this.veinMaxBlocks = numInt(r, "veinMaxBlocks", veinMaxBlocks);
			this.veinAutoCollect = bool(r, "veinAutoCollect", veinAutoCollect);
			this.instantSmelt = bool(r, "instantSmelt", bool(r, "veinAutoSmelt", instantSmelt));
			this.fastLeafDecay = bool(r, "fastLeafDecay", fastLeafDecay);

			this.autoPilot = bool(r, "autoPilot", autoPilot);
			this.apOreMask = numInt(r, "apOreMask", apOreMask);
			this.apPriorityMask = numInt(r, "apPriorityMask", apPriorityMask);
			this.apRadius = numInt(r, "apRadius", apRadius);
			this.apMinY = numInt(r, "apMinY", apMinY);
			this.apMaxY = numInt(r, "apMaxY", apMaxY);
			this.apTarget = numInt(r, "apTarget", apTarget);
			this.apFleeHp = numInt(r, "apFleeHp", apFleeHp);
			this.apFight = bool(r, "apFight", apFight);
			this.apEat = bool(r, "apEat", apEat);
			this.apTorch = bool(r, "apTorch", apTorch);
			this.apCraft = bool(r, "apCraft", apCraft);
			this.apTrash = bool(r, "apTrash", apTrash);
			this.apBackpack = bool(r, "apBackpack", apBackpack);

			this.sneakGrow = bool(r, "sneakGrow", sneakGrow);
			this.sneakGrowInstant = bool(r, "sneakGrowInstant", sneakGrowInstant);
			this.sneakGrowRadius = numInt(r, "sneakGrowRadius", sneakGrowRadius);
			this.sneakGrowSpeed = numInt(r, "sneakGrowSpeed", sneakGrowSpeed);
			this.sneakGrowParticles = bool(r, "sneakGrowParticles", sneakGrowParticles);

			this.orePlusEnabled = bool(r, "orePlusEnabled", orePlusEnabled);
			this.orePlusMultiplier = numInt(r, "orePlusMultiplier", orePlusMultiplier);
			if (r.has("ores") && r.get("ores").isJsonObject()) {
				JsonObject oo = r.getAsJsonObject("ores");
				for (String k : VoidStateManager.ALL_ORE_KEYS) {
					ores.put(k, bool(oo, k, true));
				}
			}

			this.weaponStudioEnabled = bool(r, "weaponStudioEnabled", weaponStudioEnabled);
			this.globalWeaponMultiplier = numDouble(r, "globalWeaponMultiplier", globalWeaponMultiplier);
			int prevWeaponSlot = this.selectedWeaponSlot;
			this.selectedWeaponSlot = numInt(r, "selectedWeaponSlot", selectedWeaponSlot);
			this.selectedWeaponSlotLabel = str(r, "selectedWeaponSlotLabel", selectedWeaponSlotLabel);

			if (r.has("bagWeapons") && r.get("bagWeapons").isJsonArray()) {
				List<BagWeaponItem> nextBag = new ArrayList<>();
				for (JsonElement el : r.get("bagWeapons").getAsJsonArray()) {
					if (!el.isJsonObject()) continue;
					JsonObject bo = el.getAsJsonObject();
					BagWeaponItem bw = new BagWeaponItem();
					bw.slot = numInt(bo, "slot", -1);
					bw.tag = str(bo, "tag", "");
					bw.itemId = str(bo, "itemId", "");
					bw.name = str(bo, "name", "");
					bw.vanillaDamage = numDouble(bo, "vanillaDamage", 1.0);
					bw.vanillaSpeed = numDouble(bo, "vanillaSpeed", 1.6);
					bw.currentDamage = numDouble(bo, "currentDamage", 1.0);
					bw.currentSpeed = numDouble(bo, "currentSpeed", 1.6);
					bw.customItem = bool(bo, "customItem", false);
					bw.catalogOverridden = bool(bo, "catalogOverridden", false);
					nextBag.add(bw);
				}
				this.bagWeapons = nextBag;
				if (this.selectedWeaponSlot != prevWeaponSlot || this.lastLoadedBagWeaponSlot != this.selectedWeaponSlot) {
					for (BagWeaponItem bw : this.bagWeapons) {
						if (bw.slot == this.selectedWeaponSlot) {
							this.pendingBagDamage = bw.currentDamage;
							this.pendingBagSpeed = bw.currentSpeed;
							this.lastLoadedBagWeaponSlot = this.selectedWeaponSlot;
							break;
						}
					}
				}
			}

			if (r.has("weaponCatalog") && r.get("weaponCatalog").isJsonArray()) {
				List<WeaponCatalogItem> nextCat = new ArrayList<>();
				for (JsonElement el : r.get("weaponCatalog").getAsJsonArray()) {
					if (!el.isJsonObject()) continue;
					JsonObject wo = el.getAsJsonObject();
					WeaponCatalogItem wc = new WeaponCatalogItem();
					wc.id = str(wo, "id", "");
					wc.name = str(wo, "name", wc.id);
					wc.category = str(wo, "category", "sword");
					wc.vanillaDamage = numDouble(wo, "vanillaDamage", 1.0);
					wc.vanillaSpeed = numDouble(wo, "vanillaSpeed", 1.6);
					wc.activeDamage = numDouble(wo, "activeDamage", 1.0);
					wc.activeSpeed = numDouble(wo, "activeSpeed", 1.6);
					wc.overridden = bool(wo, "overridden", false);
					nextCat.add(wc);
				}
				this.weaponCatalog = nextCat;
			}

			this.serverModSynced = true;
			this.aimbotEnabled = bool(r, "aimbotEnabled", aimbotEnabled);
			this.aimSilentEnabled = bool(r, "aimSilentEnabled", aimSilentEnabled);
			this.aimShowFovCircle = bool(r, "aimShowFovCircle", aimShowFovCircle);
			this.aimVisibleOnly = bool(r, "aimVisibleOnly", aimVisibleOnly);
			this.aimWeaponOnly = bool(r, "aimWeaponOnly", aimWeaponOnly);
			this.autoCritEnabled = bool(r, "autoCritEnabled", autoCritEnabled);
			this.aimFovDegrees = numInt(r, "aimFovDegrees", aimFovDegrees);
			this.aimSmoothSpeed = numInt(r, "aimSmoothSpeed", aimSmoothSpeed);
			this.aimMaxReach = numInt(r, "aimMaxReach", aimMaxReach);
			this.aimProtectPets = bool(r, "aimProtectPets", aimProtectPets);
			this.aimProtectVillagers = bool(r, "aimProtectVillagers", aimProtectVillagers);
			this.aimProtectPassive = bool(r, "aimProtectPassive", aimProtectPassive);
			this.aimProtectNeutral = bool(r, "aimProtectNeutral", aimProtectNeutral);
			this.aimProtectNamed = bool(r, "aimProtectNamed", aimProtectNamed);
			this.aimProtectPlayers = bool(r, "aimProtectPlayers", aimProtectPlayers);

			if (r.has("aimExcludedMobs") && r.get("aimExcludedMobs").isJsonArray()) {
				Set<String> nextExcl = new HashSet<>();
				for (JsonElement el : r.get("aimExcludedMobs").getAsJsonArray()) {
					if (!el.isJsonNull()) {
						nextExcl.add(el.getAsString());
					}
				}
				this.aimExcludedMobs = nextExcl;
			}

			if (r.has("aimMobCatalog") && r.get("aimMobCatalog").isJsonArray()) {
				List<AimMobItem> nextMobs = new ArrayList<>();
				for (JsonElement el : r.get("aimMobCatalog").getAsJsonArray()) {
					if (!el.isJsonObject()) continue;
					JsonObject mo = el.getAsJsonObject();
					AimMobItem mi = new AimMobItem();
					mi.id = str(mo, "id", "");
					mi.name = str(mo, "name", mi.id);
					mi.group = str(mo, "group", "hostile");
					mi.excluded = bool(mo, "excluded", false);
					nextMobs.add(mi);
				}
				this.aimMobCatalog = nextMobs;
			}

			this.bypassEnchantConflicts = bool(r, "bypassEnchantConflicts", bypassEnchantConflicts);
			this.selectedEnchantSlot = numInt(r, "selectedEnchantSlot", selectedEnchantSlot);
			this.targetSlotLabel = str(r, "targetSlotLabel", targetSlotLabel);
			this.damagedCount = numInt(r, "damagedCount", this.damagedCount);

			if (r.has("gearSlots") && r.get("gearSlots").isJsonArray()) {
				List<GearSlotItem> nextGear = new ArrayList<>();
				for (JsonElement el : r.get("gearSlots").getAsJsonArray()) {
					if (!el.isJsonObject()) continue;
					JsonObject go = el.getAsJsonObject();
					GearSlotItem gi = new GearSlotItem();
					gi.slot = numInt(go, "slot", -1);
					gi.tag = str(go, "tag", "");
					gi.name = str(go, "name", "");
					gi.enchantCount = numInt(go, "enchantCount", 0);
					nextGear.add(gi);
				}
				this.gearSlots = nextGear;
			}

			if (r.has("held") && r.get("held").isJsonObject()) {
				JsonObject ho = r.getAsJsonObject("held");
				this.heldEmpty = bool(ho, "empty", true);
				this.heldName = str(ho, "name", "");
				this.heldDamage = numInt(ho, "damage", 0);
				this.heldMaxDamage = numInt(ho, "maxDamage", 0);
				this.heldDamageable = bool(ho, "damageable", false);
			}

			if (r.has("enchantCatalog") && r.get("enchantCatalog").isJsonArray()) {
				List<EnchantItem> nextEnch = new ArrayList<>();
				for (JsonElement el : r.getAsJsonArray("enchantCatalog")) {
					if (!el.isJsonObject()) continue;
					JsonObject eo = el.getAsJsonObject();
					EnchantItem item = new EnchantItem();
					item.id = str(eo, "id", "");
					item.name = str(eo, "name", item.id);
					item.maxLevel = numInt(eo, "maxLevel", 1);
					item.currentLevel = numInt(eo, "currentLevel", 0);
					item.currentRoman = str(eo, "currentRoman", "");
					item.fitsHeld = bool(eo, "fitsHeld", false);
					item.curse = bool(eo, "curse", false);
					nextEnch.add(item);
				}
				this.enchantCatalog = nextEnch;
			}

			if (r.has("onlinePlayers") && r.get("onlinePlayers").isJsonArray()) {
				List<String> nextPlayers = new ArrayList<>();
				for (JsonElement el : r.getAsJsonArray("onlinePlayers")) {
					nextPlayers.add(el.getAsString());
				}
				this.onlinePlayers = nextPlayers;
			}

			if (r.has("lastLocation") && r.get("lastLocation").isJsonObject()) {
				JsonObject bo = r.getAsJsonObject("lastLocation");
				this.hasBackLocation = true;
				this.backLabel = str(bo, "label", "Previous Position");
				this.backDimension = str(bo, "dimension", "minecraft:overworld");
				this.backX = numDouble(bo, "x", 0);
				this.backY = numDouble(bo, "y", 64);
				this.backZ = numDouble(bo, "z", 0);
			} else {
				this.hasBackLocation = false;
			}

			if (r.has("upgraderRoll") && r.get("upgraderRoll").isJsonObject()) {
				JsonObject uo = r.getAsJsonObject("upgraderRoll");
				long seq = (long) numDouble(uo, "seq", 0);
				if (seq > this.upgraderRollSeq) {
					this.upgraderRollSeq = seq;
					this.upgraderWon = bool(uo, "won", false);
					this.upgraderPityTriggered = bool(uo, "pityTriggered", false);
					this.upgraderChance = numDouble(uo, "chance", 50.0);
					this.upgraderRolled = numDouble(uo, "rolled", 50.0);
					this.upgraderResultTargetId = str(uo, "targetId", this.upgraderTargetId);
					this.upgraderTargetName = str(uo, "targetName", "Reward");
					this.upgraderSacrificedAmount = numInt(uo, "amount", this.upgraderAmount);
					this.upgraderXpRefund = numInt(uo, "xpRefund", 0);
					this.upgraderInheritedEnchants = numInt(uo, "inheritedEnchants", 0);
					this.upgraderPityBefore = numDouble(uo, "pityBefore", this.upgraderPity);
					this.upgraderPityAfter = numDouble(uo, "pityAfter", this.upgraderPity);
					this.upgraderPityGain = numDouble(uo, "pityGain", 0.0);
					this.upgraderHasResult = true;
					this.upgraderResultRevealed = false;
					long now = System.currentTimeMillis();
					if (this.upgraderSkipRequested) {
						this.upgraderSpinEndMs = now;
					} else if (this.upgraderSpinEndMs <= now) {
						this.upgraderSpinStartMs = now;
						this.upgraderSpinEndMs = now + RITUAL_DURATION_MS;
						this.upgraderLastTickBucket = -1;
					}
				}
			}

			double incomingPity = numDouble(r, "upgraderPity", this.upgraderPity);
			int incomingStreak = numInt(r, "upgraderFailStreak", this.upgraderFailStreak);
			if (this.upgraderModalOpen && !this.upgraderResultRevealed) {
				// Buffer updated pity until the 4.0s Ritual explosion so nothing spoils the outcome early!
				this.upgraderPendingPity = incomingPity;
				this.upgraderPendingFailStreak = incomingStreak;
			} else {
				this.upgraderPity = incomingPity;
				this.upgraderFailStreak = incomingStreak;
				this.upgraderPendingPity = -1.0;
				this.upgraderPendingFailStreak = -1;
			}

			if (r.has("waypoints") && r.get("waypoints").isJsonArray()) {
				List<WaypointItem> nextWps = new ArrayList<>();
				for (JsonElement el : r.getAsJsonArray("waypoints")) {
					if (!el.isJsonObject()) continue;
					JsonObject wo = el.getAsJsonObject();
					WaypointItem wp = new WaypointItem();
					wp.id = str(wo, "id", "");
					wp.name = str(wo, "name", "Waypoint");
					wp.dimension = str(wo, "dimension", "minecraft:overworld");
					wp.x = numDouble(wo, "x", 0);
					wp.y = numDouble(wo, "y", 64);
					wp.z = numDouble(wo, "z", 0);
					wp.color = numInt(wo, "color", 0xFFDC1E36);
					nextWps.add(wp);
				}
				this.waypoints = nextWps;
			}

			if (r.has("gamerules") && r.get("gamerules").isJsonObject()) {
				JsonObject go = r.getAsJsonObject("gamerules");
				for (String key : go.keySet()) {
					gamerules.put(key, bool(go, key, false));
				}
			}

			if (r.has("uncraftRecipes") && r.get("uncraftRecipes").isJsonObject()) {
				JsonObject uro = r.getAsJsonObject("uncraftRecipes");
				Map<Item, UncraftFeature.RecipeBreakdown> parsed = new LinkedHashMap<>();
				for (String itemKey : uro.keySet()) {
					Identifier itemId = Identifier.tryParse(itemKey);
					if (itemId == null || !Registries.ITEM.containsId(itemId)) continue;
					Item targetIt = Registries.ITEM.get(itemId);
					if (!uro.get(itemKey).isJsonObject()) continue;
					JsonObject rbo = uro.getAsJsonObject(itemKey);
					int outCnt = Math.max(1, numInt(rbo, "out", 1));
					List<ItemStack> ings = new ArrayList<>();
					if (rbo.has("ing") && rbo.get("ing").isJsonArray()) {
						for (JsonElement ie : rbo.getAsJsonArray("ing")) {
							if (!ie.isJsonObject()) continue;
							JsonObject io = ie.getAsJsonObject();
							Identifier ingId = Identifier.tryParse(str(io, "id", ""));
							int cnt = Math.max(1, numInt(io, "count", 1));
							if (ingId != null && Registries.ITEM.containsId(ingId)) {
								ings.add(new ItemStack(Registries.ITEM.get(ingId), cnt));
							}
						}
					}
					if (!ings.isEmpty()) {
						parsed.put(targetIt, new UncraftFeature.RecipeBreakdown(outCnt, ings));
					}
				}
				UncraftFeature.updateClientRecipeCache(parsed);
			}

			// Wheel of Adaptation state
			wheelEquipped = bool(r, "wheelEquipped", wheelEquipped);
			adaptationMode = numInt(r, "adaptationMode", adaptationMode);
			adaptationMaxSlots = numInt(r, "adaptationMaxSlots", adaptationMaxSlots);
			wheelKeepOnDeath = bool(r, "wheelKeepOnDeath", wheelKeepOnDeath);
			wheelUndyingEnabled = bool(r, "wheelUndyingEnabled", wheelUndyingEnabled);
			wheelUndyingCooldownLeft = numInt(r, "wheelUndyingCooldownLeft", 0);
			totalWheelSteps = numInt(r, "totalWheelSteps", totalWheelSteps);

			if (r.has("adaptations") && r.get("adaptations").isJsonArray()) {
				adaptations.clear();
				boolean anyFire = false;
				for (JsonElement el : r.getAsJsonArray("adaptations")) {
					if (!el.isJsonObject()) continue;
					JsonObject ao = el.getAsJsonObject();
					AdaptationItem item = new AdaptationItem();
					item.key = str(ao, "key", "");
					item.category = str(ao, "category", "mob");
					item.label = str(ao, "label", item.key);
					item.turns = numInt(ao, "turns", 0);
					item.needed = Math.max(1, numInt(ao, "needed", 4));
					item.points = numDouble(ao, "points", 0.0);
					item.needPoints = Math.max(1.0, numDouble(ao, "needPoints", item.needed * 55.0));
					item.tierIndex = numInt(ao, "tierIndex", 3);
					item.tierName = str(ao, "tierName", "Advanced");
					item.evoTurns = numInt(ao, "evoTurns", 0);
					item.evoNeeded = Math.max(2, numInt(ao, "evoNeeded", 4));
					item.evoPoints = numDouble(ao, "evoPoints", 0.0);
					item.needEvoPoints = Math.max(1.0, numDouble(ao, "needEvoPoints", item.evoNeeded * 55.0));
					item.adapted = bool(ao, "adapted", false);
					item.evolved = bool(ao, "evolved", false);
					item.locked = bool(ao, "locked", false);
					item.active = bool(ao, "active", false);
					item.spinning = bool(ao, "spinning", false);
					if (item.adapted && (item.key.equals("env:minecraft:fire")
							|| item.key.equals("env:minecraft:in_fire")
							|| item.key.equals("env:minecraft:on_fire")
							|| item.key.equals("env:minecraft:lava")
							|| item.key.equals("env:minecraft:hot_floor")
							|| item.key.equals("env:minecraft:campfire"))) {
						anyFire = true;
					}
					adaptations.add(item);
				}
				this.wheelFireAdapted = anyFire;
			}

			if (r.has("attackAdaptations") && r.get("attackAdaptations").isJsonArray()) {
				attackAdaptations.clear();
				for (JsonElement el : r.getAsJsonArray("attackAdaptations")) {
					if (!el.isJsonObject()) continue;
					JsonObject ko = el.getAsJsonObject();
					AttackAdaptItem item = new AttackAdaptItem();
					item.key = str(ko, "key", "");
					item.label = str(ko, "label", item.key);
					item.turns = numInt(ko, "turns", 0);
					item.needed = Math.max(1, numInt(ko, "needed", 4));
					item.subHits = numInt(ko, "subHits", 0);
					item.hits = numInt(ko, "hits", 0);
					item.locked = bool(ko, "locked", false);
					attackAdaptations.add(item);
				}
			}

			if (r.has("system") && r.get("system").isJsonObject()) {
				applySystemObject(r.getAsJsonObject("system"));
			}

			if (r.has("builder") && r.get("builder").isJsonObject()) {
				applyBuilderObject(r.getAsJsonObject("builder"));
			}

			if (r.has("waypointBeacons")) {
				this.waypointBeacons = bool(r, "waypointBeacons", this.waypointBeacons);
			}
			if (r.has("autoDeathWaypoint")) {
				this.autoDeathWaypoint = bool(r, "autoDeathWaypoint", this.autoDeathWaypoint);
			}

			if (r.has("backpackUsed")) {
				this.backpackUsed = Math.max(0, numInt(r, "backpackUsed", this.backpackUsed));
			}
			if (r.has("backpackAutoOverflow")) {
				this.backpackAutoOverflow = bool(r, "backpackAutoOverflow", this.backpackAutoOverflow);
			}
			if (r.has("backpackAutoRefill")) {
				this.backpackAutoRefill = bool(r, "backpackAutoRefill", this.backpackAutoRefill);
			}
			if (r.has("backpackFilterJunk")) {
				this.backpackFilterJunk = bool(r, "backpackFilterJunk", this.backpackFilterJunk);
			}

			if (r.has("merchantInfiniteRestock")) {
				this.merchantInfiniteRestock = bool(r, "merchantInfiniteRestock", this.merchantInfiniteRestock);
			}
			if (r.has("merchantDiscountAura")) {
				this.merchantDiscountAura = bool(r, "merchantDiscountAura", this.merchantDiscountAura);
			}
			if (r.has("nearbyVillagers") && r.get("nearbyVillagers").isJsonArray()) {
				List<NearbyVillagerItem> nextVils = new ArrayList<>();
				for (JsonElement el : r.getAsJsonArray("nearbyVillagers")) {
					if (!el.isJsonObject()) continue;
					JsonObject vo = el.getAsJsonObject();
					NearbyVillagerItem vi = new NearbyVillagerItem();
					vi.id = numInt(vo, "id", -1);
					vi.prof = str(vo, "prof", "none");
					vi.profName = str(vo, "profName", "Unemployed");
					vi.level = Math.max(1, numInt(vo, "level", 1));
					vi.baby = bool(vo, "baby", false);
					vi.dist = numDouble(vo, "dist", 0.0);
					vi.trade = str(vo, "trade", "");
					nextVils.add(vi);
				}
				this.nearbyVillagers = nextVils;
			}

			MinecraftClient mc = MinecraftClient.getInstance();
			if (mc != null && mc.player != null) {
				WheelClientController.syncLocalFallback(mc.player.getId(), wheelEquipped, adaptationMode, totalWheelSteps);
			}
		} catch (Exception ignored) {
		}
	}

	public JsonObject applySystemEventJson(String rawJson) {
		try {
			JsonObject sys = GSON.fromJson(rawJson, JsonObject.class);
			if (sys != null) {
				this.serverModSynced = true;
				applySystemObject(sys);
			}
			return sys;
		} catch (Exception ignored) {
			return null;
		}
	}

	public void applySystemObject(JsonObject s) {
		if (s == null) return;
		this.systemMasterEnabled = bool(s, "masterEnabled", this.systemMasterEnabled);
		this.systemAwakened = bool(s, "awakened", this.systemAwakened);
		this.systemEnabled = bool(s, "enabled", this.systemEnabled);
		this.systemPenaltyEnabled = bool(s, "penaltyEnabled", this.systemPenaltyEnabled);
		this.systemPinHud = bool(s, "pinHud", this.systemPinHud);
		this.systemPinnedCategory = numInt(s, "pinCat", this.systemPinnedCategory);
		this.systemLevel = Math.max(1, numInt(s, "level", this.systemLevel));
		this.systemExp = Math.max(0, numInt(s, "exp", this.systemExp));
		this.systemNeedExp = Math.max(1, numInt(s, "needExp", this.systemNeedExp));
		this.systemStatPoints = Math.max(0, numInt(s, "statPoints", this.systemStatPoints));
		this.statStr = Math.max(10, numInt(s, "str", this.statStr));
		this.statVit = Math.max(10, numInt(s, "vit", this.statVit));
		this.statAgi = Math.max(10, numInt(s, "agi", this.statAgi));
		this.statLuk = Math.max(10, numInt(s, "luk", this.statLuk));
		if (s.has("coins") && !s.get("coins").isJsonNull()) {
			try {
				this.systemCoins = Math.max(0L, s.get("coins").getAsLong());
			} catch (Exception ignored) {
			}
		}
		this.systemBlessedBoxes = Math.max(0, numInt(s, "blessedBoxes", this.systemBlessedBoxes));
		this.systemSovereignBoxes = Math.max(0, numInt(s, "sovereignBoxes", this.systemSovereignBoxes));
		this.systemQuestsCleared = Math.max(0, numInt(s, "questsCleared", this.systemQuestsCleared));
		this.systemMonstersSlain = Math.max(0, numInt(s, "monstersSlain", this.systemMonstersSlain));
		this.systemBlocksMined = Math.max(0, numInt(s, "blocksMined", this.systemBlocksMined));
		this.systemShadowsExtracted = Math.max(0, numInt(s, "shadowsExtracted", this.systemShadowsExtracted));

		this.activeTitleId = str(s, "activeTitle", this.activeTitleId);
		if (s.has("unlockedTitles") && s.get("unlockedTitles").isJsonArray()) {
			this.unlockedTitles.clear();
			for (JsonElement el : s.getAsJsonArray("unlockedTitles")) {
				if (!el.isJsonNull()) this.unlockedTitles.add(el.getAsString());
			}
		}

		this.equippedRuneId = str(s, "equippedRune", this.equippedRuneId);
		this.runeCooldownSecs = Math.max(0, numInt(s, "runeCdSecs", 0));
		if (s.has("unlockedRunes") && s.get("unlockedRunes").isJsonArray()) {
			this.unlockedRunes.clear();
			for (JsonElement el : s.getAsJsonArray("unlockedRunes")) {
				if (!el.isJsonNull()) this.unlockedRunes.add(el.getAsString());
			}
		}

		this.shadowsSummoned = bool(s, "shadowsSummoned", this.shadowsSummoned);
		this.maxShadows = Math.max(1, numInt(s, "maxShadows", this.maxShadows));
		if (s.has("shadows") && s.get("shadows").isJsonArray()) {
			this.shadowArmy.clear();
			for (JsonElement el : s.getAsJsonArray("shadows")) {
				if (el.isJsonObject()) {
					JsonObject so = el.getAsJsonObject();
					ShadowSoldierItem item = new ShadowSoldierItem();
					item.uid = str(so, "uid", "");
					item.entityTypeId = str(so, "type", "minecraft:zombie");
					item.name = str(so, "name", "Shadow Soldier");
					item.grade = str(so, "grade", "Normal");
					item.kills = Math.max(0, numInt(so, "kills", 0));
					item.regenSecs = Math.max(0, numInt(so, "regenSecs", 0));
					this.shadowArmy.add(item);
				}
			}
		}

		if (s.has("shadowEntityIds") && s.get("shadowEntityIds").isJsonArray()) {
			this.activeShadowEntityIds.clear();
			for (JsonElement el : s.getAsJsonArray("shadowEntityIds")) {
				if (!el.isJsonNull()) {
					try {
						this.activeShadowEntityIds.add(el.getAsInt());
					} catch (Exception ignored) {
					}
				}
			}
		}
		if (s.has("shadowEntityGrades") && s.get("shadowEntityGrades").isJsonObject()) {
			this.activeShadowEntityGrades.clear();
			JsonObject gradesObj = s.getAsJsonObject("shadowEntityGrades");
			for (Map.Entry<String, JsonElement> entry : gradesObj.entrySet()) {
				try {
					int eid = Integer.parseInt(entry.getKey());
					int tier = Math.max(1, Math.min(4, entry.getValue().getAsInt()));
					this.activeShadowEntityGrades.put(eid, tier);
				} catch (Exception ignored) {
				}
			}
		}

		if (s.has("ariseSouls") && s.get("ariseSouls").isJsonArray()) {
			this.ariseSouls.clear();
			for (JsonElement el : s.getAsJsonArray("ariseSouls")) {
				if (el.isJsonObject()) {
					JsonObject ao = el.getAsJsonObject();
					AriseSoulItem soul = new AriseSoulItem();
					soul.id = str(ao, "id", "");
					soul.name = str(ao, "name", "Monster");
					soul.grade = str(ao, "grade", "Normal");
					soul.x = numDouble(ao, "x", 0.0);
					soul.y = numDouble(ao, "y", 0.0);
					soul.z = numDouble(ao, "z", 0.0);
					soul.tries = Math.max(1, numInt(ao, "tries", 3));
					soul.chance = Math.max(1, numInt(ao, "chance", 60));
					soul.secsLeft = Math.max(0, numInt(ao, "secsLeft", 15));
					this.ariseSouls.add(soul);
				}
			}
		}

		this.dailyTitle = str(s, "dailyTitle", this.dailyTitle);
		this.dailyTier = Math.max(0, Math.min(2, numInt(s, "dailyTier", this.dailyTier)));
		this.dailyFreeRerolls = Math.max(0, numInt(s, "dailyFreeRerolls", this.dailyFreeRerolls));
		this.dailyLabelA = str(s, "dailyLabelA", this.dailyLabelA);
		this.dailyUnitA = str(s, "dailyUnitA", this.dailyUnitA);
		this.dailyLabelB = str(s, "dailyLabelB", this.dailyLabelB);
		this.dailyUnitB = str(s, "dailyUnitB", this.dailyUnitB);
		this.dailyLabelC = str(s, "dailyLabelC", this.dailyLabelC);
		this.dailyUnitC = str(s, "dailyUnitC", this.dailyUnitC);
		this.dailyRun = Math.max(0, numInt(s, "dailyRun", this.dailyRun));
		this.dailyRunGoal = Math.max(1, numInt(s, "dailyRunGoal", this.dailyRunGoal));
		this.dailyKills = Math.max(0, numInt(s, "dailyKills", this.dailyKills));
		this.dailyKillsGoal = Math.max(1, numInt(s, "dailyKillsGoal", this.dailyKillsGoal));
		this.dailyMine = Math.max(0, numInt(s, "dailyMine", this.dailyMine));
		this.dailyMineGoal = Math.max(1, numInt(s, "dailyMineGoal", this.dailyMineGoal));
		this.dailyClaimed = bool(s, "dailyClaimed", this.dailyClaimed);
		this.dawnSecsLeft = Math.max(0, numInt(s, "dawnSecsLeft", this.dawnSecsLeft));
		this.mainChapter = Math.max(1, numInt(s, "mainChapter", this.mainChapter));
		this.mainVariant = Math.max(0, Math.min(2, numInt(s, "mainVariant", this.mainVariant)));
		this.mainProgA = Math.max(0, numInt(s, "mainProgA", this.mainProgA));
		this.mainProgB = Math.max(0, numInt(s, "mainProgB", this.mainProgB));

		this.bountyType = str(s, "bountyType", this.bountyType);
		this.bountyTitle = str(s, "bountyTitle", this.bountyTitle);
		this.bountyObj = str(s, "bountyObj", this.bountyObj);
		this.bountyUnit = str(s, "bountyUnit", this.bountyUnit);
		this.bountyRarity = Math.max(0, Math.min(3, numInt(s, "bountyRarity", this.bountyRarity)));
		this.bountyProg = Math.max(0, numInt(s, "bountyProg", this.bountyProg));
		this.bountyGoal = Math.max(1, numInt(s, "bountyGoal", this.bountyGoal));
		if (s.has("bountyGold") && !s.get("bountyGold").isJsonNull()) {
			try {
				this.bountyGold = Math.max(1L, s.get("bountyGold").getAsLong());
			} catch (Exception ignored) {
			}
		}
		this.bountySp = Math.max(1, numInt(s, "bountySp", this.bountySp));
		this.bountyExp = Math.max(1, numInt(s, "bountyExp", this.bountyExp));

		this.urgentQuestType = str(s, "urgentType", "");
		this.urgentTargetLabel = str(s, "urgentTarget", "");
		this.urgentProg = Math.max(0, numInt(s, "urgentProg", 0));
		this.urgentGoal = Math.max(1, numInt(s, "urgentGoal", 1));
		this.urgentSecsLeft = Math.max(0, numInt(s, "urgentSecs", 0));
		this.penaltySecsLeft = Math.max(0, numInt(s, "penaltySecs", 0));
		this.systemSyncTimestampMs = System.currentTimeMillis();
	}

	public synchronized void applyBackpackSync(List<ItemStack> items, int flags, String rawToast, boolean ok) {
		this.serverModSynced = true;
		this.backpackAutoOverflow = (flags & 1) != 0;
		this.backpackAutoRefill = (flags & 2) != 0;
		this.backpackFilterJunk = (flags & 4) != 0;
		List<ItemStack> next = new ArrayList<>(270);
		int used = 0;
		if (items != null) {
			for (ItemStack s : items) {
				ItemStack clean = (s == null || s.isEmpty()) ? ItemStack.EMPTY : s.copy();
				if (!clean.isEmpty()) used++;
				next.add(clean);
			}
		}
		while (next.size() < 270) {
			next.add(ItemStack.EMPTY);
		}
		this.backpackItems = next;
		this.backpackUsed = used;

		String incomingToast = VoidModClient.resolveDynamicKeyTokens(rawToast == null ? "" : rawToast);
		if (!incomingToast.isEmpty()) {
			this.toastText = incomingToast;
			this.toastOk = ok;
			this.toastExpireMs = System.currentTimeMillis() + 3200L;
			MinecraftClient mc = MinecraftClient.getInstance();
			if (mc != null && mc.inGameHud != null
					&& !(mc.currentScreen instanceof VoidDashboardScreen)
					&& !(mc.currentScreen instanceof BuilderWandScreen)
					&& !(mc.currentScreen instanceof BlueprintScannerScreen)
					&& !(mc.currentScreen instanceof VoidBackpackScreen)) {
				mc.inGameHud.setOverlayMessage(
						Text.literal(incomingToast).formatted(ok ? Formatting.GREEN : Formatting.RED),
						false
				);
			}
		}
	}

	public int countMaterialInClientBackpack(Item target) {
		if (target == null) return 0;
		int count = 0;
		List<ItemStack> local = this.backpackItems;
		for (int i = 0; i < local.size(); i++) {
			ItemStack s = local.get(i);
			if (s != null && !s.isEmpty() && s.isOf(target)
					&& !s.contains(net.minecraft.component.DataComponentTypes.CUSTOM_NAME)) {
				count += s.getCount();
			}
		}
		return count;
	}

	public void applyBuilderObject(JsonObject b) {
		if (b == null) return;
		this.builderStructureId = str(b, "structureId", this.builderStructureId);
		this.builderConsumeInventory = bool(b, "consumeInventory", this.builderConsumeInventory);
		this.builderAutoFoundation = bool(b, "autoFoundation", this.builderAutoFoundation);
		this.builderPullContainers = bool(b, "pullContainers", this.builderPullContainers);
		this.builderSpeed = Math.max(1, Math.min(6, numInt(b, "speed", this.builderSpeed)));
		this.builderParticles = bool(b, "particles", this.builderParticles);
		this.builderClearAir = bool(b, "clearAir", this.builderClearAir);
		this.builderRotation = numInt(b, "rotation", this.builderRotation);
		this.builderHasWand = bool(b, "hasWand", this.builderHasWand);
		this.builderHasScanner = bool(b, "hasScanner", this.builderHasScanner);

		this.builderPreviewActive = bool(b, "previewActive", false);
		if (this.builderPreviewActive) {
			this.builderPreviewDim = str(b, "previewDim", this.builderPreviewDim);
			this.builderPreviewX = numInt(b, "previewX", this.builderPreviewX);
			this.builderPreviewY = numInt(b, "previewY", this.builderPreviewY);
			this.builderPreviewZ = numInt(b, "previewZ", this.builderPreviewZ);
			this.builderPreviewRot = numInt(b, "previewRot", this.builderRotation);
		}

		this.builderScanActive = bool(b, "scanActive", false);
		if (this.builderScanActive) {
			this.builderScanDim = str(b, "scanDim", this.builderScanDim);
			this.builderScanHasPos1 = bool(b, "scanHasPos1", false);
			if (this.builderScanHasPos1) {
				this.builderScanX1 = numInt(b, "scanX1", this.builderScanX1);
				this.builderScanY1 = numInt(b, "scanY1", this.builderScanY1);
				this.builderScanZ1 = numInt(b, "scanZ1", this.builderScanZ1);
			}
			this.builderScanHasPos2 = bool(b, "scanHasPos2", false);
			if (this.builderScanHasPos2) {
				this.builderScanX2 = numInt(b, "scanX2", this.builderScanX2);
				this.builderScanY2 = numInt(b, "scanY2", this.builderScanY2);
				this.builderScanZ2 = numInt(b, "scanZ2", this.builderScanZ2);
			}
			this.builderScanHasEntrance = bool(b, "scanHasEntrance", false);
			if (this.builderScanHasEntrance) {
				this.builderScanEx = numInt(b, "scanEx", this.builderScanEx);
				this.builderScanEy = numInt(b, "scanEy", this.builderScanEy);
				this.builderScanEz = numInt(b, "scanEz", this.builderScanEz);
			}
			this.builderScanFacing = str(b, "scanFacing", "north");
		} else {
			this.builderScanHasPos1 = false;
			this.builderScanHasPos2 = false;
			this.builderScanHasEntrance = false;
		}

		this.builderBuildingActive = bool(b, "buildingActive", false);
		if (this.builderBuildingActive) {
			this.builderBuildingStructureId = str(b, "buildingStructureId", this.builderStructureId);
			this.builderBuildingDim = str(b, "buildingDim", this.builderBuildingDim);
			this.builderBuildingX = numInt(b, "buildingX", this.builderBuildingX);
			this.builderBuildingY = numInt(b, "buildingY", this.builderBuildingY);
			this.builderBuildingZ = numInt(b, "buildingZ", this.builderBuildingZ);
			this.builderBuildingRot = numInt(b, "buildingRot", 0);
			this.builderBuildingLayer = numInt(b, "buildingLayer", 0);
			this.builderBuildingTotalLayers = Math.max(1, numInt(b, "buildingTotalLayers", 1));
		}

		this.builderUndoCount = Math.max(0, numInt(b, "undoCount", 0));
		this.builderLastUndoName = str(b, "lastUndoName", "");
	}

	private static String str(JsonObject o, String k, String def) {
		return (o.has(k) && !o.get(k).isJsonNull()) ? o.get(k).getAsString() : def;
	}

	private static int numInt(JsonObject o, String k, int def) {
		try {
			return (o.has(k) && !o.get(k).isJsonNull()) ? o.get(k).getAsInt() : def;
		} catch (Exception e) {
			return def;
		}
	}

	private static double numDouble(JsonObject o, String k, double def) {
		try {
			return (o.has(k) && !o.get(k).isJsonNull()) ? o.get(k).getAsDouble() : def;
		} catch (Exception e) {
			return def;
		}
	}

	private static boolean bool(JsonObject o, String k, boolean def) {
		try {
			return (o.has(k) && !o.get(k).isJsonNull()) ? o.get(k).getAsBoolean() : def;
		} catch (Exception e) {
			return def;
		}
	}
}
