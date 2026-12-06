/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/indigo/AltModelBlockRendererImplMixin.java
 */

package com.axell.voidclient.client.mixin.indigo;

// Fabric Indigo on 26.1+ (vanilla terrain goes through Indigo whenever Fabric API is installed). Applied through VoidMixinPlugin.
//? if >=26.1 {
/*import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.Xray;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.impl.client.indigo.renderer.render.AltModelBlockRendererImpl;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@SuppressWarnings("UnstableApiUsage")
@Mixin(value = AltModelBlockRendererImpl.class, remap = false)
public abstract class IndigoAltModelBlockRendererImplMixin {
	@Shadow
	private BlockState blockState;

	@Shadow
	private BlockPos pos;

	@Shadow
	private BlockAndTintGetter level;

	@ModifyReturnValue(method = "shouldCullFace", at = @At("RETURN"))
	private boolean void$xrayCullFace(boolean original, Direction direction) {
		if (direction == null) return original;
		Xray xray = ModuleHooks.activeXray();
		return xray != null ? !xray.modifyDrawSide(blockState, level, pos, direction, !original) : original;
	}

	@Inject(method = "transform", at = @At("RETURN"), cancellable = true)
	private void void$xrayTransform(MutableQuadView quad, CallbackInfoReturnable<Boolean> cir) {
		int alpha = ModuleHooks.xrayAlpha(blockState, pos);
		if (alpha == 0) {
			cir.setReturnValue(false);
		} else if (alpha != -1) {
			if (alpha < 255) quad.chunkLayer(ChunkSectionLayer.TRANSLUCENT);
			for (int i = 0; i < 4; i++) quad.color(i, void$rewriteAlpha(quad.color(i), alpha));
		}
	}

	@Unique
	private static int void$rewriteAlpha(int color, int alpha) {
		return ((alpha & 0xFF) << 24) | (color & 0x00FFFFFF);
	}
}
*///?}
