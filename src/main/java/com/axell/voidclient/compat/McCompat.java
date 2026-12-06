package com.axell.voidclient.compat;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
//? if >=1.21.11 {
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRules;
//?} else {
/*import net.minecraft.world.level.GameRules;
*///?}
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import com.axell.voidclient.mixin.MerchantEntityAccessor;
import com.axell.voidclient.mixin.ShapedRecipeAccessor;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import com.axell.voidclient.mixin.ShapelessRecipeAccessor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
//? if >=26.1 {
/*import net.minecraft.core.Holder;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.clock.WorldClocks;
*///?}
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The one place for Minecraft APIs that were renamed or reshaped between 1.21.x releases.
 * <p>
 * Feature code calls these helpers instead of the vanilla method, so supporting another Minecraft
 * version means changing this file (and {@code client.compat.*}) — not 100+ call sites spread over
 * the whole mod. The comments note what each helper maps to on older versions.
 */
public final class McCompat {
	private McCompat() {
	}

	// ------------------------------------------------------------------ entity → world / server

	/** World the entity is in. (1.21.9+: {@code getEntityWorld()}; earlier: {@code getWorld()}) */
	public static Level world(Entity entity) {
		return entity.level();
	}

	/** Server world of a player. (1.21.9+: {@code getEntityWorld()}; earlier: {@code getServerWorld()}) */
	public static ServerLevel world(ServerPlayer player) {
		return player.level();
	}

	/** Server the entity lives on, or {@code null} on the client. (earlier: {@code entity.getServer()}) */
	public static MinecraftServer server(Entity entity) {
		return entity.level().getServer();
	}

	/** Server of a player. (earlier: {@code player.getServer()}) */
	public static MinecraftServer server(ServerPlayer player) {
		return player.level().getServer();
	}

	/** Entity position (feet). (1.21.9+: {@code getEntityPos()}; earlier: {@code getPos()}) */
	public static Vec3 pos(Entity entity) {
		return entity.position();
	}

	/** True on the logical client. (1.21.9+: {@code isClient()}; earlier: the {@code isClient} field) */
	public static boolean isClient(Level world) {
		return world.isClientSide();
	}

	/** Forces a movement/velocity resync of the entity (1.21.11+ {@code needsSync}; older versions have only {@code hurtMarked}). */
	public static void markNeedsSync(Entity entity) {
		//? if >=1.21.11
		entity.needsSync = true;
	}

	// ------------------------------------------------------------------ inventory

	/** Selected hotbar slot 0–8. (1.21.5+: {@code getSelectedSlot()}; earlier: the {@code selectedSlot} field) */
	/** ChunkPos x / z (26.1 turned ChunkPos into a record: x() / z()). */
	public static int chunkX(ChunkPos pos) {
		//? if >=26.1 {
		/*return pos.x();
		*///?} else {
		return pos.x;
		//?}
	}

	public static int chunkZ(ChunkPos pos) {
		//? if >=26.1 {
		/*return pos.z();
		*///?} else {
		return pos.z;
		//?}
	}

	public static int selectedSlot(Inventory inventory) {
		return inventory.getSelectedSlot();
	}

	/** Selects hotbar slot 0–8. (1.21.5+: {@code setSelectedSlot()}; earlier: assign {@code selectedSlot}) */
	public static void setSelectedSlot(Inventory inventory, int slot) {
		inventory.setSelectedSlot(slot);
	}

	// ------------------------------------------------------------------ permissions

	/** Operator / game-master check. (1.21.11+: permission sets; earlier: permission level 2) */
	public static boolean isOperator(ServerPlayer player) {
		//? if >=1.21.11 {
		return player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
		//?} else {
		/*return player.hasPermissions(2);
		*///?}
	}

	/** The vanilla permission level 0-4 of any player (client side too, e.g. /vc server). */
	public static int permissionLevel(net.minecraft.world.entity.player.Player player) {
		//? if >=1.21.11 {
		if (player.permissions().hasPermission(Permissions.COMMANDS_OWNER)) return 4;
		if (player.permissions().hasPermission(Permissions.COMMANDS_ADMIN)) return 3;
		if (player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) return 2;
		if (player.permissions().hasPermission(Permissions.COMMANDS_MODERATOR)) return 1;
		return 0;
		//?} else {
		/*for (int level = 4; level > 0; level--) {
			if (player.hasPermissions(level)) return level;
		}
		return 0;
		*///?}
	}

	/** The player's command source with owner (level 4) permissions, for the Quick Console. */
	public static CommandSourceStack ownerSource(ServerPlayer player) {
		//? if >=1.21.11 {
		return player.createCommandSourceStack().withPermission(LevelBasedPermissionSet.OWNER);
		//?} else {
		/*return player.createCommandSourceStack().withPermission(4);
		*///?}
	}

	/** True if the player hosts this (LAN / integrated) server. (1.21.9+: {@code nameAndId()}; earlier: {@code getGameProfile()}) */
	public static boolean isHost(MinecraftServer server, ServerPlayer player) {
		return server.isSingleplayerOwner(player.nameAndId());
	}

	// ------------------------------------------------------------------ game rules

	/**
	 * Boolean game rules used by the Quick Console, by dashboard key: keepInventory, mobGriefing,
	 * daylightCycle, weatherCycle, immediateRespawn, pvp. (1.21.11 replaced GameRules.Key with GameRule.)
	 */
	public static boolean getBoolRule(MinecraftServer server, String key) {
		var rule = boolRule(key);
		if (rule == null) return false;
		//? if >=1.21.11 {
		return Boolean.TRUE.equals(server.overworld().getGameRules().get(rule));
		//?} else {
		/*return server.overworld().getGameRules().getBoolean(rule);
		*///?}
	}

	public static void setBoolRule(MinecraftServer server, String key, boolean value) {
		var rule = boolRule(key);
		if (rule == null) return;
		//? if >=1.21.11 {
		server.overworld().getGameRules().set(rule, value, server);
		//?} else {
		/*server.overworld().getGameRules().getRule(rule).set(value, server);
		*///?}
	}

	//? if >=1.21.11 {
	private static GameRule<Boolean> boolRule(String key) {
		return switch (key) {
			case "keepInventory" -> GameRules.KEEP_INVENTORY;
			case "mobGriefing" -> GameRules.MOB_GRIEFING;
			case "daylightCycle" -> GameRules.ADVANCE_TIME;
			case "weatherCycle" -> GameRules.ADVANCE_WEATHER;
			case "immediateRespawn" -> GameRules.IMMEDIATE_RESPAWN;
			case "pvp" -> GameRules.PVP;
			default -> null;
		};
	}
	//?} else {
	/*private static GameRules.Key<GameRules.BooleanValue> boolRule(String key) {
		return switch (key) {
			case "keepInventory" -> GameRules.RULE_KEEPINVENTORY;
			case "mobGriefing" -> GameRules.RULE_MOBGRIEFING;
			case "daylightCycle" -> GameRules.RULE_DAYLIGHT;
			case "weatherCycle" -> GameRules.RULE_WEATHER_CYCLE;
			case "immediateRespawn" -> GameRules.RULE_DO_IMMEDIATE_RESPAWN;
			case "pvp" -> GameRules.RULE_PVP;
			default -> null;
		};
	}
	*///?}

	// ------------------------------------------------------------------ time & weather (26.1: world clocks / server weather)

	//? if >=26.1 {
	/*private static Holder<WorldClock> overworldClock(Level level) {
		return level.registryAccess().getOrThrow(WorldClocks.OVERWORLD);
	}
	*///?}

	/** Total day time (days * 24000 + time of day) of the overworld clock. (≤1.21.11: {@code level.getDayTime()}) */
	public static long dayTime(Level level) {
		//? if >=26.1 {
		/*return level.clockManager().getTotalTicks(overworldClock(level));
		*///?} else {
		return level.getDayTime();
		//?}
	}

	/** Sets the overworld day time. (≤1.21.11: {@code level.setDayTime(t)}) */
	public static void setDayTime(ServerLevel level, long time) {
		//? if >=26.1 {
		/*level.clockManager().setTotalTicks(overworldClock(level), time);
		*///?} else {
		level.setDayTime(time);
		//?}
	}

	/** Weather: clear/rain durations in ticks. (26.1: weather lives on the server, not the level) */
	public static void setWeather(ServerLevel level, int clearTime, int rainTime, boolean raining, boolean thundering) {
		//? if >=26.1 {
		/*level.getServer().setWeatherParameters(clearTime, rainTime, raining, thundering);
		*///?} else {
		level.setWeatherParameters(clearTime, rainTime, raining, thundering);
		//?}
	}

	// ------------------------------------------------------------------ misc

	/** Chat message ({@code overlay = false}) or action-bar message ({@code overlay = true}). */
	public static void message(Player player, Component message, boolean overlay) {
		//? if >=26.1 {
		/*if (overlay) {
			player.sendOverlayMessage(message);
		} else {
			player.sendSystemMessage(message);
		}
		*///?} else {
		player.displayClientMessage(message, overlay);
		//?}
	}

	/** True if crafting with this item leaves something behind (bucket, bottle, …). (26.1: returns a nullable template) */
	public static boolean hasCraftingRemainder(Item item) {
		//? if >=26.1 {
		/*return item.getCraftingRemainder() != null;
		*///?} else {
		return !item.getCraftingRemainder().isEmpty();
		//?}
	}

	/** Result of a shaped / shapeless crafting recipe as a new stack, EMPTY for other recipes. (26.1: stored as a template) */
	public static ItemStack craftingResult(CraftingRecipe recipe) {
		if (recipe instanceof ShapedRecipe shaped) {
			//? if >=26.1 {
			/*return ((ShapedRecipeAccessor) shaped).void$getResult().create();
			*///?} else {
			return ((ShapedRecipeAccessor) shaped).void$getResult().copy();
			//?}
		}
		if (recipe instanceof ShapelessRecipe shapeless) {
			//? if >=26.1 {
			/*return ((ShapelessRecipeAccessor) shapeless).void$getResult().create();
			*///?} else {
			return ((ShapelessRecipeAccessor) shapeless).void$getResult().copy();
			//?}
		}
		return ItemStack.EMPTY;
	}

	/** Refills a merchant's offers (1.21.10: updateTrades() takes no level). */
	public static void updateTrades(AbstractVillager villager, ServerLevel level) {
		//? if >=1.21.11 {
		((MerchantEntityAccessor) villager).void$invokeFillRecipes(level);
		//?} else {
		/*((MerchantEntityAccessor) villager).void$invokeFillRecipes();
		*///?}
	}
}
