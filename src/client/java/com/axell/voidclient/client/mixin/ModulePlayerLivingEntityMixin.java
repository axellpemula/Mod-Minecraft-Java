/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/LivingEntityMixin.java
 * Only NoStatusEffects (hasEffect).
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.player.NoStatusEffects;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class ModulePlayerLivingEntityMixin {
	@ModifyReturnValue(method = "hasEffect", at = @At("RETURN"))
	private boolean void$hasEffect(boolean original, Holder<MobEffect> effect) {
		if (!original || effect == null || effect.value() == null) return original;
		NoStatusEffects nse = ModuleHooks.get(NoStatusEffects.class);
		if (nse != null && nse.shouldBlock(effect.value())) return false;
		return original;
	}
}
