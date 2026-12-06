/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/sodium/SodiumInnerPartitionBSPNodeMixin.java
 */

package com.axell.voidclient.client.mixin.sodium;

// Sodium 0.8+ (1.21.11 and newer): translucent sorting crashed on degenerate quads produced by see-through Xray blocks.
// Applied through VoidMixinPlugin.
//? if >=1.21.11 {
import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.bsp_tree.InnerPartitionBSPNode", remap = false)
public abstract class SodiumInnerPartitionBSPNodeMixin {
	// the 7-argument overload (the 6-argument one only delegates to it)
	// https://github.com/LlamaLad7/MixinExtras/wiki/Expressions#things-to-watch-out-for ("be careful with == 0")
	@Definition(id = "splitPlaneEdgeDot", local = @Local(type = float.class, name = "splitPlaneEdgeDot"))
	@Expression("splitPlaneEdgeDot == 0.0")
	@Inject(method = "interpolateAttributes(FLorg/joml/Vector3fc;Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexEncoder$Vertex;Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexEncoder$Vertex;Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexEncoder$Vertex;Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexEncoder$Vertex;Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexEncoder$Vertex;)V", at = @At("MIXINEXTRAS:EXPRESSION"), cancellable = true)
	private static void void$skipDegenerate(CallbackInfo ci, @Local(name = "splitPlaneEdgeDot") float splitPlaneEdgeDot) {
		if (splitPlaneEdgeDot == 0.0f) ci.cancel();
	}
}
//?}
