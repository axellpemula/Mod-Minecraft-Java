/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/CameraMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.NoRender;
import net.minecraft.client.Camera;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// NoRender: liquid overlay (no underwater / lava fog type).
@Mixin(Camera.class)
public abstract class ModuleNoRenderCameraMixin {
	@Inject(method = "getFluidInCamera", at = @At("HEAD"), cancellable = true)
	private void void$noLiquidOverlay(CallbackInfoReturnable<FogType> cir) {
		if (ModuleHooks.noRender(NoRender::noLiquidOverlay)) cir.setReturnValue(FogType.NONE);
	}
}
