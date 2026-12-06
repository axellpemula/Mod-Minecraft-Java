/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/ScreenMixin.java
 * RunnableClickEvent (Server Spoof accept-pack link) and MeteorClickEvent ("/vc ..." links of the client commands).
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.commands.Commands;
import com.axell.voidclient.client.meteor.utils.misc.text.MeteorClickEvent;
import com.axell.voidclient.client.meteor.utils.misc.text.RunnableClickEvent;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class ModuleMiscScreenMixin {
	@Inject(method = "defaultHandleClickEvent", at = @At(value = "INVOKE", target = "Lorg/slf4j/Logger;error(Ljava/lang/String;Ljava/lang/Object;)V", remap = false), cancellable = true)
	private static void void$onDefaultHandleClickEvent(ClickEvent event, Minecraft minecraft, Screen activeScreen, CallbackInfo ci) {
		if (event instanceof RunnableClickEvent runnableClickEvent) {
			runnableClickEvent.runnable.run();
			ci.cancel();
		} else if (event instanceof MeteorClickEvent clickEvent && clickEvent.value.startsWith(Commands.PREFIX)) {
			try {
				Commands.dispatch(clickEvent.value.substring(Commands.PREFIX.length()));
			} catch (CommandSyntaxException e) {
				VoidCore.LOG.error("Failed to run command", e);
			} finally {
				ci.cancel();
			}
		}
	}
}
