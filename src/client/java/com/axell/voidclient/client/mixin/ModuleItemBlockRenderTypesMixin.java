/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/ModelBlockRendererMixin.java
 */

package com.axell.voidclient.client.mixin;

// 1.21.x only (Meteor's 1.21.11 BlockRenderLayersMixin); 26.1 picks the layer per quad in ModuleModelBlockRendererMixin.
// Applied through VoidMixinPlugin.
//? if <26.1 {
import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemBlockRenderTypes.class)
public abstract class ModuleItemBlockRenderTypesMixin {
	@Inject(method = "getChunkRenderType", at = @At("HEAD"), cancellable = true)
	private static void void$xrayBlockLayer(BlockState state, CallbackInfoReturnable<ChunkSectionLayer> cir) {
		int alpha = ModuleHooks.xrayAlpha(state, null);
		if (alpha > 0 && alpha < 255) cir.setReturnValue(ChunkSectionLayer.TRANSLUCENT);
	}

	@Inject(method = "getRenderLayer", at = @At("HEAD"), cancellable = true)
	private static void void$xrayFluidLayer(FluidState state, CallbackInfoReturnable<ChunkSectionLayer> cir) {
		int alpha = ModuleHooks.xrayFluidAlpha(state, null);
		if (alpha > 0 && alpha < 255) cir.setReturnValue(ChunkSectionLayer.TRANSLUCENT);
	}
}
//?}
