/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/MinecraftMixin.java
 * and .../mixin/LocalPlayerMixin.java (OpenScreenEvent, SendMovementPacketsEvent).
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.game.OpenScreenEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class ModuleClientMixin {
	@Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
	private void void$onSetScreen(Screen screen, CallbackInfo ci) {
		if (VoidCore.mc == null) return; // module system not initialised yet (title screen during startup)
		if (VoidCore.EVENT_BUS.post(OpenScreenEvent.get(screen)).isCancelled()) ci.cancel();
	}
}
