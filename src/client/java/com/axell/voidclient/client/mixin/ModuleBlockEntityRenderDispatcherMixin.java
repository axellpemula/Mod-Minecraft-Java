/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/BlockEntityRenderDispatcherMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.render.RenderBlockEntityEvent;
import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** RenderBlockEntityEvent (Xray / WallHack / NoRender block entities). */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class ModuleBlockEntityRenderDispatcherMixin {
	@Inject(method = "submit", at = @At("HEAD"), cancellable = true)
	private <S extends BlockEntityRenderState> void void$onSubmit(S state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, CameraRenderState camera, CallbackInfo ci) {
		if (Modules.get() == null) return;
		if (VoidCore.EVENT_BUS.post(RenderBlockEntityEvent.get(state)).isCancelled()) ci.cancel();
	}
}
