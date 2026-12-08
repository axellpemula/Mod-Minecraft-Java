/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/BiomeColorsMixin.java
 * Ambience (custom water / foliage / grass color).
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.world.WorldHooks;
import net.minecraft.client.renderer.BiomeColors;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BiomeColors.class)
public abstract class ModuleAmbienceBiomeColorsMixin {
	@Inject(method = "getAverageWaterColor", at = @At("HEAD"), cancellable = true)
	private static void void$waterColor(CallbackInfoReturnable<Integer> cir) {
		int color = WorldHooks.ambienceColor(Integer.MIN_VALUE, a -> a.customWaterColor, a -> a.waterColor);
		if (color != Integer.MIN_VALUE) cir.setReturnValue(color);
	}

	@Inject(method = "getAverageFoliageColor", at = @At("HEAD"), cancellable = true)
	private static void void$foliageColor(CallbackInfoReturnable<Integer> cir) {
		int color = WorldHooks.ambienceColor(Integer.MIN_VALUE, a -> a.customFoliageColor, a -> a.foliageColor);
		if (color != Integer.MIN_VALUE) cir.setReturnValue(color);
	}

	@Inject(method = "getAverageGrassColor", at = @At("HEAD"), cancellable = true)
	private static void void$grassColor(CallbackInfoReturnable<Integer> cir) {
		int color = WorldHooks.ambienceColor(Integer.MIN_VALUE, a -> a.customGrassColor, a -> a.grassColor);
		if (color != Integer.MIN_VALUE) cir.setReturnValue(color);
	}
}
