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
import com.axell.voidclient.state.settings.SettingsRegistry;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;

public final class VoidNetworking {
	private static final Gson GSON = new Gson();
	private static final TagKey<Enchantment> CURSE_TAG = TagKey.create(Registries.ENCHANTMENT, Identifier.withDefaultNamespace("curse"));

	public record SyncStateS2CPayload(String json) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<SyncStateS2CPayload> ID =
				new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "sync_state"));
		public static final StreamCodec<RegistryFriendlyByteBuf, SyncStateS2CPayload> CODEC =
				StreamCodec.composite(ByteBufCodecs.stringUtf8(262144), SyncStateS2CPayload::json, SyncStateS2CPayload::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return ID;
		}
	}

	public record OpenScreenS2CPayload(String json) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<OpenScreenS2CPayload> ID =
				new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "open_screen"));
		public static final StreamCodec<RegistryFriendlyByteBuf, OpenScreenS2CPayload> CODEC =
				StreamCodec.composite(ByteBufCodecs.stringUtf8(262144), OpenScreenS2CPayload::json, OpenScreenS2CPayload::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return ID;
		}
	}

	public record OpenBuilderScreenS2CPayload(String json) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<OpenBuilderScreenS2CPayload> ID =
				new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "open_builder_screen"));
		public static final StreamCodec<RegistryFriendlyByteBuf, OpenBuilderScreenS2CPayload> CODEC =
				StreamCodec.composite(ByteBufCodecs.stringUtf8(262144), OpenBuilderScreenS2CPayload::json, OpenBuilderScreenS2CPayload::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return ID;
		}
	}

	public record OpenScannerScreenS2CPayload(String json) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<OpenScannerScreenS2CPayload> ID =
				new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "open_scanner_screen"));
		public static final StreamCodec<RegistryFriendlyByteBuf, OpenScannerScreenS2CPayload> CODEC =
				StreamCodec.composite(ByteBufCodecs.stringUtf8(262144), OpenScannerScreenS2CPayload::json, OpenScannerScreenS2CPayload::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return ID;
		}
	}

	public record CustomBlueprintsSyncS2CPayload(String json) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<CustomBlueprintsSyncS2CPayload> ID =
				new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "custom_blueprints_sync"));
		public static final StreamCodec<RegistryFriendlyByteBuf, CustomBlueprintsSyncS2CPayload> CODEC =
				StreamCodec.composite(ByteBufCodecs.stringUtf8(1048576), CustomBlueprintsSyncS2CPayload::json, CustomBlueprintsSyncS2CPayload::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return ID;
		}
	}

	public record VoidBackpackSyncS2CPayload(
			List<ItemStack> items,
			int flags,
			boolean openScreen,
			String toast,
			boolean toastOk
	) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<VoidBackpackSyncS2CPayload> ID =
				new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "void_backpack_sync"));
		public static final StreamCodec<RegistryFriendlyByteBuf, VoidBackpackSyncS2CPayload> CODEC =
				StreamCodec.composite(
						ItemStack.OPTIONAL_LIST_STREAM_CODEC, VoidBackpackSyncS2CPayload::items,
						ByteBufCodecs.INT, VoidBackpackSyncS2CPayload::flags,
						ByteBufCodecs.BOOL, VoidBackpackSyncS2CPayload::openScreen,
						ByteBufCodecs.stringUtf8(1024), VoidBackpackSyncS2CPayload::toast,
						ByteBufCodecs.BOOL, VoidBackpackSyncS2CPayload::toastOk,
						VoidBackpackSyncS2CPayload::new
				);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return ID;
		}
	}

	public record RewindEventS2CPayload(String json) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<RewindEventS2CPayload> ID =
				new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "rewind_event"));
		public static final StreamCodec<RegistryFriendlyByteBuf, RewindEventS2CPayload> CODEC =
				StreamCodec.composite(ByteBufCodecs.stringUtf8(262144), RewindEventS2CPayload::json, RewindEventS2CPayload::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return ID;
		}
	}

	public record TimeStopEventS2CPayload(String json) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<TimeStopEventS2CPayload> ID =
				new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "timestop_event"));
		public static final StreamCodec<RegistryFriendlyByteBuf, TimeStopEventS2CPayload> CODEC =
				StreamCodec.composite(ByteBufCodecs.stringUtf8(16384), TimeStopEventS2CPayload::json, TimeStopEventS2CPayload::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return ID;
		}
	}

	public record WheelSyncS2CPayload(
			int entityId,
			boolean equipped,
			int mode,
			int totalSteps,
			int animKind
	) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<WheelSyncS2CPayload> ID =
				new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "wheel_sync"));
		public static final StreamCodec<RegistryFriendlyByteBuf, WheelSyncS2CPayload> CODEC =
				StreamCodec.composite(
						ByteBufCodecs.INT, WheelSyncS2CPayload::entityId,
						ByteBufCodecs.BOOL, WheelSyncS2CPayload::equipped,
						ByteBufCodecs.INT, WheelSyncS2CPayload::mode,
						ByteBufCodecs.INT, WheelSyncS2CPayload::totalSteps,
						ByteBufCodecs.INT, WheelSyncS2CPayload::animKind,
						WheelSyncS2CPayload::new
				);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return ID;
		}
	}

	public record SystemEventS2CPayload(String json) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<SystemEventS2CPayload> ID =
				new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "system_event"));
		public static final StreamCodec<RegistryFriendlyByteBuf, SystemEventS2CPayload> CODEC =
				StreamCodec.composite(ByteBufCodecs.stringUtf8(32768), SystemEventS2CPayload::json, SystemEventS2CPayload::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return ID;
		}
	}

	public record ActionC2SPayload(String action, String payloadJson) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<ActionC2SPayload> ID =
				new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "action"));
		public static final StreamCodec<RegistryFriendlyByteBuf, ActionC2SPayload> CODEC =
				StreamCodec.composite(
						ByteBufCodecs.stringUtf8(128), ActionC2SPayload::action,
						ByteBufCodecs.stringUtf8(65536), ActionC2SPayload::payloadJson,
						ActionC2SPayload::new
				);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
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
			ServerPlayer player = context.player();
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

	public static void sendOpenScreen(ServerPlayer player) {
		String json = buildSnapshotJson(player, "", true);
		ServerPlayNetworking.send(player, new OpenScreenS2CPayload(json));
	}

	public static void sendOpenBuilderScreen(ServerPlayer player) {
		String json = buildSnapshotJson(player, "", true);
		ServerPlayNetworking.send(player, new OpenBuilderScreenS2CPayload(json));
	}

	public static void sendOpenScannerScreen(ServerPlayer player) {
		String json = buildSnapshotJson(player, "", true);
		ServerPlayNetworking.send(player, new OpenScannerScreenS2CPayload(json));
	}

	public static void sendCustomBlueprintsSync(ServerPlayer player) {
		String json = HouseBuilderCatalog.exportCustomBlueprintsJson();
		ServerPlayNetworking.send(player, new CustomBlueprintsSyncS2CPayload(json));
	}

	public static void broadcastCustomBlueprints(MinecraftServer server) {
		if (server == null) return;
		String json = HouseBuilderCatalog.exportCustomBlueprintsJson();
		CustomBlueprintsSyncS2CPayload pkt = new CustomBlueprintsSyncS2CPayload(json);
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			ServerPlayNetworking.send(p, pkt);
		}
	}

	public static void sendVoidBackpackSync(ServerPlayer player, boolean openScreen, String toast, boolean toastOk) {
		MinecraftServer server = McCompat.server(player);
		if (server == null) return;
		PlayerProfile profile = VoidStateManager.getProfile(player);
		List<ItemStack> items = VoidBackpackFeature.snapshotSlotsForSync(server, player.getUUID());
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
			net.minecraft.core.Holder.Reference<Enchantment> entry,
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
		List<CachedEnchantMeta> built = enchReg.listElements()
				.sorted(Comparator.comparing(e -> e.key().identifier().getPath()))
				.map(entry -> new CachedEnchantMeta(
						entry,
						entry.key().identifier().toString(),
						stripRomanSuffix(Enchantment.getFullname(entry, 1).getString(), entry.value().getMaxLevel()),
						entry.value().getMaxLevel(),
						entry.is(CURSE_TAG)
				))
				.toList();
		cachedEnchantMetaList = built;
		cachedEnchantRegistry = enchReg;
		return built;
	}

	public static void sendSyncState(ServerPlayer player, String toastMessage, boolean toastSuccess) {
		String json = buildSnapshotJson(player, toastMessage, toastSuccess, true);
		ServerPlayNetworking.send(player, new SyncStateS2CPayload(json));
	}

	/**
	 * Lightweight state sync for frequent tick/combat/builder updates.
	 * Skips large Dashboard-only catalogs (weaponCatalog, aimMobCatalog, enchantCatalog,
	 * uncraftRecipes, bagWeapons, gearSlots, waypoints, gamerules, onlinePlayers) while
	 * keeping all live gameplay, HUD, Wheel, System, Builder, and Void Backpack state fresh.
	 */
	public static void sendLightSyncState(ServerPlayer player, String toastMessage, boolean toastSuccess) {
		String json = buildSnapshotJson(player, toastMessage, toastSuccess, false);
		ServerPlayNetworking.send(player, new SyncStateS2CPayload(json));
	}

	public static void sendRewindEvent(ServerPlayer player, String rewindJson) {
		ServerPlayNetworking.send(player, new RewindEventS2CPayload(rewindJson));
	}

	public static void sendSystemEvent(ServerPlayer player, String systemJson) {
		ServerPlayNetworking.send(player, new SystemEventS2CPayload(systemJson));
	}

	public static void sendTimeStopEvent(ServerPlayer player, boolean active, String event, int hits, float damage) {
		sendTimeStopEvent(player, active, event, hits, damage, -1);
	}

	/**
	 * @param casterEntityId network entity id of the player performing the Time Stop / Resume gesture
	 *                       (drives the cinematic camera + finger-snap pose on clients), or -1 if none.
	 */
	public static void sendTimeStopEvent(ServerPlayer player, boolean active, String event, int hits, float damage, int casterEntityId) {
		JsonObject o = new JsonObject();
		o.addProperty("active", active);
		o.addProperty("event", event == null ? "" : event);
		o.addProperty("hits", hits);
		o.addProperty("damage", Math.round(damage * 10.0F) / 10.0F);
		o.addProperty("caster", casterEntityId);
		ServerPlayNetworking.send(player, new TimeStopEventS2CPayload(GSON.toJson(o)));
	}

	public static void sendWheelStateTo(
			ServerPlayer receiver,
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
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			ServerPlayNetworking.send(p, pkt);
		}
	}

	public static String buildSnapshotJson(ServerPlayer player, String toastMessage, boolean toastSuccess) {
		return buildSnapshotJson(player, toastMessage, toastSuccess, true);
	}

	public static String buildSnapshotJson(ServerPlayer player, String toastMessage, boolean toastSuccess, boolean includeHeavyCatalogs) {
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
		root.addProperty("dimension", McCompat.world(player).dimension().identifier().toString());
		root.addProperty("posX", Math.round(player.getX() * 10.0) / 10.0);
		root.addProperty("posY", Math.round(player.getY() * 10.0) / 10.0);
		root.addProperty("posZ", Math.round(player.getZ() * 10.0) / 10.0);

		boolean worldHardcore = server.getWorldData().isHardcore();
		GameType gm = player.gameMode.getGameModeForPlayer();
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
		SettingsRegistry.writeAll(profile, root); // all SettingsRegistry toggles/sliders
		root.addProperty("panicHpThreshold", profile.panicHpThreshold);
		root.addProperty("returnByDeath", profile.returnByDeath);
		root.addProperty("returnByDeathCooldown", profile.returnByDeathCooldown);
		long remCdTicks = Math.max(0L, profile.returnByDeathReadyTick - server.getTickCount());
		root.addProperty("returnByDeathCooldownLeft", (int) Math.ceil(remCdTicks / 20.0));
		root.addProperty("timeStopEnabled", profile.timeStopEnabled);
		root.addProperty("timeStopActive", TimeStopFeature.isTimeStopped(server));

		// Vein & Tree
		root.addProperty("instantSmelt", VoidStateManager.isInstantSmeltEnabled(server));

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
				go.addProperty("name", ge.stack().getHoverName().getString());
				go.addProperty("enchantCount", ge.enchantCount());
				gearArr.add(go);
			}
			root.add("gearSlots", gearArr);

			ItemStack held = player.getMainHandItem();
			JsonObject heldObj = new JsonObject();
			heldObj.addProperty("empty", held.isEmpty());
			if (!held.isEmpty()) {
				heldObj.addProperty("id", BuiltInRegistries.ITEM.getKey(held.getItem()).toString());
				heldObj.addProperty("name", held.getHoverName().getString());
				heldObj.addProperty("damage", held.getDamageValue());
				heldObj.addProperty("maxDamage", held.getMaxDamage());
				heldObj.addProperty("damageable", held.isDamageableItem());
			}
			root.add("held", heldObj);

			// Registry catalog of all Enchantments + current level on SELECTED target item
			Registry<Enchantment> enchReg = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
			ItemEnchantments targetEnchants = targetStack.isEmpty()
					? ItemEnchantments.EMPTY
					: (targetStack.is(Items.ENCHANTED_BOOK)
							? targetStack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY)
							: EnchantmentHelper.getEnchantmentsForCrafting(targetStack));

			JsonArray enchCatalog = new JsonArray();
			for (CachedEnchantMeta meta : getSortedEnchantMeta(enchReg)) {
				JsonObject eo = new JsonObject();
				int curLv = targetStack.isEmpty() ? 0 : targetEnchants.getLevel(meta.entry());
				boolean fitsHeld = !targetStack.isEmpty() && (targetStack.is(Items.ENCHANTED_BOOK) || meta.entry().value().canEnchant(targetStack));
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
			Inventory inv = player.getInventory();
			Set<Item> seenUncraftItems = new HashSet<>();
			JsonObject uncraftRecipesObj = new JsonObject();
			for (int slot = 0; slot <= Inventory.SLOT_OFFHAND; slot++) {
				ItemStack s = inv.getItem(slot);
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
							io.addProperty("id", BuiltInRegistries.ITEM.getKey(ing.getItem()).toString());
							io.addProperty("count", ing.getCount());
							ingArr.add(io);
						}
						rbo.add("ing", ingArr);
						uncraftRecipesObj.add(BuiltInRegistries.ITEM.getKey(item).toString(), rbo);
					}
				}
			}
			root.addProperty("damagedCount", damagedCount);
			root.add("uncraftRecipes", uncraftRecipesObj);

			// Online Players
			JsonArray playersArr = new JsonArray();
			for (ServerPlayer online : server.getPlayerList().getPlayers()) {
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
			GameRules gr = server.overworld().getGameRules();
			JsonObject rulesObj = new JsonObject();
			rulesObj.addProperty("keepInventory", Boolean.TRUE.equals(gr.get(GameRules.KEEP_INVENTORY)));
			rulesObj.addProperty("mobGriefing", Boolean.TRUE.equals(gr.get(GameRules.MOB_GRIEFING)));
			rulesObj.addProperty("daylightCycle", Boolean.TRUE.equals(gr.get(GameRules.ADVANCE_TIME)));
			rulesObj.addProperty("weatherCycle", Boolean.TRUE.equals(gr.get(GameRules.ADVANCE_WEATHER)));
			rulesObj.addProperty("immediateRespawn", Boolean.TRUE.equals(gr.get(GameRules.IMMEDIATE_RESPAWN)));
			rulesObj.addProperty("pvp", Boolean.TRUE.equals(gr.get(GameRules.PVP)));
			root.add("gamerules", rulesObj);
		}

		// Wheel of Adaptation & Head Pop-out Sub-Slot
		root.addProperty("wheelEquipped", profile.wheelEquipped);
		root.addProperty("adaptationMode", profile.adaptationMode);
		root.addProperty("adaptationMaxSlots", profile.adaptationMaxSlots);
		root.addProperty("wheelKeepOnDeath", profile.wheelKeepOnDeath);
		root.addProperty("wheelUndyingEnabled", profile.wheelUndyingEnabled);
		long undyingLeftTicks = Math.max(0L, profile.wheelUndyingReadyTick - server.getTickCount());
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
			ao.addProperty("active", AdaptationFeature.isEntryActivelyAnalysing(player.getUUID(), ae.key));
			ao.addProperty("spinning", AdaptationFeature.isEntrySpinning(player.getUUID(), ae.key));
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
		root.addProperty("backpackUsed", VoidBackpackFeature.getUsedSlotCount(server, player.getUUID()));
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
