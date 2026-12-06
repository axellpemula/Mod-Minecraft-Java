/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/MobEffectFogEnvironmentMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.NoRender;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.renderer.fog.environment.MobEffectFogEnvironment;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** NoRender: blindness / darkness fog. */
@Mixin(MobEffectFogEnvironment.class)
public abstract class ModuleMobEffectFogEnvironmentMixin {
	@Shadow
	public abstract Holder<MobEffect> getMobEffect();

	@ModifyReturnValue(method = "isApplicable", at = @At("RETURN"))
	private boolean void$noEffectFog(boolean original) {
		if (!original) return false;
		Holder<MobEffect> effect = getMobEffect();
		if (effect == MobEffects.BLINDNESS) return !ModuleHooks.noRender(NoRender::noBlindness);
		if (effect == MobEffects.DARKNESS) return !ModuleHooks.noRender(NoRender::noDarkness);
		return true;
	}
}
