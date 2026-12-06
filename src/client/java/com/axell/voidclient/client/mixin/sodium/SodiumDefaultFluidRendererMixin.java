/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/sodium/SodiumDefaultFluidRendererMixin.java
 */

package com.axell.voidclient.client.mixin.sodium;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.Xray;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.DefaultMaterials;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Xray / WallHack with Sodium: fluid alpha, translucent pass and (1.21.11+) fluid sides next to hidden blocks.
@Mixin(value = DefaultFluidRenderer.class, remap = false)
public abstract class SodiumDefaultFluidRendererMixin {
	@Shadow
	@Final
	private int[] quadColors;

	@Unique
	private int void$xrayAlpha = -1;

	@Unique
	private boolean void$forceXrayFluidSides;

	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void void$onRender(CallbackInfo ci, @Local(argsOnly = true) FluidState fluidState, @Local(argsOnly = true, ordinal = 0) BlockPos pos) {
		void$xrayAlpha = ModuleHooks.xrayFluidAlpha(fluidState, pos);
		void$forceXrayFluidSides = ModuleHooks.activeXray() != null;
		if (void$xrayAlpha == 0) {
			void$forceXrayFluidSides = false;
			ci.cancel();
		}
	}

	@Inject(method = "updateQuad", at = @At("TAIL"))
	private void void$onUpdateQuad(CallbackInfo ci) {
		if (void$xrayAlpha == -1) return;
		for (int i = 0; i < 4; i++) {
			quadColors[i] = (quadColors[i] & 0x00FFFFFF) | (void$xrayAlpha << 24);
		}
	}

	@ModifyArg(method = "render", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/DefaultFluidRenderer;writeQuad"), index = 2)
	private Material void$translucentMaterial(Material material) {
		return void$xrayAlpha != -1 ? DefaultMaterials.TRANSLUCENT : material;
	}

	//? if >=1.21.11 {
	@ModifyReturnValue(method = "isFullBlockFluidSideVisible", at = @At("RETURN"))
	private boolean void$fullBlockSideVisible(boolean original, @Local(argsOnly = true) Direction facing, @Local(argsOnly = true) FluidState fluid, @Local(name = "otherState") BlockState otherState) {
		if (original || !void$forceXrayFluidSides || facing.getAxis().isVertical()) return original;
		Xray xray = ModuleHooks.activeXray();
		if (xray == null || !xray.isBlocked(otherState.getBlock(), null)) return false;
		return !otherState.getFluidState().getType().isSame(fluid.getType());
	}

	@ModifyReturnValue(method = "isFluidSideExposed(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;F)Z", at = @At("RETURN"))
	private boolean void$sideExposed(boolean original, BlockState ownBlockState, BlockState neighborBlockState, Direction facing, float height) {
		if (original || !void$forceXrayFluidSides || facing.getAxis().isVertical()) return original;
		Xray xray = ModuleHooks.activeXray();
		if (xray == null || !xray.isBlocked(neighborBlockState.getBlock(), null)) return false;
		return !neighborBlockState.getFluidState().getType().isSame(ownBlockState.getFluidState().getType());
	}

	@Inject(method = "getUpFaceExposureByNeighbors", at = @At("HEAD"), cancellable = true)
	private void void$upFaceExposure(CallbackInfoReturnable<Integer> cir) {
		if (void$forceXrayFluidSides) cir.setReturnValue(3);
	}
	//?}
}
