package com.axell.voidclient.compat;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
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

	// ------------------------------------------------------------------ inventory

	/** Selected hotbar slot 0–8. (1.21.5+: {@code getSelectedSlot()}; earlier: the {@code selectedSlot} field) */
	public static int selectedSlot(Inventory inventory) {
		return inventory.getSelectedSlot();
	}

	/** Selects hotbar slot 0–8. (1.21.5+: {@code setSelectedSlot()}; earlier: assign {@code selectedSlot}) */
	public static void setSelectedSlot(Inventory inventory, int slot) {
		inventory.setSelectedSlot(slot);
	}

	// ------------------------------------------------------------------ permissions

	/** Operator / game-master check. (1.21.11+: permission sets; earlier: {@code hasPermissionLevel(2)}) */
	public static boolean isOperator(ServerPlayer player) {
		return player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	/** True if the player hosts this (LAN / integrated) server. (1.21.9+: {@code getPlayerConfigEntry()}; earlier: {@code getGameProfile()}) */
	public static boolean isHost(MinecraftServer server, ServerPlayer player) {
		return server.isSingleplayerOwner(player.nameAndId());
	}
}
