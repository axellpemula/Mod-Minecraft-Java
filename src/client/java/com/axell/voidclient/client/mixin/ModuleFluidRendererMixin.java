/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/FluidRendererMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.utils.render.color.Color;
import com.axell.voidclient.client.meteor.systems.modules.world.WorldHooks;
import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.Xray;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if >=26.1 {
/*import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.util.ARGB;
import org.spongepowered.asm.mixin.injection.ModifyArg;
*///?} else {
import net.minecraft.client.renderer.block.LiquidBlockRenderer;
//?}

// Xray / WallHack on the vanilla fluid renderer (1.21.x LiquidBlockRenderer, 26.1 FluidRenderer). Void: the custom
// lava colour of Meteor's Ambience module is not ported (Ambience is not part of Void).
//? if >=26.1 {
/*@Mixin(FluidRenderer.class)
*///?} else {
@Mixin(LiquidBlockRenderer.class)
//?}
public abstract class ModuleFluidRendererMixin {
	@Unique
	private static final ThreadLocal<Integer> VOID$ALPHAS = ThreadLocal.withInitial(() -> -1);

	@Unique
	private static final ThreadLocal<Boolean> VOID$FORCE_SIDES = ThreadLocal.withInitial(() -> false);

	// Ambience: custom lava color
	@Unique
	private static final ThreadLocal<Color> VOID$LAVA = new ThreadLocal<>();

	@Inject(method = "tesselate", at = @At("HEAD"), cancellable = true)
	private void void$xrayTesselate(CallbackInfo ci, @Local(argsOnly = true) BlockPos pos, @Local(argsOnly = true) FluidState fluidState) {
		VOID$LAVA.set(WorldHooks.lavaColor(fluidState));
		int alpha = ModuleHooks.xrayFluidAlpha(fluidState, pos);
		if (alpha == 0) {
			VOID$FORCE_SIDES.set(false);
			ci.cancel();
			return;
		}
		VOID$ALPHAS.set(alpha);
		VOID$FORCE_SIDES.set(ModuleHooks.activeXray() != null);
	}

	//? if >=26.1 {
	/*@WrapOperation(method = "tesselate", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/FluidRenderer;isFaceOccludedByNeighbor(Lnet/minecraft/core/Direction;FLnet/minecraft/world/level/block/state/BlockState;)Z"))
	*///?} else {
	@WrapOperation(method = "tesselate", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/LiquidBlockRenderer;isFaceOccludedByNeighbor(Lnet/minecraft/core/Direction;FLnet/minecraft/world/level/block/state/BlockState;)Z"))
	//?}
	private boolean void$xraySides(Direction direction, float height, BlockState neighborState, Operation<Boolean> original) {
		boolean occluded = original.call(direction, height, neighborState);
		if (!occluded || direction.getAxis().isVertical() || !VOID$FORCE_SIDES.get()) return occluded;
		Xray xray = ModuleHooks.activeXray();
		return xray == null || xray.isBlocked(neighborState.getBlock(), null);
	}

	//? if >=26.1 {
	/*@Inject(method = "vertex", at = @At("HEAD"), cancellable = true)
	private void void$xrayVertex(VertexConsumer builder, float x, float y, float z, int color, float u, float v, int lightCoords, CallbackInfo ci) {
		int alpha = VOID$ALPHAS.get();
		Color lava = VOID$LAVA.get();
		if (lava != null) {
			builder.addVertex(x, y, z).setColor(lava.r, lava.g, lava.b, alpha != -1 ? alpha : lava.a).setUv(u, v).setLight(lightCoords).setNormal(0.0f, 1.0f, 0.0f);
			ci.cancel();
			return;
		}
		if (alpha == -1) return;
		builder.addVertex(x, y, z).setColor(ARGB.red(color), ARGB.green(color), ARGB.blue(color), alpha).setUv(u, v).setLight(lightCoords).setNormal(0.0f, 1.0f, 0.0f);
		ci.cancel();
	}

	@ModifyArg(method = "tesselate", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/FluidRenderer$Output;getBuilder(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayer;)Lcom/mojang/blaze3d/vertex/VertexConsumer;"), index = 0)
	private ChunkSectionLayer void$xrayLayer(ChunkSectionLayer layer) {
		int alpha = VOID$ALPHAS.get();
		return alpha > 0 && alpha < 255 ? ChunkSectionLayer.TRANSLUCENT : layer;
	}
	*///?} else {
	// the translucent layer is picked in ItemBlockRenderTypes on 1.21.x (ModuleItemBlockRenderTypesMixin)
	@Inject(method = "vertex", at = @At("HEAD"), cancellable = true)
	private void void$xrayVertex(VertexConsumer builder, float x, float y, float z, float red, float green, float blue, float u, float v, int light, CallbackInfo ci) {
		int alpha = VOID$ALPHAS.get();
		Color lava = VOID$LAVA.get();
		if (lava != null) {
			builder.addVertex(x, y, z).setColor(lava.r, lava.g, lava.b, alpha != -1 ? alpha : lava.a).setUv(u, v).setLight(light).setNormal(0.0f, 1.0f, 0.0f);
			ci.cancel();
			return;
		}
		if (alpha == -1) return;
		builder.addVertex(x, y, z).setColor((int) (red * 255), (int) (green * 255), (int) (blue * 255), alpha).setUv(u, v).setLight(light).setNormal(0.0f, 1.0f, 0.0f);
		ci.cancel();
	}
	//?}
}
