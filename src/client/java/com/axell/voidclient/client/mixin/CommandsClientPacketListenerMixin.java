/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.commands.Commands;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundCommandsPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The client commands under /vc (Meteor's commands): runs them locally and shows them in the chat suggestions. */
@Mixin(ClientPacketListener.class)
public abstract class CommandsClientPacketListenerMixin {
	@Inject(method = "sendCommand", at = @At("HEAD"), cancellable = true)
	private void void$onSendCommand(String command, CallbackInfo ci) {
		if (Commands.handle(command)) ci.cancel();
	}

	// Chat links (ClickEvent.RunCommand) skip sendCommand and send the packet directly
	@Inject(method = "sendUnattendedCommand", at = @At("HEAD"), cancellable = true)
	private void void$onSendUnattendedCommand(String command, Screen screen, CallbackInfo ci) {
		if (Commands.handleUnattended(command)) ci.cancel();
	}

	@Inject(method = "handleCommands", at = @At("TAIL"))
	private void void$onHandleCommands(ClientboundCommandsPacket packet, CallbackInfo ci) {
		Commands.attach(((ClientPacketListener) (Object) this).getCommands());
	}
}
