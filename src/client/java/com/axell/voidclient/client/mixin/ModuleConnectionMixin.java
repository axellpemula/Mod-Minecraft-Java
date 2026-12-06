/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/ConnectionMixin.java
 * Packet events, HighwayBuilder stats and Anti Packet Kick (exceptionCaught); Meteor's proxy hook is not ported.
 */

package com.axell.voidclient.client.mixin;

import net.minecraft.network.chat.Component;
import com.axell.voidclient.client.meteor.systems.modules.world.WorldHooks;
import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.packets.PacketEvent;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.timeout.TimeoutException;
import net.minecraft.network.Connection;
//? if >=26.1 {
/*import net.minecraft.network.SkipPacketEncoderException;
*///?} else {
import net.minecraft.network.SkipPacketException;
//?}
import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.misc.AntiPacketKick;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Iterator;

@Mixin(Connection.class)
public abstract class ModuleConnectionMixin {
	// Highway Builder: statistics in the disconnect screen
	@Inject(method = "disconnect(Lnet/minecraft/network/chat/Component;)V", at = @At("HEAD"))
	private void void$hbStats(Component reason, CallbackInfo ci) {
		WorldHooks.appendStats(reason);
	}

	@Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/network/Connection;genericsFtw(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;)V", shift = At.Shift.BEFORE), cancellable = true)
	private void void$onHandlePacket(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
		if (packet instanceof ClientboundBundlePacket bundle) {
			for (Iterator<Packet<? super ClientGamePacketListener>> it = bundle.subPackets().iterator(); it.hasNext(); ) {
				if (VoidCore.EVENT_BUS.post(new PacketEvent.Receive(it.next(), (Connection) (Object) this)).isCancelled())
					it.remove();
			}
		} else if (VoidCore.EVENT_BUS.post(new PacketEvent.Receive(packet, (Connection) (Object) this)).isCancelled())
			ci.cancel();
	}

	@Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V", at = @At("HEAD"), cancellable = true)
	private void void$onSendPacketHead(Packet<?> packet, ChannelFutureListener listener, CallbackInfo ci) {
		if (VoidCore.EVENT_BUS.post(new PacketEvent.Send(packet, (Connection) (Object) this)).isCancelled()) {
			ci.cancel();
		}
	}

	@Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V", at = @At("TAIL"))
	private void void$onSendPacketTail(Packet<?> packet, ChannelFutureListener listener, CallbackInfo ci) {
		VoidCore.EVENT_BUS.post(new PacketEvent.Sent(packet, (Connection) (Object) this));
	}

	@Inject(method = "exceptionCaught", at = @At("HEAD"), cancellable = true)
	private void void$exceptionCaught(ChannelHandlerContext ctx, Throwable cause, CallbackInfo ci) {
		AntiPacketKick apk = ModuleHooks.get(AntiPacketKick.class);
		//? if >=26.1 {
		/*boolean skip = cause instanceof SkipPacketEncoderException;
		*///?} else {
		boolean skip = cause instanceof SkipPacketException;
		//?}
		if (apk != null && !(cause instanceof TimeoutException) && !skip && apk.catchExceptions()) {
			if (apk.logExceptions.get()) apk.warning("Caught exception: %s", cause);
			ci.cancel();
		}
	}
}
