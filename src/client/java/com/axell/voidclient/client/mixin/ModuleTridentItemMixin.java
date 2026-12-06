/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/TridentItemMixin.java
 * TridentBoost.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.movement.TridentBoost;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.item.TridentItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(TridentItem.class)
public abstract class ModuleTridentItemMixin {
	@ModifyArgs(method = "releaseUsing", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;push(DDD)V"))
	private void void$modifyVelocity(Args args) {
		TridentBoost tridentBoost = ModuleHooks.get(TridentBoost.class);
		if (tridentBoost == null) return;

		args.set(0, (double) args.get(0) * tridentBoost.getMultiplier());
		args.set(1, (double) args.get(1) * tridentBoost.getMultiplier());
		args.set(2, (double) args.get(2) * tridentBoost.getMultiplier());
	}

	@ModifyExpressionValue(method = "use", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isInWaterOrRain()Z"))
	private boolean void$isInWaterUse(boolean original) {
		TridentBoost tridentBoost = ModuleHooks.get(TridentBoost.class);
		return (tridentBoost != null && tridentBoost.allowOutOfWater()) || original;
	}

	@ModifyExpressionValue(method = "releaseUsing", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isInWaterOrRain()Z"))
	private boolean void$isInWaterPostUse(boolean original) {
		TridentBoost tridentBoost = ModuleHooks.get(TridentBoost.class);
		return (tridentBoost != null && tridentBoost.allowOutOfWater()) || original;
	}
}
