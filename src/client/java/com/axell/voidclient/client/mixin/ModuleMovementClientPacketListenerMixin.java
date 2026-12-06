/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/ClientPacketListenerMixin.java
 * Only the Velocity explosion hook.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.mixininterface.IClientboundExplodePacket;
import com.axell.voidclient.client.meteor.systems.modules.movement.Velocity;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ModuleMovementClientPacketListenerMixin {
	@Inject(method = "handleExplosion", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V", shift = At.Shift.AFTER))
	private void void$onHandleExplosionVelocity(ClientboundExplodePacket packet, CallbackInfo ci) {
		Velocity velocity = ModuleHooks.get(Velocity.class);
		if (velocity == null || !velocity.explosions.get()) return;

		Vec3 knockback = packet.playerKnockback().orElse(Vec3.ZERO);
		IClientboundExplodePacket explosionPacket = (IClientboundExplodePacket) (Object) packet;
		explosionPacket.void$setVelocityX((float) (knockback.x * velocity.getHorizontal(velocity.explosionsHorizontal)));
		explosionPacket.void$setVelocityY((float) (knockback.y * velocity.getVertical(velocity.explosionsVertical)));
		explosionPacket.void$setVelocityZ((float) (knockback.z * velocity.getHorizontal(velocity.explosionsHorizontal)));
	}
}
