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
import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.player.NoRotate;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** BlockESP: chunk arrivals from the server. NoRotate: Meteor ClientPacketListenerMixin#onHandleMovePlayerHead/Return. */
@Mixin(net.minecraft.client.multiplayer.ClientPacketListener.class)
public abstract class ModuleClientPacketListenerMixin {
	@Inject(method = "handleLevelChunkWithLight", at = @At("TAIL"))
	private void void$onHandleLevelChunkWithLight(ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		if (Modules.get() == null || mc.level == null) return;
		LevelChunk chunk = mc.level.getChunk(packet.getX(), packet.getZ());
		VoidCore.EVENT_BUS.post(new ChunkDataEvent(chunk));
	}

	@Inject(method = "handleMovePlayer", at = @At("HEAD"))
	private void void$noRotateHead(ClientboundPlayerPositionPacket packet, CallbackInfo ci, @Share("noRotateYaw") LocalFloatRef yawRef, @Share("noRotatePitch") LocalFloatRef pitchRef) {
		Minecraft mc = Minecraft.getInstance();
		if (!ModuleHooks.isActive(NoRotate.class) || mc.player == null) return;

		yawRef.set(mc.player.getYRot());
		pitchRef.set(mc.player.getXRot());
	}

	@Inject(method = "handleMovePlayer", at = @At("RETURN"))
	private void void$noRotateReturn(ClientboundPlayerPositionPacket packet, CallbackInfo ci, @Share("noRotateYaw") LocalFloatRef yawRef, @Share("noRotatePitch") LocalFloatRef pitchRef) {
		Minecraft mc = Minecraft.getInstance();
		if (!ModuleHooks.isActive(NoRotate.class) || mc.player == null) return;

		float savedYaw = yawRef.get();
		float savedPitch = pitchRef.get();

		// not noticeable by the player but forces a server update
		mc.player.setYRot(savedYaw + 0.000001f);
		mc.player.setXRot(savedPitch + 0.000001f);
		mc.player.yHeadRot = savedYaw;
		mc.player.yBodyRot = savedYaw;
	}
}
