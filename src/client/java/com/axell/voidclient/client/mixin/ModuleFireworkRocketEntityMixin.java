/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/FireworkRocketEntityMixin.java
 * ElytraBoost: its own fireworks never hit anything.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.movement.ElytraBoost;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FireworkRocketEntity.class)
public abstract class ModuleFireworkRocketEntityMixin {
	@Shadow
	private int life;
	@Shadow
	private int lifetime;

	private boolean void$isBoostFirework() {
		ElytraBoost elytraBoost = ModuleHooks.get(ElytraBoost.class);
		return elytraBoost != null && elytraBoost.isFirework((FireworkRocketEntity) (Object) this);
	}

	@Inject(method = "tick", at = @At("TAIL"))
	private void void$onTick(CallbackInfo ci) {
		if (this.life > this.lifetime && void$isBoostFirework()) ((FireworkRocketEntity) (Object) this).discard();
	}

	@Inject(method = "onHitEntity", at = @At("HEAD"), cancellable = true)
	private void void$onHitEntity(EntityHitResult hitResult, CallbackInfo ci) {
		if (void$isBoostFirework()) {
			((FireworkRocketEntity) (Object) this).discard();
			ci.cancel();
		}
	}

	@Inject(method = "onHitBlock", at = @At("HEAD"), cancellable = true)
	private void void$onHitBlock(BlockHitResult hitResult, CallbackInfo ci) {
		if (void$isBoostFirework()) {
			((FireworkRocketEntity) (Object) this).discard();
			ci.cancel();
		}
	}
}
