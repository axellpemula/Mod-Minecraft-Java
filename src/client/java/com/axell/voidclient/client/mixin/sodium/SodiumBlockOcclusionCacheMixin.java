/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/sodium/AbstractBlockRenderContextMixin.java
 */

package com.axell.voidclient.client.mixin.sodium;

// Sodium 0.7 (1.21.10): side culling lives in BlockOcclusionCache (Meteor's 1.21.10 SodiumBlockOcclusionCacheMixin).
// Applied through VoidMixinPlugin.
//? if <1.21.11 {
/*import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.Xray;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockOcclusionCache;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BlockOcclusionCache.class, remap = false)
public abstract class SodiumBlockOcclusionCacheMixin {
	@ModifyReturnValue(method = "shouldDrawSide", at = @At("RETURN"))
	private boolean void$xrayDrawSide(boolean original, BlockState state, BlockGetter view, BlockPos pos, Direction facing) {
		Xray xray = ModuleHooks.activeXray();
		return xray != null ? xray.modifyDrawSide(state, view, pos, facing, original) : original;
	}
}
*///?}
