package com.axell.voidclient.network;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.axell.voidclient.VoidMod;
import com.axell.voidclient.builder.HouseBuilderCatalog;
import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.feature.ActionDispatcher;
import com.axell.voidclient.feature.AdaptationFeature;
import com.axell.voidclient.feature.CombatAimFeature;
import com.axell.voidclient.feature.EnchantFeature;
import com.axell.voidclient.feature.HouseBuilderFeature;
import com.axell.voidclient.feature.MerchantFeature;
import com.axell.voidclient.feature.ProtectionHandler;
import com.axell.voidclient.feature.SystemQuestFeature;
import com.axell.voidclient.feature.TimeStopFeature;
import com.axell.voidclient.feature.UncraftFeature;
import com.axell.voidclient.feature.VoidBackpackFeature;
import com.axell.voidclient.feature.WeaponDamageFeature;
import com.axell.voidclient.state.PlayerProfile;
import com.axell.voidclient.state.VoidStateManager;
import com.axell.voidclient.state.WaypointEntry;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.world.GameMode;
import net.minecraft.world.rule.GameRules;

public final class VoidNetworking {
	private static final Gson GSON = new Gson();
	private static final TagKey<Enchantment> CURSE_TAG = TagKey.of(RegistryKeys.ENCHANTMENT, Identifier.ofVanilla("curse"));

	public record SyncStateS2CPayload(String json) implements CustomPayload {
		public static final CustomPayload.Id<SyncStateS2CPayload> ID =
				new CustomPayload.Id<>(Identifier.of(VoidMod.MOD_ID, "sync_state"));
		public static final PacketCodec<RegistryByteBuf, SyncStateS2CPayload> CODEC =
				PacketCodec.tuple(PacketCodecs.string(262144), SyncStateS2CPayload::json, SyncStateS2CPayload::new);

		@Override
		public CustomPayload.Id<? extends CustomPayload> getId() {
			return ID;
		}
	}

	public record OpenScreenS2CPayload(String json) implements CustomPayload {
		public static final CustomPayload.Id<OpenScreenS2CPayload> ID =
				new CustomPayload.Id<>(Identifier.of(VoidMod.MOD_ID, "open_screen"));
		public static final PacketCodec<RegistryByteBuf, OpenScreenS2CPayload> CODEC =
				PacketCodec.tuple(PacketCodecs.string(262144), OpenScreenS2CPayload::json, OpenScreenS2CPayload::new);

		@Override
		public CustomPayload.Id<? extends CustomPayload> getId() {
			return ID;
		}
	}

	public record OpenBuilderScreenS2CPayload(String json) implements CustomPayload {
		public static final CustomPayload.Id<OpenBuilderScreenS2CPayload> ID =
				new CustomPayload.Id<>(Identifier.of(VoidMod.MOD_ID, "open_builder_screen"));
		public static final PacketCodec<RegistryByteBuf, OpenBuilderScreenS2CPayload> CODEC =
				PacketCodec.tuple(PacketCodecs.string(262144), OpenBuilderScreenS2CPayload::json, OpenBuilderScreenS2CPayload::new);

		@Override
		public CustomPayload.Id<? extends CustomPayload> getId() {
			return ID;
		}
	}

	public record OpenScannerScreenS2CPayload(String json) implements CustomPayload {
		public static final CustomPayload.Id<OpenScannerScreenS2CPayload> ID =
				new CustomPayload.Id<>(Identifier.of(VoidMod.MOD_ID, "open_scanner_screen"));
		public static final PacketCodec<RegistryByteBuf, OpenScannerScreenS2CPayload> CODEC =
				PacketCodec.tuple(PacketCodecs.string(262144), OpenScannerScreenS2CPayload::json, OpenScannerScreenS2CPayload::new);

		@Override
		public CustomPayload.Id<? extends CustomPayload> getId() {
			return ID;
		}
	}

	public record CustomBlueprintsSyncS2CPayload(String json) implements CustomPayload {
		public static final CustomPayload.Id<CustomBlueprintsSyncS2CPayload> ID =
				new CustomPayload.Id<>(Identifier.of(VoidMod.MOD_ID, "custom_blueprints_sync"));
		public static final PacketCodec<RegistryByteBuf, CustomBlueprintsSyncS2CPayload> CODEC =
				PacketCodec.tuple(PacketCodecs.string(1048576), CustomBlueprintsSyncS2CPayload::json, CustomBlueprintsSyncS2CPayload::new);

		@Override
		public CustomPayload.Id<? extends CustomPayload> getId() {
			return ID;
		}
	}

	public record VoidBackpackSyncS2CPayload(
			List<ItemStack> items,
			int flags,
			boolean openScreen,
			String toast,
			boolean toastOk
	) implements CustomPayload {
		public static final CustomPayload.Id<VoidBackpackSyncS2CPayload> ID =
				new CustomPayload.Id<>(Identifier.of(VoidMod.MOD_ID, "void_backpack_sync"));
		public static final PacketCodec<RegistryByteBuf, VoidBackpackSyncS2CPayload> CODEC =
				PacketCodec.tuple(
						ItemStack.OPTIONAL_LIST_PACKET_CODEC, VoidBackpackSyncS2CPayload::items,
						PacketCodecs.INTEGER, VoidBackpackSyncS2CPayload::flags,
						PacketCodecs.BOOLEAN, VoidBackpackSyncS2CPayload::openScreen,
						PacketCodecs.string(1024), VoidBackpackSyncS2CPayload::toast,
						PacketCodecs.BOOLEAN, VoidBackpackSyncS2CPayload::toastOk,
						VoidBackpackSyncS2CPayload::new
				);

		@Override
		public CustomPayload.Id<? extends CustomPayload> getId() {
			return ID;
		}
	}

	public record RewindEventS2CPayload(String json) implements CustomPayload {
		public static final CustomPayload.Id<RewindEventS2CPayload> ID =
				new CustomPayload.Id<>(Identifier.of(VoidMod.MOD_ID, "rewind_event"));
		public static final PacketCodec<RegistryByteBuf, RewindEventS2CPayload> CODEC =
				PacketCodec.tuple(PacketCodecs.string(262144), RewindEventS2CPayload::json, RewindEventS2CPayload::new);

		@Override
		public CustomPayload.Id<? extends CustomPayload> getId() {
			return ID;
		}
	}

	public record TimeStopEventS2CPayload(String json) implements CustomPayload {
		public static final CustomPayload.Id<TimeStopEventS2CPayload> ID =
				new CustomPayload.Id<>(Identifier.of(VoidMod.MOD_ID, "timestop_event"));
		public static final PacketCodec<RegistryByteBuf, TimeStopEventS2CPayload> CODEC =
				PacketCodec.tuple(PacketCodecs.string(16384), TimeStopEventS2CPayload::json, TimeStopEventS2CPayload::new);

		@Override
		public CustomPayload.Id<? extends CustomPayload> getId() {
			return ID;
		}
	}

	public record WheelSyncS2CPayload(
			int entityId,
			boolean equipped,
			int mode,
			int totalSteps,
			int animKind
	) implements CustomPayload {
		public static final CustomPayload.Id<WheelSyncS2CPayload> ID =
				new CustomPayload.Id<>(Identifier.of(VoidMod.MOD_ID, "wheel_sync"));
		public static final PacketCodec<RegistryByteBuf, WheelSyncS2CPayload> CODEC =
				PacketCodec.tuple(
						PacketCodecs.INTEGER, WheelSyncS2CPayload::entityId,
						PacketCodecs.BOOLEAN, WheelSyncS2CPayload::equipped,
						PacketCodecs.INTEGER, WheelSyncS2CPayload::mode,
						PacketCodecs.INTEGER, WheelSyncS2CPayload::totalSteps,
						PacketCodecs.INTEGER, WheelSyncS2CPayload::animKind,
						WheelSyncS2CPayload::new
				);

		@Override
		public CustomPayload.Id<? extends CustomPayload> getId() {
			return ID;
		}
	}

	public record SystemEventS2CPayload(String json) implements CustomPayload {
		public static final CustomPayload.Id<SystemEventS2CPayload> ID =
				new CustomPayload.Id<>(Identifier.of(VoidMod.MOD_ID, "system_event"));
		public static final PacketCodec<RegistryByteBuf, SystemEventS2CPayload> CODEC =
				PacketCodec.tuple(PacketCodecs.string(32768), SystemEventS2CPayload::json, SystemEventS2CPayload::new);

		@Override
		public CustomPayload.Id<? extends CustomPayload> getId() {
			return ID;
		}
	}

	public record ActionC2SPayload(String action, String payloadJson) implements CustomPayload {
		public static final CustomPayload.Id<ActionC2SPayload> ID =
				new CustomPayload.Id<>(Identifier.of(VoidMod.MOD_ID, "action"));
		public static final PacketCodec<RegistryByteBuf, ActionC2SPayload> CODEC =
				PacketCodec.tuple(
						PacketCodecs.string(128), ActionC2SPayload::action,
						PacketCodecs.string(65536), ActionC2SPayload::payloadJson,
						ActionC2SPayload::new
				);

		@Override
		public CustomPayload.Id<? extends CustomPayload> getId() {
			return ID;
		}
	}

	private VoidNetworking() {
	}

	public static void registerPayloads() {
		PayloadTypeRegistry.playS2C().register(SyncStateS2CPayload.ID, SyncStateS2CPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(OpenScreenS2CPayload.ID, OpenScreenS2CPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(OpenBuilderScreenS2CPayload.ID, OpenBuilderScreenS2CPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(OpenScannerScreenS2CPayload.ID, OpenScannerScreenS2CPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(CustomBlueprintsSyncS2CPayload.ID, CustomBlueprintsSyncS2CPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(VoidBackpackSyncS2CPayload.ID, VoidBackpackSyncS2CPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(RewindEventS2CPayload.ID, RewindEventS2CPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(TimeStopEventS2CPayload.ID, TimeStopEventS2CPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(WheelSyncS2CPayload.ID, WheelSyncS2CPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(SystemEventS2CPayload.ID, SystemEventS2CPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(ActionC2SPayload.ID, ActionC2SPayload.CODEC);
	}

	public static void registerServerReceivers() {
		ServerPlayNetworking.registerGlobalReceiver(ActionC2SPayload.ID, (payload, context) -> {
			ServerPlayerEntity player = context.player();
			MinecraftServer server = McCompat.server(player);
			if (server == null) return;
			server.execute(() -> {
				if ("request_open".equals(payload.action())) {
					if (!VoidStateManager.canUseTools(player)) {
						return;
					}
					sendOpenScreen(player);
					return;
				}
				ActionDispatcher.handle(player, payload.action(), payload.payloadJson());
			});
		});
	}

	public static void sendOpenScreen(ServerPlayerEntity player) {
		String json = buildSnapshotJson(player, "", true);
		ServerPlayNetworking.send(player, new OpenScreenS2CPayload(json));
	}

	public static void sendOpenBuilderScreen(ServerPlayerEntity player) {
		String json = buildSnapshotJson(player, "", true);
		ServerPlayNetworking.send(player, new OpenBuilderScreenS2CPayload(json));
	}

	public static void sendOpenScannerScreen(ServerPlayerEntity player) {
		String json = buildSnapshotJson(player, "", true);
		ServerPlayNetworking.send(player, new OpenScannerScreenS2CPayload(json));
	}

	public static void sendCustomBlueprintsSync(ServerPlayerEntity player) {
		String json = HouseBuilderCatalog.exportCustomBlueprintsJson();
		ServerPlayNetworking.send(player, new CustomBlueprintsSyncS2CPayload(json));
	}

	public static void broadcastCustomBlueprints(MinecraftServer server) {
		if (server == null) return;
		String json = HouseBuilderCatalog.exportCustomBlueprintsJson();
		CustomBlueprintsSyncS2CPayload pkt = new CustomBlueprintsSyncS2CPayload(json);
		for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
			ServerPlayNetworking.send(p, pkt);
		}
	}

	public static void sendVoidBackpackSync(ServerPlayerEntity player, boolean openScreen, String toast, boolean toastOk) {
		MinecraftServer server = McCompat.server(player);
		if (server == null) return;
		PlayerProfile profile = VoidStateManager.getProfile(player);
		List<ItemStack> items = VoidBackpackFeature.snapshotSlotsForSync(server, player.getUuid());
		int flags = (profile.backpackAutoOverflow ? 1 : 0)
				| (profile.backpackAutoRefill ? 2 : 0)
				| (profile.backpackFilterJunk ? 4 : 0);
		ServerPlayNetworking.send(player, new VoidBackpackSyncS2CPayload(
				items,
				flags,
				openScreen,
				toast == null ? "" : toast,
				toastOk
		));
	}

	private record CachedEnchantMeta(
			net.minecraft.registry.entry.RegistryEntry.Reference<Enchantment> entry,
			String id,
			String name,
			int maxLevel,
			boolean curse
	) {
	}

	private static volatile Registry<Enchantment> cachedEnchantRegistry = null;
	private static volatile List<CachedEnchantMeta> cachedEnchantMetaList = List.of();

	private static List<CachedEnchantMeta> getSortedEnchantMeta(Registry<Enchantment> enchReg) {
		if (cachedEnchantRegistry == enchReg && !cachedEnchantMetaList.isEmpty()) {
			return cachedEnchantMetaList;
		}
		List<CachedEnchantMeta> built = enchReg.streamEntries()
				.sorted(Comparator.comparing(e -> e.registryKey().getValue().getPath()))
				.map(entry -> new CachedEnchantMeta(
						entry,
						entry.registryKey().getValue().toString(),
						stripRomanSuffix(Enchantment.getName(entry, 1).getString(), entry.value().getMaxLevel()),
						entry.value().getMaxLevel(),
						entry.isIn(CURSE_TAG)
				))
				.toList();
		cachedEnchantMetaList = built;
		cachedEnchantRegistry = enchReg;
		return built;
	}

	public static void sendSyncState(ServerPlayerEntity player, String toastMessage, boolean toastSuccess) {
		String json = buildSnapshotJson(player, toastMessage, toastSuccess, true);
		ServerPlayNetworking.send(player, new SyncStateS2CPayload(json));
	}

	/**
	 * Lightweight state sync for frequent tick/combat/builder updates.
	 * Skips large Dashboard-only catalogs (weaponCatalog, aimMobCatalog, enchantCatalog,
	 * uncraftRecipes, bagWeapons, gearSlots, waypoints, gamerules, onlinePlayers) while
	 * keeping all live gameplay, HUD, Wheel, System, Builder, and Void Backpack state fresh.
	 */
	public static void sendLightSyncState(ServerPlayerEntity player, String toastMessage, boolean toastSuccess) {
		String json = buildSnapshotJson(player, toastMessage, toastSuccess, false);
		ServerPlayNetworking.send(player, new SyncStateS2CPayload(json));
	}

	public static void sendRewindEvent(ServerPlayerEntity player, String rewindJson) {
		ServerPlayNetworking.send(player, new RewindEventS2CPayload(rewindJson));
	}

	public static void sendSystemEvent(ServerPlayerEntity player, String systemJson) {
		ServerPlayNetworking.send(player, new SystemEventS2CPayload(systemJson));
	}

	public static void sendTimeStopEvent(ServerPlayerEntity player, boolean active, String event, int hits, float damage) {
		sendTimeStopEvent(player, active, event, hits, damage, -1);
	}

	/**
	 * @param casterEntityId network entity id of the player performing the Time Stop / Resume gesture
	 *                       (drives the cinematic camera + finger-snap pose on clients), or -1 if none.
	 */
	public static void sendTimeStopEvent(ServerPlayerEntity player, boolean active, String event, int hits, float damage, int casterEntityId) {
		JsonObject o = new JsonObject();
		o.addProperty("active", active);
		o.addProperty("event", event == null ? "" : event);
		o.addProperty("hits", hits);
		o.addProperty("damage", Math.round(damage * 10.0F) / 10.0F);
		o.addProperty("caster", casterEntityId);
		ServerPlayNetworking.send(player, new TimeStopEventS2CPayload(GSON.toJson(o)));
	}

	public static void sendWheelStateTo(
			ServerPlayerEntity receiver,
			int entityId,
			boolean equipped,
			int mode,
			int totalSteps,
			int animKind
	) {
		ServerPlayNetworking.send(receiver, new WheelSyncS2CPayload(entityId, equipped, mode, totalSteps, animKind));
	}

	public static void broadcastWheelState(
			MinecraftServer server,
			int entityId,
			boolean equipped,
			int mode,
			int totalSteps,
			int animKind
	) {
		WheelSyncS2CPayload pkt = new WheelSyncS2CPayload(entityId, equipped, mode, totalSteps, animKind);
		for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
			ServerPlayNetworking.send(p, pkt);
		}
	}

	public static String buildSnapshotJson(ServerPlayerEntity player, String toastMessage, boolean toastSuccess) {
		return buildSnapshotJson(player, toastMessage, toastSuccess, true);
	}

	public static String buildSnapshotJson(ServerPlayerEntity player, String toastMessage, boolean toastSuccess, boolean includeHeavyCatalogs) {
		MinecraftServer server = McCompat.server(player);
		VoidStateManager.WorldData worldData = VoidStateManager.get(server);
		PlayerProfile profile = VoidStateManager.getProfile(player);

		JsonObject root = new JsonObject();
		if (!includeHeavyCatalogs) {
			root.addProperty("light", true);
		}
		root.addProperty("toast", toastMessage == null ? "" : toastMessage);
		root.addProperty("toastOk", toastSuccess);

		// Player stats & live badges
		root.addProperty("totemCount", ProtectionHandler.countTotems(player));
		root.addProperty("xpLevel", player.experienceLevel);
		root.addProperty("xpTotal", player.totalExperience);
		root.addProperty("health", player.getHealth());
		root.addProperty("maxHealth", player.getMaxHealth());
		root.addProperty("dimension", McCompat.world(player).getRegistryKey().getValue().toString());
		root.addProperty("posX", Math.round(player.getX() * 10.0) / 10.0);
		root.addProperty("posY", Math.round(player.getY() * 10.0) / 10.0);
		root.addProperty("posZ", Math.round(player.getZ() * 10.0) / 10.0);

		boolean worldHardcore = server.getSaveProperties().isHardcore();
		GameMode gm = player.interactionManager.getGameMode();
		String activeMode = switch (gm) {
			case CREATIVE -> "creative";
			case ADVENTURE -> "adventure";
			case SPECTATOR -> "spectator";
			case SURVIVAL -> worldHardcore ? "hardcore" : "survival";
		};
		root.addProperty("worldHardcore", worldHardcore);
		root.addProperty("gameMode", activeMode);
		root.addProperty("uiTheme", profile.uiTheme);

		// Protection
		root.addProperty("immortal", profile.immortal);
		root.addProperty("fullbright", profile.fullbright);
		root.addProperty("autoTotem", profile.autoTotem);
		root.addProperty("autoTotemOffhand", profile.autoTotemOffhand);
		root.addProperty("panicSaver", profile.panicSaver);
		root.addProperty("panicHpThreshold", profile.panicHpThreshold);
		root.addProperty("returnByDeath", profile.returnByDeath);
		root.addProperty("returnByDeathSeconds", profile.returnByDeathSeconds);
		root.addProperty("returnByDeathCooldown", profile.returnByDeathCooldown);
		long remCdTicks = Math.max(0L, profile.returnByDeathReadyTick - server.getTicks());
		root.addProperty("returnByDeathCooldownLeft", (int) Math.ceil(remCdTicks / 20.0));
		root.addProperty("timeStopEnabled", profile.timeStopEnabled);
		root.addProperty("timeStopActive", TimeStopFeature.isTimeStopped(server));

		// Vein & Tree
		root.addProperty("veinMiner", profile.veinMiner);
		root.addProperty("treeCapitator", profile.treeCapitator);
		root.addProperty("veinMaxBlocks", profile.veinMaxBlocks);
		root.addProperty("veinAutoCollect", profile.veinAutoCollect);
		root.addProperty("instantSmelt", VoidStateManager.isInstantSmeltEnabled(server));
		root.addProperty("fastLeafDecay", profile.fastLeafDecay);

		// Auto Pilot
		root.addProperty("autoPilot", profile.autoPilot);
		root.addProperty("apOreMask", profile.apOreMask);
		root.addProperty("apPriorityMask", profile.apPriorityMask);
		root.addProperty("apRadius", profile.apRadius);
		root.addProperty("apMinY", profile.apMinY);
		root.addProperty("apMaxY", profile.apMaxY);
		root.addProperty("apTarget", profile.apTarget);
		root.addProperty("apFleeHp", profile.apFleeHp);
		root.addProperty("apFight", profile.apFight);
		root.addProperty("apEat", profile.apEat);
		root.addProperty("apTorch", profile.apTorch);
		root.addProperty("apCraft", profile.apCraft);
		root.addProperty("apTrash", profile.apTrash);
		root.addProperty("apBackpack", profile.apBackpack);

		// Sneak Grow
		root.addProperty("sneakGrow", profile.sneakGrow);
		root.addProperty("sneakGrowInstant", profile.sneakGrowInstant);
		root.addProperty("sneakGrowRadius", profile.sneakGrowRadius);
		root.addProperty("sneakGrowSpeed", profile.sneakGrowSpeed);
		root.addProperty("sneakGrowParticles", profile.sneakGrowParticles);

		// Ore Plus+
		root.addProperty("orePlusEnabled", worldData.orePlusEnabled);
		root.addProperty("orePlusMultiplier", worldData.orePlusMultiplier);
		JsonObject oresObj = new JsonObject();
		for (String k : VoidStateManager.ALL_ORE_KEYS) {
			oresObj.addProperty(k, Boolean.TRUE.equals(worldData.oreToggles.getOrDefault(k, true)));
		}
		root.add("ores", oresObj);

		// Live Weapon Damage Studio (Global All-Weapons Catalog + Per-Item Bag Forge)
		root.addProperty("weaponStudioEnabled", worldData.weaponStudioEnabled);
		root.addProperty("globalWeaponMultiplier", worldData.globalWeaponMultiplier);
		if (includeHeavyCatalogs) {
			WeaponDamageFeature.syncPlayerInventory(player, worldData);
			int resolvedWeaponSlot = WeaponDamageFeature.resolveSelectedWeaponSlot(player, profile.selectedWeaponSlot);
			profile.selectedWeaponSlot = resolvedWeaponSlot;
			root.addProperty("selectedWeaponSlot", resolvedWeaponSlot);
			root.addProperty("selectedWeaponSlotLabel", EnchantFeature.describeSlot(player, resolvedWeaponSlot));

			JsonArray bagWeaponsArr = new JsonArray();
			for (WeaponDamageFeature.BagWeaponEntry bwe : WeaponDamageFeature.collectBagWeapons(player)) {
				JsonObject bo = new JsonObject();
				bo.addProperty("slot", bwe.slot());
				bo.addProperty("tag", bwe.tag());
				bo.addProperty("itemId", bwe.itemId());
				bo.addProperty("name", bwe.name());
				bo.addProperty("vanillaDamage", bwe.vanillaDamage());
				bo.addProperty("vanillaSpeed", bwe.vanillaSpeed());
				bo.addProperty("currentDamage", bwe.currentDamage());
				bo.addProperty("currentSpeed", bwe.currentSpeed());
				bo.addProperty("customItem", bwe.customItem());
				bo.addProperty("catalogOverridden", bwe.catalogOverridden());
				bagWeaponsArr.add(bo);
			}
			root.add("bagWeapons", bagWeaponsArr);

			JsonArray weaponCatArr = new JsonArray();
			for (WeaponDamageFeature.CatalogWeaponEntry cwe : WeaponDamageFeature.collectWeaponCatalog(worldData)) {
				JsonObject wo = new JsonObject();
				wo.addProperty("id", cwe.id());
				wo.addProperty("name", cwe.name());
				wo.addProperty("category", cwe.category());
				wo.addProperty("vanillaDamage", cwe.vanillaDamage());
				wo.addProperty("vanillaSpeed", cwe.vanillaSpeed());
				wo.addProperty("activeDamage", cwe.activeDamage());
				wo.addProperty("activeSpeed", cwe.activeSpeed());
				wo.addProperty("overridden", cwe.overridden());
				weaponCatArr.add(wo);
			}
			root.add("weaponCatalog", weaponCatArr);
		}

		// Combat Aim (Aimbot, Silent Aim, FOV Circle, Line-of-Sight & Mob Exclusion Filter)
		root.addProperty("aimbotEnabled", profile.aimbotEnabled);
		root.addProperty("aimSilentEnabled", profile.aimSilentEnabled);
		root.addProperty("aimShowFovCircle", profile.aimShowFovCircle);
		root.addProperty("aimVisibleOnly", profile.aimVisibleOnly);
		root.addProperty("aimWeaponOnly", profile.aimWeaponOnly);
		root.addProperty("autoCritEnabled", profile.autoCritEnabled);
		root.addProperty("aimFovDegrees", profile.aimFovDegrees);
		root.addProperty("aimSmoothSpeed", profile.aimSmoothSpeed);
		root.addProperty("aimMaxReach", profile.aimMaxReach);
		root.addProperty("aimProtectPets", profile.aimProtectPets);
		root.addProperty("aimProtectVillagers", profile.aimProtectVillagers);
		root.addProperty("aimProtectPassive", profile.aimProtectPassive);
		root.addProperty("aimProtectNeutral", profile.aimProtectNeutral);
		root.addProperty("aimProtectNamed", profile.aimProtectNamed);
		root.addProperty("aimProtectPlayers", profile.aimProtectPlayers);

		Set<String> exclSet = profile.aimExcludedMobs == null ? Set.of() : new HashSet<>(profile.aimExcludedMobs);
		JsonArray exclArr = new JsonArray();
		for (String eid : exclSet) {
			exclArr.add(eid);
		}
		root.add("aimExcludedMobs", exclArr);

		if (includeHeavyCatalogs) {
			JsonArray mobCatArr = new JsonArray();
			for (CombatAimFeature.MobFilterEntry mfe : CombatAimFeature.collectMobCatalog(exclSet)) {
				JsonObject mo = new JsonObject();
				mo.addProperty("id", mfe.id());
				mo.addProperty("name", mfe.name());
				mo.addProperty("group", mfe.group());
				mo.addProperty("excluded", mfe.excluded());
				mobCatArr.add(mo);
			}
			root.add("aimMobCatalog", mobCatArr);
		}

		// Enchantment Studio & Target Item details (Armor / Offhand / Hotbar / Backpack)
		root.addProperty("bypassEnchantConflicts", profile.bypassEnchantConflicts);
		root.addProperty("upgraderPity", profile.upgraderPity);
		root.addProperty("upgraderFailStreak", profile.upgraderFailStreak);

		if (includeHeavyCatalogs) {
			int resolvedSlot = EnchantFeature.resolveEffectiveSlotIndex(player, profile.selectedEnchantSlot);
			profile.selectedEnchantSlot = resolvedSlot;
			ItemStack targetStack = EnchantFeature.getStackAtSlot(player, resolvedSlot);

			root.addProperty("selectedEnchantSlot", resolvedSlot);
			root.addProperty("targetSlotLabel", EnchantFeature.describeSlot(player, resolvedSlot));

			JsonArray gearArr = new JsonArray();
			for (EnchantFeature.GearSlotEntry ge : EnchantFeature.collectEnchantableSlots(player)) {
				JsonObject go = new JsonObject();
				go.addProperty("slot", ge.slot());
				go.addProperty("tag", ge.tag());
				go.addProperty("name", ge.stack().getName().getString());
				go.addProperty("enchantCount", ge.enchantCount());
				gearArr.add(go);
			}
			root.add("gearSlots", gearArr);

			ItemStack held = player.getMainHandStack();
			JsonObject heldObj = new JsonObject();
			heldObj.addProperty("empty", held.isEmpty());
			if (!held.isEmpty()) {
				heldObj.addProperty("id", Registries.ITEM.getId(held.getItem()).toString());
				heldObj.addProperty("name", held.getName().getString());
				heldObj.addProperty("damage", held.getDamage());
				heldObj.addProperty("maxDamage", held.getMaxDamage());
				heldObj.addProperty("damageable", held.isDamageable());
			}
			root.add("held", heldObj);

			// Registry catalog of all Enchantments + current level on SELECTED target item
			Registry<Enchantment> enchReg = server.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT);
			ItemEnchantmentsComponent targetEnchants = targetStack.isEmpty()
					? ItemEnchantmentsComponent.DEFAULT
					: (targetStack.isOf(Items.ENCHANTED_BOOK)
							? targetStack.getOrDefault(DataComponentTypes.STORED_ENCHANTMENTS, ItemEnchantmentsComponent.DEFAULT)
							: EnchantmentHelper.getEnchantments(targetStack));

			JsonArray enchCatalog = new JsonArray();
			for (CachedEnchantMeta meta : getSortedEnchantMeta(enchReg)) {
				JsonObject eo = new JsonObject();
				int curLv = targetStack.isEmpty() ? 0 : targetEnchants.getLevel(meta.entry());
				boolean fitsHeld = !targetStack.isEmpty() && (targetStack.isOf(Items.ENCHANTED_BOOK) || meta.entry().value().isAcceptableItem(targetStack));
				eo.addProperty("id", meta.id());
				eo.addProperty("name", meta.name());
				eo.addProperty("maxLevel", meta.maxLevel());
				eo.addProperty("currentLevel", curLv);
				eo.addProperty("currentRoman", curLv > 0 ? EnchantFeature.toRoman(curLv) : "");
				eo.addProperty("fitsHeld", fitsHeld);
				eo.addProperty("curse", meta.curse());
				enchCatalog.add(eo);
			}
			root.add("enchantCatalog", enchCatalog);

			// Repair summary + Synced Uncraft recipe breakdowns for all items currently in player's inventory
			int damagedCount = 0;
			PlayerInventory inv = player.getInventory();
			Set<Item> seenUncraftItems = new HashSet<>();
			JsonObject uncraftRecipesObj = new JsonObject();
			for (int slot = 0; slot <= PlayerInventory.OFF_HAND_SLOT; slot++) {
				ItemStack s = inv.getStack(slot);
				if (s.isEmpty()) continue;
				if (s.isDamaged()) {
					damagedCount++;
				}
				Item item = s.getItem();
				if (seenUncraftItems.add(item)) {
					UncraftFeature.RecipeBreakdown rb = UncraftFeature.resolveRecipeFromManager(server.getRecipeManager(), item);
					if (rb != null && !rb.ingredientsPerBatch().isEmpty()) {
						JsonObject rbo = new JsonObject();
						rbo.addProperty("out", rb.outputCountPerBatch());
						JsonArray ingArr = new JsonArray();
						for (ItemStack ing : rb.ingredientsPerBatch()) {
							if (ing.isEmpty()) continue;
							JsonObject io = new JsonObject();
							io.addProperty("id", Registries.ITEM.getId(ing.getItem()).toString());
							io.addProperty("count", ing.getCount());
							ingArr.add(io);
						}
						rbo.add("ing", ingArr);
						uncraftRecipesObj.add(Registries.ITEM.getId(item).toString(), rbo);
					}
				}
			}
			root.addProperty("damagedCount", damagedCount);
			root.add("uncraftRecipes", uncraftRecipesObj);

			// Online Players
			JsonArray playersArr = new JsonArray();
			for (ServerPlayerEntity online : server.getPlayerManager().getPlayerList()) {
				playersArr.add(online.getName().getString());
			}
			root.add("onlinePlayers", playersArr);
		}

		// Last Teleport Origin (for ↩ Back button)
		if (profile.lastTeleportOrigin != null) {
			WaypointEntry back = profile.lastTeleportOrigin;
			JsonObject bo = new JsonObject();
			bo.addProperty("label", back.name);
			bo.addProperty("dimension", back.dimension);
			bo.addProperty("x", back.x);
			bo.addProperty("y", back.y);
			bo.addProperty("z", back.z);
			root.add("lastLocation", bo);
		}

		// Pending Item Upgrader Roll Outcome
		if (profile.pendingRollOutcome != null) {
			var ro = profile.pendingRollOutcome;
			profile.pendingRollOutcome = null;
			JsonObject uo = new JsonObject();
			uo.addProperty("seq", profile.lastUpgradeRollSeq);
			uo.addProperty("won", ro.won());
			uo.addProperty("pityTriggered", ro.pityTriggered());
			uo.addProperty("chance", ro.chance());
			uo.addProperty("rolled", ro.rolled());
			uo.addProperty("targetId", ro.targetId());
			uo.addProperty("targetName", ro.targetName());
			uo.addProperty("amount", ro.sacrificedAmount());
			uo.addProperty("xpRefund", ro.xpRefund());
			uo.addProperty("inheritedEnchants", ro.inheritedEnchants());
			uo.addProperty("pityBefore", ro.pityBefore());
			uo.addProperty("pityAfter", ro.pityAfter());
			uo.addProperty("pityGain", ro.pityGain());
			root.add("upgraderRoll", uo);
		}

		if (includeHeavyCatalogs) {
			// Waypoints
			JsonArray wpArr = new JsonArray();
			for (WaypointEntry wp : profile.waypoints) {
				JsonObject wo = new JsonObject();
				wo.addProperty("id", wp.id);
				wo.addProperty("name", wp.name);
				wo.addProperty("dimension", wp.dimension);
				wo.addProperty("x", wp.x);
				wo.addProperty("y", wp.y);
				wo.addProperty("z", wp.z);
				wo.addProperty("color", wp.color);
				wpArr.add(wo);
			}
			root.add("waypoints", wpArr);

			// GameRules
			GameRules gr = server.getOverworld().getGameRules();
			JsonObject rulesObj = new JsonObject();
			rulesObj.addProperty("keepInventory", Boolean.TRUE.equals(gr.getValue(GameRules.KEEP_INVENTORY)));
			rulesObj.addProperty("mobGriefing", Boolean.TRUE.equals(gr.getValue(GameRules.DO_MOB_GRIEFING)));
			rulesObj.addProperty("daylightCycle", Boolean.TRUE.equals(gr.getValue(GameRules.ADVANCE_TIME)));
			rulesObj.addProperty("weatherCycle", Boolean.TRUE.equals(gr.getValue(GameRules.ADVANCE_WEATHER)));
			rulesObj.addProperty("immediateRespawn", Boolean.TRUE.equals(gr.getValue(GameRules.DO_IMMEDIATE_RESPAWN)));
			rulesObj.addProperty("pvp", Boolean.TRUE.equals(gr.getValue(GameRules.PVP)));
			root.add("gamerules", rulesObj);
		}

		// Wheel of Adaptation & Head Pop-out Sub-Slot
		root.addProperty("wheelEquipped", profile.wheelEquipped);
		root.addProperty("adaptationMode", profile.adaptationMode);
		root.addProperty("adaptationMaxSlots", profile.adaptationMaxSlots);
		root.addProperty("wheelKeepOnDeath", profile.wheelKeepOnDeath);
		root.addProperty("wheelUndyingEnabled", profile.wheelUndyingEnabled);
		long undyingLeftTicks = Math.max(0L, profile.wheelUndyingReadyTick - server.getTicks());
		root.addProperty("wheelUndyingCooldownLeft", (int) Math.ceil(undyingLeftTicks / 20.0));
		root.addProperty("totalWheelSteps", profile.totalWheelSteps);

		JsonArray adaptArr = new JsonArray();
		for (PlayerProfile.AdaptationEntry ae : profile.adaptations) {
			JsonObject ao = new JsonObject();
			ao.addProperty("key", ae.key);
			ao.addProperty("category", ae.category);
			ao.addProperty("label", ae.label);
			ao.addProperty("turns", ae.turns);
			ao.addProperty("needed", ae.needed);
			ao.addProperty("points", Math.round(ae.points * 10.0) / 10.0);
			ao.addProperty("needPoints", AdaptationFeature.pointsNeededForTurn(ae.needed));
			ao.addProperty("tierIndex", ae.tierIndex);
			String tierName = (ae.tierIndex >= 0 && ae.tierIndex < AdaptationFeature.TIER_NAMES.length)
					? AdaptationFeature.TIER_NAMES[ae.tierIndex] : "Advanced";
			ao.addProperty("tierName", tierName);
			ao.addProperty("evoTurns", ae.evoTurns);
			ao.addProperty("evoNeeded", ae.evoNeeded);
			ao.addProperty("evoPoints", Math.round(ae.evoPoints * 10.0) / 10.0);
			ao.addProperty("needEvoPoints", AdaptationFeature.pointsNeededForTurn(ae.evoNeeded));
			ao.addProperty("adapted", ae.adapted);
			ao.addProperty("evolved", ae.evolved);
			ao.addProperty("locked", ae.locked);
			ao.addProperty("active", AdaptationFeature.isEntryActivelyAnalysing(player.getUuid(), ae.key));
			ao.addProperty("spinning", AdaptationFeature.isEntrySpinning(player.getUuid(), ae.key));
			adaptArr.add(ao);
		}
		root.add("adaptations", adaptArr);

		JsonArray atkAdaptArr = new JsonArray();
		for (PlayerProfile.AttackAdaptEntry atk : profile.attackAdaptations) {
			JsonObject ko = new JsonObject();
			ko.addProperty("key", atk.key);
			ko.addProperty("label", atk.label);
			ko.addProperty("turns", atk.turns);
			ko.addProperty("needed", atk.needed);
			ko.addProperty("subHits", atk.subHits);
			ko.addProperty("hits", atk.hits);
			ko.addProperty("locked", atk.locked);
			atkAdaptArr.add(ko);
		}
		root.add("attackAdaptations", atkAdaptArr);

		// Hunter System Quest ("THE SYSTEM")
		root.add("system", SystemQuestFeature.buildSystemJsonForPlayer(server, player, profile));

		// House Builder (Builder Wand & Blueprint Studio)
		root.add("builder", HouseBuilderFeature.buildBuilderJson(player, profile));

		// Waypoint settings
		root.addProperty("waypointBeacons", profile.waypointBeacons);
		root.addProperty("autoDeathWaypoint", profile.autoDeathWaypoint);

		// Void Backpack summary
		root.addProperty("backpackUsed", VoidBackpackFeature.getUsedSlotCount(server, player.getUuid()));
		root.addProperty("backpackAutoOverflow", profile.backpackAutoOverflow);
		root.addProperty("backpackAutoRefill", profile.backpackAutoRefill);
		root.addProperty("backpackFilterJunk", profile.backpackFilterJunk);

		// Merchant Decree (Villager Trade & Breeding Master)
		root.addProperty("merchantInfiniteRestock", profile.merchantInfiniteRestock);
		root.addProperty("merchantDiscountAura", profile.merchantDiscountAura);
		if (includeHeavyCatalogs) {
			root.add("nearbyVillagers", MerchantFeature.buildNearbyVillagersJson(player));
		}

		return GSON.toJson(root);
	}

	private static String stripRomanSuffix(String rawName, int maxLevel) {
		if (maxLevel > 1 && rawName.endsWith(" I")) {
			return rawName.substring(0, rawName.length() - 2);
		}
		return rawName;
	}
}
