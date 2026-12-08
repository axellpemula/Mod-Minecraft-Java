/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/ScreenEffectRendererMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.NoRender;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** NoRender: fire, liquid and in-wall overlays. */
@Mixin(ScreenEffectRenderer.class)
public abstract class ModuleScreenEffectRendererMixin {
	@Inject(method = "renderFire", at = @At("HEAD"), cancellable = true)
	private static void void$noFireOverlay(CallbackInfo ci) {
		if (ModuleHooks.noRender(NoRender::noFireOverlay)) ci.cancel();
	}

	@Inject(method = "renderWater", at = @At("HEAD"), cancellable = true)
	private static void void$noLiquidOverlay(CallbackInfo ci) {
		if (ModuleHooks.noRender(NoRender::noLiquidOverlay)) ci.cancel();
	}

	@Inject(method = "renderTex", at = @At("HEAD"), cancellable = true)
	private static void void$noInWallOverlay(CallbackInfo ci) {
		if (ModuleHooks.noRender(NoRender::noInWallOverlay)) ci.cancel();
	}
}
