/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/indigo/AltModelBlockRendererImplMixin.java
 */

package com.axell.voidclient.client.mixin.indigo;

// Fabric Indigo on 1.21.x (Meteor's 1.21.11 AbstractTerrainRenderContextMixin). Applied through VoidMixinPlugin.
//? if <26.1 {
import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import net.fabricmc.fabric.impl.client.indigo.renderer.mesh.MutableQuadViewImpl;
import net.fabricmc.fabric.impl.client.indigo.renderer.render.AbstractTerrainRenderContext;
import net.fabricmc.fabric.impl.client.indigo.renderer.render.BlockRenderInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SuppressWarnings("UnstableApiUsage")
@Mixin(value = AbstractTerrainRenderContext.class, remap = false)
public abstract class IndigoAbstractTerrainRenderContextMixin {
	@Shadow
	@Final
	protected BlockRenderInfo blockInfo;

	// the inner bufferQuad(quad, VertexConsumer) call; matched by name because VertexConsumer is obfuscated at runtime
	@Inject(method = "bufferQuad(Lnet/fabricmc/fabric/impl/client/indigo/renderer/mesh/MutableQuadViewImpl;)V", at = @At(value = "INVOKE", target = "Lnet/fabricmc/fabric/impl/client/indigo/renderer/render/AbstractTerrainRenderContext;bufferQuad"), cancellable = true)
	private void void$xrayBufferQuad(MutableQuadViewImpl quad, CallbackInfo ci) {
		int alpha = ModuleHooks.xrayAlpha(blockInfo.blockState, blockInfo.blockPos);
		if (alpha == 0) {
			ci.cancel();
		} else if (alpha != -1) {
			for (int i = 0; i < 4; i++) quad.color(i, void$rewriteAlpha(quad.color(i), alpha));
		}
	}

	@Unique
	private static int void$rewriteAlpha(int color, int alpha) {
		return ((alpha & 0xFF) << 24) | (color & 0x00FFFFFF);
	}
}
//?}
