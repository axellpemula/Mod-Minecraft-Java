/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/EntityRendererMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.NoRender;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// NoRender: nametags, hidden entity types, falling blocks and dead entities (shadow / name of dying mobs).
@Mixin(EntityRenderer.class)
public abstract class ModuleNoRenderEntityRendererMixin {
	@Inject(method = "getNameTag", at = @At("HEAD"), cancellable = true)
	private void void$noNametags(CallbackInfoReturnable<Component> cir) {
		if (ModuleHooks.noRender(NoRender::noNametags)) cir.setReturnValue(null);
	}

	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void void$noEntity(CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) Entity entity) {
		NoRender noRender = ModuleHooks.get(NoRender.class);
		if (noRender == null) return;
		if (noRender.noEntity(entity) || (noRender.noFallingBlocks() && entity instanceof FallingBlockEntity)) cir.setReturnValue(false);
	}

	@Inject(method = "finalizeRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;)V", at = @At("HEAD"), cancellable = true)
	private void void$noDeadEntities(Entity entity, EntityRenderState state, CallbackInfo ci) {
		if (entity instanceof LivingEntity && state instanceof LivingEntityRenderState living && living.deathTime > 0
			&& ModuleHooks.noRender(NoRender::noDeadEntities)) ci.cancel();
	}
}
