/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/sodium/SodiumBlockRendererMixin.java
 */

package com.axell.voidclient.client.mixin.sodium;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.llamalad7.mixinextras.sugar.Local;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.DefaultMaterials;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material;
//? if >=1.21.11 {
import net.caffeinemc.mods.sodium.client.render.model.MutableQuadViewImpl;
//?} else {
/*import net.caffeinemc.mods.sodium.client.render.frapi.mesh.MutableQuadViewImpl;
*///?}
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Xray / WallHack with Sodium: hidden blocks are skipped, see-through blocks get their alpha and the translucent pass.
@Mixin(value = BlockRenderer.class, remap = false)
public abstract class SodiumBlockRendererMixin {
	@Unique
	private int void$xrayAlpha = -1;

	@Inject(method = "renderModel", at = @At("HEAD"), cancellable = true)
	private void void$onRenderModel(CallbackInfo ci, @Local(argsOnly = true) BlockState state, @Local(argsOnly = true, ordinal = 0) BlockPos pos) {
		void$xrayAlpha = ModuleHooks.xrayAlpha(state, pos);
		if (void$xrayAlpha == 0) ci.cancel();
	}

	@Inject(method = "bufferQuad", at = @At("HEAD"))
	private void void$onBufferQuad(MutableQuadViewImpl quad, float[] brightnesses, Material material, CallbackInfo ci) {
		if (void$xrayAlpha == -1) return;
		for (int i = 0; i < 4; i++) {
			//? if >=1.21.11 {
			int color = quad.baseColor(i);
			quad.setColor(i, ((void$xrayAlpha & 0xFF) << 24) | (color & 0x00FFFFFF));
			//?} else {
			/*int color = quad.color(i);
			quad.color(i, ((void$xrayAlpha & 0xFF) << 24) | (color & 0x00FFFFFF));
			*///?}
		}
	}

	@ModifyArg(method = "processQuad", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer;bufferQuad"), index = 2)
	private Material void$translucentMaterial(Material material) {
		return void$xrayAlpha != -1 ? DefaultMaterials.TRANSLUCENT : material;
	}
}
