/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/PlayerMixin.java
 * Only the movement hooks (F4).
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.entity.player.ClipAtLedgeEvent;
import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.movement.Flight;
import com.axell.voidclient.client.meteor.systems.modules.movement.NoSlow;
import com.axell.voidclient.client.meteor.systems.modules.movement.Sprint;
import com.axell.voidclient.compat.McCompat;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class ModuleMovementPlayerMixin extends LivingEntity {
	protected ModuleMovementPlayerMixin(EntityType<? extends LivingEntity> type, Level level) {
		super(type, level);
	}

	@Shadow
	public abstract Abilities getAbilities();

	@Inject(method = "isStayingOnGroundSurface", at = @At("HEAD"), cancellable = true)
	private void void$clipAtLedge(CallbackInfoReturnable<Boolean> cir) {
		if (!McCompat.isClient(level()) || VoidCore.EVENT_BUS == null) return;

		ClipAtLedgeEvent event = VoidCore.EVENT_BUS.post(ClipAtLedgeEvent.get());
		if (event.isSet()) cir.setReturnValue(event.isClip());
	}

	@ModifyReturnValue(method = "getSpeed", at = @At("RETURN"))
	private float void$onGetSpeed(float original) {
		if (!McCompat.isClient(level())) return original;
		NoSlow noSlow = ModuleHooks.get(NoSlow.class);
		if (noSlow == null || !noSlow.slowness()) return original;

		float walkSpeed = getAbilities().getWalkingSpeed();

		if (original < walkSpeed) {
			if (isSprinting()) return (float) (walkSpeed * 1.30000001192092896);
			else return walkSpeed;
		}

		return original;
	}

	@Inject(method = "getFlyingSpeed", at = @At("HEAD"), cancellable = true)
	private void void$onGetFlyingSpeed(CallbackInfoReturnable<Float> cir) {
		if (!McCompat.isClient(level())) return;
		Flight flight = ModuleHooks.get(Flight.class);
		if (flight == null) return;

		float speed = flight.getFlyingSpeed();
		if (speed != -1) cir.setReturnValue(speed);
	}

	// Sprint "keep sprint": 1.21.11 split the attack knockback into causeExtraKnockback
	//? if >=1.21.11 {
	@WrapWithCondition(method = "causeExtraKnockback", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
	//?} else {
	/*@WrapWithCondition(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
	*///?}
	private boolean void$keepSprintDeltaMovement(Player instance, Vec3 vec3d) {
		Sprint sprint = ModuleHooks.get(Sprint.class);
		return sprint == null || sprint.stopSprinting();
	}

	//? if >=1.21.11 {
	@WrapWithCondition(method = "causeExtraKnockback", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;setSprinting(Z)V"))
	//?} else {
	/*@WrapWithCondition(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;setSprinting(Z)V"))
	*///?}
	private boolean void$keepSprintSetSprinting(Player instance, boolean b) {
		Sprint sprint = ModuleHooks.get(Sprint.class);
		return sprint == null || sprint.stopSprinting();
	}
}
