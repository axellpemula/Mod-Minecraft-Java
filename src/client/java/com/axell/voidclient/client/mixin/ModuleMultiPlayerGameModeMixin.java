/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/MultiPlayerGameModeMixin.java
 * Only the BreakDelay hooks (BlockBreakingCooldownEvent).
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.entity.player.BlockBreakingCooldownEvent;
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
