/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/LocalPlayerMixin.java
 * Only sendPosition (Rotations); Meteor's vehicle variant targets 26.3's sendChanges and is not ported yet.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.entity.player.SendMovementPacketsEvent;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public abstract class ModuleLocalPlayerMixin {
	@Inject(method = "sendPosition", at = @At("HEAD"))
	private void void$onSendPositionHead(CallbackInfo ci) {
		VoidCore.EVENT_BUS.post(SendMovementPacketsEvent.Pre.get());
	}

	@Inject(method = "sendPosition", at = @At("TAIL"))
	private void void$onSendPositionTail(CallbackInfo ci) {
		VoidCore.EVENT_BUS.post(SendMovementPacketsEvent.Post.get());
	}
}
