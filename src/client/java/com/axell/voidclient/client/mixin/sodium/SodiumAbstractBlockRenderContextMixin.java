/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/sodium/AbstractBlockRenderContextMixin.java
 */

package com.axell.voidclient.client.mixin.sodium;

// Sodium 0.8+ (1.21.11 and newer); 1.21.10 uses SodiumBlockOcclusionCacheMixin. Applied through VoidMixinPlugin.
//? if >=1.21.11 {
import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.Xray;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.caffeinemc.mods.sodium.client.render.model.AbstractBlockRenderContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AbstractBlockRenderContext.class, remap = false)
public abstract class SodiumAbstractBlockRenderContextMixin {
	@Shadow
	protected BlockState state;

	@Shadow
	protected BlockAndTintGetter level;

	@Shadow
	protected BlockPos pos;

	// runs before More Culling's inject to force-render whitelisted Xray blocks
	@Inject(method = "shouldDrawSide", at = @At("HEAD"), cancellable = true)
	private void void$forceXrayFace(Direction facing, CallbackInfoReturnable<Boolean> cir) {
		Xray xray = ModuleHooks.activeXray();
		if (xray != null && !xray.isBlocked(state.getBlock(), null)) cir.setReturnValue(true);
	}

	@ModifyReturnValue(method = "shouldDrawSide", at = @At("RETURN"))
	private boolean void$xrayDrawSide(boolean original, Direction facing) {
		Xray xray = ModuleHooks.activeXray();
		return xray != null ? xray.modifyDrawSide(state, level, pos, facing, original) : original;
	}
}
//?}
