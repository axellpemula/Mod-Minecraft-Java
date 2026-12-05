package com.axell.voidclient.compat;

import net.minecraft.command.DefaultPermissions;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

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
	public static World world(Entity entity) {
		return entity.getEntityWorld();
	}

	/** Server world of a player. (1.21.9+: {@code getEntityWorld()}; earlier: {@code getServerWorld()}) */
	public static ServerWorld world(ServerPlayerEntity player) {
		return player.getEntityWorld();
	}

	/** Server the entity lives on, or {@code null} on the client. (earlier: {@code entity.getServer()}) */
	public static MinecraftServer server(Entity entity) {
		return entity.getEntityWorld().getServer();
	}

	/** Server of a player. (earlier: {@code player.getServer()}) */
	public static MinecraftServer server(ServerPlayerEntity player) {
		return player.getEntityWorld().getServer();
	}

	/** Entity position (feet). (1.21.9+: {@code getEntityPos()}; earlier: {@code getPos()}) */
	public static Vec3d pos(Entity entity) {
		return entity.getEntityPos();
	}

	/** True on the logical client. (1.21.9+: {@code isClient()}; earlier: the {@code isClient} field) */
	public static boolean isClient(World world) {
		return world.isClient();
	}

	// ------------------------------------------------------------------ inventory

	/** Selected hotbar slot 0–8. (1.21.5+: {@code getSelectedSlot()}; earlier: the {@code selectedSlot} field) */
	public static int selectedSlot(PlayerInventory inventory) {
		return inventory.getSelectedSlot();
	}

	/** Selects hotbar slot 0–8. (1.21.5+: {@code setSelectedSlot()}; earlier: assign {@code selectedSlot}) */
	public static void setSelectedSlot(PlayerInventory inventory, int slot) {
		inventory.setSelectedSlot(slot);
	}

	// ------------------------------------------------------------------ permissions

	/** Operator / game-master check. (1.21.11+: permission sets; earlier: {@code hasPermissionLevel(2)}) */
	public static boolean isOperator(ServerPlayerEntity player) {
		return player.getPermissions().hasPermission(DefaultPermissions.GAMEMASTERS);
	}

	/** True if the player hosts this (LAN / integrated) server. (1.21.9+: {@code getPlayerConfigEntry()}; earlier: {@code getGameProfile()}) */
	public static boolean isHost(MinecraftServer server, ServerPlayerEntity player) {
		return server.isHost(player.getPlayerConfigEntry());
	}
}
