/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/ClientPacketListenerMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.world.ChunkDataEvent;
import com.axell.voidclient.client.meteor.systems.modules.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** BlockESP: chunk arrivals from the server. */
@Mixin(net.minecraft.client.multiplayer.ClientPacketListener.class)
public abstract class ModuleClientPacketListenerMixin {
	@Inject(method = "handleLevelChunkWithLight", at = @At("TAIL"))
	private void void$onHandleLevelChunkWithLight(ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		if (Modules.get() == null || mc.level == null) return;
		LevelChunk chunk = mc.level.getChunk(packet.getX(), packet.getZ());
		VoidCore.EVENT_BUS.post(new ChunkDataEvent(chunk));
	}
}
