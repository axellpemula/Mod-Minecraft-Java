/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/MinecraftMixin.java
 * Inventory Tweaks frame input: keybinds are handled from RenderSystem#flipFrame instead of the tick.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.misc.MiscHooks;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class ModuleMiscMinecraftMixin {
	@Shadow
	protected abstract void continueAttack(boolean down);

	@Unique
	private boolean void$isBreaking = false;

	@WrapWithCondition(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;handleKeybinds()V"))
	private boolean void$wrapHandleInputEvents(Minecraft instance) {
		return !MiscHooks.frameInput();
	}

	@WrapWithCondition(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;continueAttack(Z)V"))
	private boolean void$wrapHandleBlockBreaking(Minecraft instance, boolean down) {
		void$isBreaking = down;
		return !MiscHooks.frameInput();
	}

	@Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;handleKeybinds()V", shift = At.Shift.AFTER))
	private void void$afterHandleInputEvents(CallbackInfo ci) {
		if (!MiscHooks.frameInput()) return;
		continueAttack(void$isBreaking);
		void$isBreaking = false;
	}
}
