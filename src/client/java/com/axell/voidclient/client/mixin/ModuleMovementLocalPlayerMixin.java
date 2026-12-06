/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/LocalPlayerMixin.java
 * Only the movement hooks (F4).
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.movement.EntityControl;
import com.axell.voidclient.client.meteor.systems.modules.movement.Flight;
import com.axell.voidclient.client.meteor.systems.modules.movement.NoSlow;
import com.axell.voidclient.client.meteor.systems.modules.movement.Scaffold;
import com.axell.voidclient.client.meteor.systems.modules.movement.Sneak;
import com.axell.voidclient.client.meteor.systems.modules.movement.Sprint;
import com.axell.voidclient.client.meteor.systems.modules.movement.Velocity;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.PlayerRideableJumping;
import net.minecraft.world.entity.player.Input;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
public abstract class ModuleMovementLocalPlayerMixin extends AbstractClientPlayer {
	public ModuleMovementLocalPlayerMixin(ClientLevel level, GameProfile profile) {
		super(level, profile);
	}

	@ModifyExpressionValue(method = "modifyInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z"))
	private boolean void$redirectUsingItem(boolean isUsingItem) {
		NoSlow noSlow = ModuleHooks.get(NoSlow.class);
		if (noSlow != null && noSlow.items()) return false;
		return isUsingItem;
	}

	@Inject(method = "isShiftKeyDown", at = @At("HEAD"), cancellable = true)
	private void void$onIsShiftKeyDown(CallbackInfoReturnable<Boolean> cir) {
		Scaffold scaffold = ModuleHooks.get(Scaffold.class);
		if (scaffold != null && scaffold.scaffolding()) cir.setReturnValue(false);
		Flight flight = ModuleHooks.get(Flight.class);
		if (flight != null && flight.noSneak()) cir.setReturnValue(false);
	}

	@Inject(method = "isMovingSlowly", at = @At("HEAD"), cancellable = true)
	private void void$onIsMovingSlowly(CallbackInfoReturnable<Boolean> cir) {
		NoSlow noSlow = ModuleHooks.get(NoSlow.class);
		if (noSlow != null && noSlow.sneaking()) cir.setReturnValue(isVisuallyCrawling());
	}

	@Inject(method = "moveTowardsClosestSpace", at = @At("HEAD"), cancellable = true)
	private void void$onMoveTowardsClosestSpace(double x, double z, CallbackInfo ci) {
		Velocity velocity = ModuleHooks.get(Velocity.class);
		if (velocity != null && velocity.isActive() && velocity.blocks.get()) ci.cancel();
	}

	@ModifyExpressionValue(method = "tick", at = @At(value = "FIELD", target = "Lnet/minecraft/client/player/ClientInput;keyPresses:Lnet/minecraft/world/entity/player/Input;", opcode = Opcodes.GETFIELD))
	private Input void$isSneaking(Input original) {
		Sneak sneak = ModuleHooks.get(Sneak.class);
		NoSlow noSlow = ModuleHooks.get(NoSlow.class);
		if ((sneak != null && sneak.doPacket()) || (noSlow != null && noSlow.airStrict())) {
			return new Input(
				original.forward(),
				original.backward(),
				original.left(),
				original.right(),
				original.jump(),
				true,
				original.sprint()
			);
		}
		return original;
	}

	@ModifyReturnValue(method = "getJumpRidingScale", at = @At("RETURN"))
	private float void$modifyJumpRidingScale(float original) {
		EntityControl entityControl = ModuleHooks.get(EntityControl.class);
		if (entityControl != null && entityControl.maxJump()) return 1f;
		return original;
	}

	@Inject(method = "jumpableVehicle", at = @At("RETURN"), cancellable = true)
	private void void$changeJumpableVehicle(CallbackInfoReturnable<PlayerRideableJumping> cir) {
		EntityControl entityControl = ModuleHooks.get(EntityControl.class);
		if (entityControl != null && entityControl.cancelJump()) cir.setReturnValue(null);
	}

	@ModifyExpressionValue(method = "canStartSprinting", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/ClientInput;hasForwardImpulse()Z"))
	private boolean void$modifyIsWalking(boolean original) {
		Sprint sprint = ModuleHooks.get(Sprint.class);
		if (sprint == null || !sprint.rageSprint()) return original;

		float forwards = Math.abs(zza);
		float sideways = Math.abs(xxa);

		return (isUnderWater() ? (forwards > 1.0E-5F || sideways > 1.0E-5F) : (forwards > 0.8 || sideways > 0.8));
	}

	@ModifyExpressionValue(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/ClientInput;hasForwardImpulse()Z"))
	private boolean void$modifyAiStep(boolean original) {
		Sprint sprint = ModuleHooks.get(Sprint.class);
		if (sprint == null || !sprint.rageSprint()) return original;

		return Math.abs(xxa) > 1.0E-5F || Math.abs(zza) > 1.0E-5F;
	}

	@WrapWithCondition(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;setSprinting(Z)V", ordinal = 3))
	private boolean void$wrapSetSprinting(LocalPlayer instance, boolean b) {
		Sprint s = ModuleHooks.get(Sprint.class);
		if (s == null) return true;

		return !s.rageSprint() || s.unsprintInWater() && isInWater();
	}

	//? if <1.21.11 {
	/*// NoSlow "hunger": 1.21.10 checks the sprint food level here (1.21.11+: ModuleFoodDataMixin)
	@ModifyExpressionValue(method = "hasEnoughFoodToSprint", at = @At(value = "CONSTANT", args = "floatValue=6.0f"))
	private float void$onHunger(float constant) {
		return com.axell.voidclient.client.meteor.systems.modules.movement.MovementHooks.sprintFoodThreshold(constant);
	}
	*///?}
}
