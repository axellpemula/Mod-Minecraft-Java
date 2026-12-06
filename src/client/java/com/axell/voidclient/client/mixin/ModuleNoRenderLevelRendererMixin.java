/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/LevelRendererMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.NoRender;
import com.axell.voidclient.client.meteor.systems.modules.render.BreakIndicators;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if >=26.1 {
/*import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.objectweb.asm.Opcodes;
*///?} else {
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//?}

// NoRender: sky darkening from blindness / darkness, block break overlay (also hidden while BreakIndicators is on).
@Mixin(LevelRenderer.class)
public abstract class ModuleNoRenderLevelRendererMixin {
	//? if >=26.1 {
	/*@ModifyExpressionValue(method = "addSkyPass", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/state/level/CameraEntityRenderState;doesMobEffectBlockSky:Z", opcode = Opcodes.GETFIELD))
	private boolean void$noEffectSky(boolean original) {
		return original && !ModuleHooks.noRender(n -> n.noBlindness() || n.noDarkness());
	}
	*///?} else {
	@Inject(method = "doesMobEffectBlockSky", at = @At("HEAD"), cancellable = true)
	private void void$noEffectSky(CallbackInfoReturnable<Boolean> cir) {
		if (ModuleHooks.noRender(n -> n.noBlindness() || n.noDarkness())) cir.setReturnValue(false);
	}
	//?}

	@Inject(method = "extractBlockDestroyAnimation", at = @At("HEAD"), cancellable = true)
	private void void$noBlockBreakOverlay(CallbackInfo ci) {
		if (ModuleHooks.isActive(BreakIndicators.class) || ModuleHooks.noRender(NoRender::noBlockBreakOverlay)) ci.cancel();
	}
}
