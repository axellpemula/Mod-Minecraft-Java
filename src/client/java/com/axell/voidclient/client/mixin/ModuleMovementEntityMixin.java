/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/EntityMixin.java
 * Only the movement hooks (F4).
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.entity.EntityMoveEvent;
import com.axell.voidclient.client.meteor.events.entity.player.JumpVelocityMultiplierEvent;
import com.axell.voidclient.client.meteor.events.entity.player.PlayerMoveEvent;
import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.movement.Flight;
import com.axell.voidclient.client.meteor.systems.modules.movement.Jesus;
import com.axell.voidclient.client.meteor.systems.modules.movement.MovementHooks;
import com.axell.voidclient.client.meteor.systems.modules.movement.NoFall;
import com.axell.voidclient.client.meteor.systems.modules.movement.NoSlow;
import com.axell.voidclient.client.meteor.systems.modules.movement.Velocity;
import com.axell.voidclient.client.meteor.systems.modules.movement.elytrafly.ElytraFly;
import com.axell.voidclient.client.meteor.utils.entity.fakeplayer.FakePlayerEntity;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

@Mixin(Entity.class)
public abstract class ModuleMovementEntityMixin {
	private boolean void$movementIsPlayer() {
		return mc != null && (Object) this == mc.player;
	}

	@Inject(method = {"isInWater", "isInLava"}, at = @At("HEAD"), cancellable = true)
	private void void$onIsInFluid(CallbackInfoReturnable<Boolean> cir) {
		if (!void$movementIsPlayer()) return;

		NoSlow noSlow = ModuleHooks.get(NoSlow.class);
		if (ModuleHooks.isActive(Flight.class) || (noSlow != null && noSlow.fluidDrag())) cir.setReturnValue(false);
	}

	@Inject(method = {"onAboveBubbleColumn", "onInsideBubbleColumn"}, at = @At("HEAD"))
	private void void$onBubbleColumn(CallbackInfo ci) {
		if (!void$movementIsPlayer()) return;

		Jesus jesus = ModuleHooks.get(Jesus.class);
		if (jesus != null && jesus.isActive()) jesus.isInBubbleColumn = true;
	}

	@ModifyExpressionValue(method = "updateSwimming", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isUnderWater()Z"))
	private boolean void$isSubmergedInWater(boolean submerged) {
		if (!void$movementIsPlayer()) return submerged;

		NoSlow noSlow = ModuleHooks.get(NoSlow.class);
		if (noSlow != null && noSlow.fluidDrag()) return false;
		if (ModuleHooks.isActive(Flight.class)) return false;
		return submerged;
	}

	@ModifyArgs(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;push(DDD)V"))
	private void void$onPushAwayFrom(Args args, Entity entity) {
		Velocity velocity = ModuleHooks.get(Velocity.class);

		// Velocity
		if (void$movementIsPlayer() && velocity != null && velocity.isActive() && velocity.entityPush.get()) {
			double multiplier = velocity.entityPushAmount.get();
			args.set(0, (double) args.get(0) * multiplier);
			args.set(2, (double) args.get(2) * multiplier);
		}
		// FakePlayerEntity
		else if (entity instanceof FakePlayerEntity player && player.doNotPush) {
			args.set(0, 0.0);
			args.set(2, 0.0);
		}
	}

	@ModifyReturnValue(method = "getBlockJumpFactor", at = @At("RETURN"))
	private float void$onGetBlockJumpFactor(float original) {
		if (!void$movementIsPlayer() || VoidCore.EVENT_BUS == null) return original;

		JumpVelocityMultiplierEvent event = VoidCore.EVENT_BUS.post(JumpVelocityMultiplierEvent.get());
		return original * event.multiplier;
	}

	@Inject(method = "move", at = @At("HEAD"))
	private void void$onMove(MoverType moverType, Vec3 delta, CallbackInfo ci) {
		if (mc == null || VoidCore.EVENT_BUS == null) return;

		if ((Object) this == mc.player) {
			VoidCore.EVENT_BUS.post(PlayerMoveEvent.get(moverType, delta));
		} else {
			VoidCore.EVENT_BUS.post(EntityMoveEvent.get((Entity) (Object) this, delta));
		}
	}

	@ModifyExpressionValue(method = "getBlockSpeedFactor", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getBlock()Lnet/minecraft/world/level/block/Block;"))
	private Block void$modifyBlockSpeedFactor(Block original) {
		if (!void$movementIsPlayer()) return original;

		NoSlow noSlow = ModuleHooks.get(NoSlow.class);
		if (noSlow == null) return original;
		if (original == Blocks.SOUL_SAND && noSlow.soulSand()) return Blocks.STONE;
		if (original == Blocks.HONEY_BLOCK && noSlow.honeyBlock()) return Blocks.STONE;
		return original;
	}

	@Inject(method = "getPose", at = @At("HEAD"), cancellable = true)
	private void void$getPoseHook(CallbackInfoReturnable<Pose> cir) {
		if (!void$movementIsPlayer()) return;

		ElytraFly elytraFly = ModuleHooks.get(ElytraFly.class);
		if (elytraFly != null && elytraFly.canPacketEfly()) cir.setReturnValue(Pose.FALL_FLYING);
	}

	@ModifyReturnValue(method = "isSuppressingBounce", at = @At("RETURN"))
	private boolean void$cancelBounce(boolean original) {
		NoFall noFall = ModuleHooks.get(NoFall.class);
		return (noFall != null && noFall.cancelBounce()) || original;
	}

	//? if <26.1 {
	// Velocity "liquids": 26.1 moved fluid pushing into EntityFluidInteraction (ModuleEntityFluidInteractionMixin)
	@ModifyExpressionValue(method = "updateFluidHeightAndDoFluidPushing", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/material/FluidState;getFlow(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 void$modifyFluidFlow(Vec3 flow) {
		if (!void$movementIsPlayer()) return flow;
		return MovementHooks.velocityFluidFlow(flow);
	}
	//?}
}
