/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/FishingHookMixin.java
 * Velocity "fishing".
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.movement.Velocity;
import com.axell.voidclient.compat.McCompat;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

@Mixin(FishingHook.class)
public abstract class ModuleFishingHookMixin {
	@WrapOperation(method = "handleEntityEvent", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/projectile/FishingHook;pullEntity(Lnet/minecraft/world/entity/Entity;)V"))
	private void void$preventFishingRodPull(FishingHook instance, Entity entity, Operation<Void> original) {
		// Void: Meteor can call the original twice here; pull at most once
		if (McCompat.isClient(instance.level()) && mc != null && entity == mc.player) {
			Velocity velocity = ModuleHooks.get(Velocity.class);
			if (velocity != null && velocity.isActive() && velocity.fishing.get()) return;
		}
		original.call(instance, entity);
	}
}
