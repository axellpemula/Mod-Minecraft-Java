/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/LivingEntityMixin.java
 * Only the movement hooks (F4).
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.entity.player.CanWalkOnFluidEvent;
import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.movement.HighJump;
import com.axell.voidclient.client.meteor.systems.modules.movement.Sprint;
import com.axell.voidclient.client.meteor.systems.modules.movement.elytrafly.ElytraFlightModes;
import com.axell.voidclient.client.meteor.systems.modules.movement.elytrafly.ElytraFly;
import com.axell.voidclient.client.meteor.systems.modules.movement.elytrafly.modes.Bounce;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

@Mixin(LivingEntity.class)
public abstract class ModuleMovementLivingEntityMixin {
	@Unique
	private boolean void$previousElytra = false;

	private boolean void$livingIsPlayer() {
		return mc != null && (Object) this == mc.player;
	}

	@ModifyReturnValue(method = "canStandOnFluid", at = @At("RETURN"))
	private boolean void$onCanWalkOnFluid(boolean original, FluidState fluid) {
		if (!void$livingIsPlayer() || VoidCore.EVENT_BUS == null) return original;

		CanWalkOnFluidEvent event = VoidCore.EVENT_BUS.post(CanWalkOnFluidEvent.get(fluid));
		return event.walkOnFluid;
	}

	@ModifyReturnValue(method = "isFallFlying", at = @At("RETURN"))
	private boolean void$isGlidingHook(boolean original) {
		if (!void$livingIsPlayer()) return original;

		ElytraFly elytraFly = ModuleHooks.get(ElytraFly.class);
		return (elytraFly != null && elytraFly.canPacketEfly()) || original;
	}

	@Inject(method = "isFallFlying", at = @At("TAIL"), cancellable = true)
	private void void$recastOnLand(CallbackInfoReturnable<Boolean> cir) {
		if (!void$livingIsPlayer()) return;

		boolean elytra = cir.getReturnValue();
		ElytraFly elytraFly = ModuleHooks.get(ElytraFly.class);
		if (void$previousElytra && !elytra && elytraFly != null && elytraFly.isActive() && elytraFly.flightMode.get() == ElytraFlightModes.Bounce) {
			cir.setReturnValue(Bounce.recastElytra(mc.player));
		}
		void$previousElytra = elytra;
	}

	@ModifyExpressionValue(method = "jumpFromGround", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getYRot()F"))
	private float void$modifyGetYaw(float original) {
		if (!void$livingIsPlayer()) return original;
		Sprint sprint = ModuleHooks.get(Sprint.class);
		if (sprint == null || !sprint.rageSprint()) return original;

		float forward = Math.signum(mc.player.zza);
		float strafe = 90 * Math.signum(mc.player.xxa);
		if (forward != 0) strafe *= (forward * 0.5f);

		original -= strafe;
		if (forward < 0) original -= 180;

		return original;
	}

	@ModifyConstant(method = "jumpFromGround", constant = @Constant(floatValue = 1.0E-5F))
	private float void$modifyJumpConstant(float original) {
		if (!void$livingIsPlayer()) return original;
		if (!ModuleHooks.isActive(HighJump.class)) return original;
		return -1;
	}

	@ModifyExpressionValue(method = "jumpFromGround", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isSprinting()Z"))
	private boolean void$modifyIsSprinting(boolean original) {
		if (!void$livingIsPlayer()) return original;
		Sprint sprint = ModuleHooks.get(Sprint.class);
		if (sprint == null || !sprint.rageSprint()) return original;

		// only add the extra velocity if you're actually moving, otherwise you'll jump in place and move forward
		return original && (Math.abs(mc.player.zza) > 1.0E-5F || Math.abs(mc.player.xxa) > 1.0E-5F);
	}
}
