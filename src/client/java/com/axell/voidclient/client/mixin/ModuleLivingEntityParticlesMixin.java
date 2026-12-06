/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/LivingEntityMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.NoRender;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** NoRender: eating particles. */
@Mixin(LivingEntity.class)
public abstract class ModuleLivingEntityParticlesMixin {
	@Inject(method = "spawnItemParticles", at = @At("HEAD"), cancellable = true)
	private void void$noEatParticles(ItemStack stack, int count, CallbackInfo ci) {
		if (stack.getComponents().has(DataComponents.FOOD) && ModuleHooks.noRender(NoRender::noEatParticles)) ci.cancel();
	}
}
