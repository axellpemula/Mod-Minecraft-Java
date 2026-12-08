/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/WorldBorderMixin.java
 * Collisions (ignore border).
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.world.WorldHooks;
import net.minecraft.world.level.border.WorldBorder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldBorder.class)
public abstract class ModuleWorldBorderMixin {
	@Inject(method = "isInsideCloseToBorder", at = @At("HEAD"), cancellable = true)
	private void void$canCollide(CallbackInfoReturnable<Boolean> cir) {
		if (WorldHooks.ignoreBorder()) cir.setReturnValue(false);
	}

	@Inject(method = "isWithinBounds(Lnet/minecraft/core/BlockPos;)Z", at = @At("HEAD"), cancellable = true)
	private void void$contains(CallbackInfoReturnable<Boolean> cir) {
		if (WorldHooks.ignoreBorder()) cir.setReturnValue(true);
	}
}
