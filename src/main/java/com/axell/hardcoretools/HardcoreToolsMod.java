package com.axell.hardcoretools;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.axell.hardcoretools.command.HardcoreCommands;
import com.axell.hardcoretools.feature.AdaptationFeature;
import com.axell.hardcoretools.feature.HouseBuilderFeature;
import com.axell.hardcoretools.feature.MerchantFeature;
import com.axell.hardcoretools.feature.ProtectionHandler;
import com.axell.hardcoretools.feature.ReturnByDeathFeature;
import com.axell.hardcoretools.feature.SneakGrowHandler;
import com.axell.hardcoretools.feature.SystemQuestFeature;
import com.axell.hardcoretools.feature.TeleportFeature;
import com.axell.hardcoretools.feature.TimeStopFeature;
import com.axell.hardcoretools.feature.VeinMinerHandler;
import com.axell.hardcoretools.feature.VoidBackpackFeature;
import com.axell.hardcoretools.feature.WeaponDamageFeature;
import com.axell.hardcoretools.item.HardcoreItems;
import com.axell.hardcoretools.network.HardcoreNetworking;
import com.axell.hardcoretools.sound.HardcoreSounds;
import com.axell.hardcoretools.state.HardcoreStateManager;
import com.axell.hardcoretools.state.PlayerProfile;
import com.axell.hardcoretools.worldgen.HardcoreWorldGen;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

public class HardcoreToolsMod implements ModInitializer {
	public static final String MOD_ID = "hardcore_tools";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		HardcoreSounds.register();
		HardcoreItems.register();
		HardcoreNetworking.registerPayloads();
		HardcoreNetworking.registerServerReceivers();
		HardcoreWorldGen.register();
		HardcoreCommands.register();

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
			ServerPlayerEntity player = handler.getPlayer();
			server.execute(() -> {
				PlayerProfile profile = HardcoreStateManager.getProfile(player);
				WeaponDamageFeature.syncPlayerInventory(player, HardcoreStateManager.get(server));
				if (profile.returnByDeath) {
					ReturnByDeathFeature.captureImmediateBaseline(player);
				}
				if (!profile.welcomed) {
					profile.welcomed = true;
					HardcoreStateManager.save(server);
					player.sendMessage(Text.translatable("hc.java.hint.join", "H"), false);
				}
				SystemQuestFeature.onPlayerJoin(server, player);
				HardcoreNetworking.sendCustomBlueprintsSync(player);
				HardcoreNetworking.sendVoidBackpackSync(player, false, "", true);
				HardcoreNetworking.sendSyncState(player, "", true);
				TimeStopFeature.syncPlayerOnJoin(server, player);
				AdaptationFeature.syncOnPlayerJoin(server, player);
			});
		});

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			ServerPlayerEntity player = handler.getPlayer();
			TimeStopFeature.onPlayerDisconnect(server, player);
			ReturnByDeathFeature.onPlayerDisconnect(server, player);
			AdaptationFeature.onPlayerDisconnect(player.getUuid());
			SystemQuestFeature.onPlayerDisconnect(server, player.getUuid());
			HouseBuilderFeature.onPlayerDisconnect(player.getUuid());
			VoidBackpackFeature.onPlayerDisconnect(player.getUuid());
		});

		// Flush debounced state writes roughly every 5 seconds (20 ticks * 5).
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTicks() % 100 == 0) {
				HardcoreStateManager.flushPendingSave(server);
			}
		});

		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			TimeStopFeature.onServerStopping(server);
			ReturnByDeathFeature.abortAllActiveSessions(server);
			VoidBackpackFeature.onServerStopping(server);
			HardcoreStateManager.flushPendingSave(server);
			HardcoreStateManager.save(server);
			HardcoreStateManager.clearCache();
			ReturnByDeathFeature.clearAll();
			HouseBuilderFeature.clearAll();
		});

		LOGGER.info("Void Sovereign v2.0.0 initialized for Minecraft 1.21.11");
	}
}
