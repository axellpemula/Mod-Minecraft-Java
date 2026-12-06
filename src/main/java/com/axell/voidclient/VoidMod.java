package com.axell.voidclient;

import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.compat.LegacyMigration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.axell.voidclient.command.VoidCommands;
import com.axell.voidclient.feature.AdaptationFeature;
import com.axell.voidclient.feature.HouseBuilderFeature;
import com.axell.voidclient.feature.MerchantFeature;
import com.axell.voidclient.feature.ProtectionHandler;
import com.axell.voidclient.feature.ReturnByDeathFeature;
import com.axell.voidclient.feature.SneakGrowHandler;
import com.axell.voidclient.feature.SystemQuestFeature;
import com.axell.voidclient.feature.TeleportFeature;
import com.axell.voidclient.feature.TimeStopFeature;
import com.axell.voidclient.feature.VeinMinerHandler;
import com.axell.voidclient.feature.VoidBackpackFeature;
import com.axell.voidclient.feature.WeaponDamageFeature;
import com.axell.voidclient.item.VoidItems;
import com.axell.voidclient.network.VoidNetworking;
import com.axell.voidclient.sound.VoidSounds;
import com.axell.voidclient.state.VoidStateManager;
import com.axell.voidclient.state.PlayerProfile;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public class VoidMod implements ModInitializer {
	public static final String MOD_ID = "void_client";
	/** Minecraft version this jar was built for (filled in per version by Stonecutter). */
	public static final String MC_VERSION = /*$ mc_version*/ "1.21.11";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		VoidSounds.register();
		VoidItems.register();
		LegacyMigration.registerItemAliases();
		LegacyMigration.migrateConfigDir();
		VoidNetworking.registerPayloads();
		VoidNetworking.registerServerReceivers();
		VoidCommands.register();

		ProtectionHandler.register();
		ReturnByDeathFeature.register();
		AdaptationFeature.register();
		SystemQuestFeature.register();
		TeleportFeature.register();
		HouseBuilderFeature.register();
		VoidBackpackFeature.register();
		MerchantFeature.register();
		VeinMinerHandler.register();
		SneakGrowHandler.register();
		WeaponDamageFeature.register();

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer player = handler.getPlayer();
			server.execute(() -> {
				PlayerProfile profile = VoidStateManager.getProfile(player);
				profile.autoPilot = false; // Auto Pilot never resumes by itself after (re)joining
				WeaponDamageFeature.syncPlayerInventory(player, VoidStateManager.get(server));
				if (profile.returnByDeath) {
					ReturnByDeathFeature.captureImmediateBaseline(player);
				}
				if (!profile.welcomed) {
					profile.welcomed = true;
					VoidStateManager.save(server);
					McCompat.message(player, Component.translatable("vc.java.hint.join", "H"), false);
				}
				SystemQuestFeature.onPlayerJoin(server, player);
				VoidNetworking.sendCustomBlueprintsSync(player);
				VoidNetworking.sendVoidBackpackSync(player, false, "", true);
				VoidNetworking.sendSyncState(player, "", true);
				TimeStopFeature.syncPlayerOnJoin(server, player);
				AdaptationFeature.syncOnPlayerJoin(server, player);
			});
		});

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			ServerPlayer player = handler.getPlayer();
			TimeStopFeature.onPlayerDisconnect(server, player);
			ReturnByDeathFeature.onPlayerDisconnect(server, player);
			AdaptationFeature.onPlayerDisconnect(player.getUUID());
			SystemQuestFeature.onPlayerDisconnect(server, player.getUUID());
			HouseBuilderFeature.onPlayerDisconnect(player.getUUID());
			VoidBackpackFeature.onPlayerDisconnect(player.getUUID());
		});

		// Flush debounced state writes roughly every 5 seconds (20 ticks * 5).
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			TimeStopFeature.onServerTick(server);
			if (server.getTickCount() % 100 == 0) {
				VoidStateManager.flushPendingSave(server);
			}
		});

		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			TimeStopFeature.onServerStopping(server);
			ReturnByDeathFeature.abortAllActiveSessions(server);
			VoidBackpackFeature.onServerStopping(server);
			VoidStateManager.flushPendingSave(server);
			VoidStateManager.save(server);
			VoidStateManager.clearCache();
			ReturnByDeathFeature.clearAll();
			HouseBuilderFeature.clearAll();
		});

		LOGGER.info("Void Client v2.0.0 initialized for Minecraft " + MC_VERSION);
	}
}
