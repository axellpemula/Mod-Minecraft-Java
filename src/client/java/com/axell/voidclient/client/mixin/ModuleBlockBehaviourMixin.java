/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/BlockBehaviourMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.world.AmbientOcclusionEvent;
import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.render.NoRender;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Xray: flat ambient occlusion. NoRender: no random texture rotations. */
@Mixin(BlockBehaviour.class)
public abstract class ModuleBlockBehaviourMixin {
	@Inject(method = "getShadeBrightness", at = @At("HEAD"), cancellable = true)
	private void void$onShadeBrightness(BlockState state, BlockGetter level, BlockPos pos, CallbackInfoReturnable<Float> cir) {
		if (Modules.get() == null) return;
		AmbientOcclusionEvent event = VoidCore.EVENT_BUS.post(AmbientOcclusionEvent.get());
		if (event.lightLevel != -1) cir.setReturnValue(event.lightLevel);
	}

	@Inject(method = "getSeed", at = @At("HEAD"), cancellable = true)
	private void void$onSeed(BlockState state, BlockPos pos, CallbackInfoReturnable<Long> cir) {
		if (ModuleHooks.noRender(NoRender::noTextureRotations)) cir.setReturnValue(0L);
	}
}
