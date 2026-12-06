/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/ClientPacketListenerMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.NoRender;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// NoRender: drop spawn packets of hidden entity types.
@Mixin(ClientPacketListener.class)
public abstract class ModuleNoRenderClientPacketListenerMixin {
	@Inject(method = "handleAddEntity", at = @At("HEAD"), cancellable = true)
	private void void$dropSpawnPacket(ClientboundAddEntityPacket packet, CallbackInfo ci) {
		if (packet == null || packet.getType() == null) return;
		NoRender noRender = ModuleHooks.get(NoRender.class);
		if (noRender != null && noRender.noEntity(packet.getType()) && noRender.getDropSpawnPacket()) ci.cancel();
	}
}
