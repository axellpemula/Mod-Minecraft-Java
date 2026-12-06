/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/sodium/SodiumFluidRendererImplDefaultRenderContextMixin.java
 * Ambience (custom lava color) with Sodium. Color format per Sodium build as in Meteor: ABGR before 26.1, ARGB on 26.1.
 */

package com.axell.voidclient.client.mixin.sodium;

import com.axell.voidclient.client.meteor.systems.modules.world.WorldHooks;
import com.axell.voidclient.client.meteor.utils.render.color.Color;
import com.llamalad7.mixinextras.sugar.Local;
import net.caffeinemc.mods.sodium.client.model.color.ColorProvider;
import net.caffeinemc.mods.sodium.client.model.quad.ModelQuadView;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Arrays;

//? if <26.1 {
import net.caffeinemc.mods.sodium.api.util.ColorABGR;
//?}

@Mixin(targets = "net.caffeinemc.mods.sodium.fabric.render.FluidRendererImpl$DefaultRenderContext", remap = false)
public abstract class SodiumFluidRendererImplDefaultRenderContextMixin {
	@Inject(method = "getColorProvider", at = @At("HEAD"), cancellable = true)
	private void void$lavaColorProvider(CallbackInfoReturnable<ColorProvider<FluidState>> cir, @Local(argsOnly = true) Fluid fluid) {
		if (WorldHooks.lavaColor(fluid.defaultFluidState()) != null) cir.setReturnValue(this::void$lavaColors);
	}

	@Unique
	private void void$lavaColors(LevelSlice slice, BlockPos pos, BlockPos.MutableBlockPos scratchPos, FluidState state, ModelQuadView quad, int[] output, boolean smooth) {
		Color c = WorldHooks.lavaColor(state);
		if (c == null) c = Color.WHITE;
		//? if >=26.1 {
		/*Arrays.fill(output, (c.a << 24) | (c.r << 16) | (c.g << 8) | c.b);
		*///?} else {
		Arrays.fill(output, ColorABGR.pack(c.r, c.g, c.b, c.a));
		//?}
	}
}
