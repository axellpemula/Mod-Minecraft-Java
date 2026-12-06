/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/MultiPlayerGameModeMixin.java
 * BreakDelay (BlockBreakingCooldownEvent), SpeedMine instamine and the Start-breaking / Interact* / AttackEntity events.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.entity.player.AttackEntityEvent;
import com.axell.voidclient.client.meteor.events.entity.player.BlockBreakingCooldownEvent;
import com.axell.voidclient.client.meteor.events.entity.player.InteractBlockEvent;
import com.axell.voidclient.client.meteor.events.entity.player.InteractEntityEvent;
import com.axell.voidclient.client.meteor.events.entity.player.InteractItemEvent;
import com.axell.voidclient.client.meteor.events.entity.player.StartBreakingBlockEvent;
import com.axell.voidclient.client.meteor.systems.modules.player.SpeedMine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.prediction.PredictiveAction;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.player.BreakDelay;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(MultiPlayerGameMode.class)
public abstract class ModuleMultiPlayerGameModeMixin {
	@Shadow
	private int destroyDelay;

	@Shadow
	public abstract boolean destroyBlock(BlockPos pos);

	@Shadow
	protected abstract void startPrediction(ClientLevel level, PredictiveAction predictiveAction);

	@Inject(method = "destroyBlock", at = @At("HEAD"), cancellable = true)
	private void void$onDestroyBlock(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		if (VoidCore.EVENT_BUS.post(com.axell.voidclient.client.meteor.events.entity.player.BreakBlockEvent.get(pos)).isCancelled()) cir.setReturnValue(false);
	}

	@Inject(method = "startDestroyBlock", at = @At("HEAD"), cancellable = true)
	private void void$onStartDestroyBlock(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
		Minecraft mc = Minecraft.getInstance();
		if (VoidCore.mc == null || mc.level == null || mc.player == null) return;
		if (VoidCore.EVENT_BUS.post(StartBreakingBlockEvent.get(pos, direction)).isCancelled()) cir.setReturnValue(false);
		else {
			SpeedMine sm = ModuleHooks.get(SpeedMine.class);
			BlockState state = mc.level.getBlockState(pos);

			if (sm == null || !sm.instamine() || !sm.filter(state.getBlock())) return;

			if (state.getDestroyProgress(mc.player, mc.level, pos) > 0.5f) {
				destroyBlock(pos);
				startPrediction(mc.level, sequence -> new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, pos, direction, sequence));
				startPrediction(mc.level, sequence -> new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, pos, direction, sequence));
				cir.setReturnValue(true);
			}
		}
	}

	@Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
	private void void$onUseItemOn(LocalPlayer player, InteractionHand hand, BlockHitResult blockHit, CallbackInfoReturnable<InteractionResult> cir) {
		if (VoidCore.mc == null) return;
		if (VoidCore.EVENT_BUS.post(InteractBlockEvent.get(player.getMainHandItem().isEmpty() ? InteractionHand.OFF_HAND : hand, blockHit)).isCancelled())
			cir.setReturnValue(InteractionResult.FAIL);
	}

	@Inject(method = "attack", at = @At("HEAD"), cancellable = true)
	private void void$onAttack(Player player, Entity entity, CallbackInfo ci) {
		if (VoidCore.mc == null) return;
		if (VoidCore.EVENT_BUS.post(AttackEntityEvent.get(entity)).isCancelled()) ci.cancel();
	}

	//? if >=26.1 {
	/*@Inject(method = "interact", at = @At("HEAD"), cancellable = true)
	private void void$onInteract(Player player, Entity entity, net.minecraft.world.phys.EntityHitResult hitResult, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
		if (VoidCore.mc == null) return;
		if (VoidCore.EVENT_BUS.post(InteractEntityEvent.get(entity, hand)).isCancelled()) cir.setReturnValue(InteractionResult.FAIL);
	}
	*///?} else {
	@Inject(method = "interact", at = @At("HEAD"), cancellable = true)
	private void void$onInteract(Player player, Entity entity, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
		if (VoidCore.mc == null) return;
		if (VoidCore.EVENT_BUS.post(InteractEntityEvent.get(entity, hand)).isCancelled()) cir.setReturnValue(InteractionResult.FAIL);
	}
	//?}

	@Inject(method = "useItem", at = @At("HEAD"), cancellable = true)
	private void void$onUseItem(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
		if (VoidCore.mc == null) return;
		InteractItemEvent event = VoidCore.EVENT_BUS.post(InteractItemEvent.get(hand));
		if (event.toReturn != null) cir.setReturnValue(event.toReturn);
	}

	@Unique
	private static int void$cooldown(int value) {
		if (VoidCore.mc == null) return value;
		return VoidCore.EVENT_BUS.post(BlockBreakingCooldownEvent.get(value)).cooldown;
	}

	// ordinal 0 is the "destroyDelay--" at the top of continueDestroyBlock; 1 = creative, 2 = survival
	@Redirect(method = "continueDestroyBlock", at = @At(value = "FIELD", target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;destroyDelay:I", opcode = Opcodes.PUTFIELD, ordinal = 1))
	private void void$creativeBreakDelay(MultiPlayerGameMode instance, int value) {
		destroyDelay = void$cooldown(value);
	}

	@Redirect(method = "continueDestroyBlock", at = @At(value = "FIELD", target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;destroyDelay:I", opcode = Opcodes.PUTFIELD, ordinal = 2))
	private void void$survivalBreakDelay(MultiPlayerGameMode instance, int value) {
		destroyDelay = void$cooldown(value);
	}

	@Redirect(method = "startDestroyBlock", at = @At(value = "FIELD", target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;destroyDelay:I", opcode = Opcodes.PUTFIELD))
	private void void$creativeBreakDelay2(MultiPlayerGameMode instance, int value) {
		destroyDelay = void$cooldown(value);
	}

	@ModifyExpressionValue(method = "continueDestroyBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getDestroyProgress(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F"))
	private float void$preventInstaBreak(float original) {
		BreakDelay breakDelay = ModuleHooks.get(BreakDelay.class);
		if (breakDelay != null && breakDelay.preventInstaBreak() && original >= 1) {
			destroyDelay = void$cooldown(destroyDelay);
			return 0;
		}
		return original;
	}
}
