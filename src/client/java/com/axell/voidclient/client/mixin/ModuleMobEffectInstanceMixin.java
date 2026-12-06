/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/MobEffectInstanceMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.player.PotionSaver;
import com.axell.voidclient.client.meteor.utils.Utils;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MobEffectInstance.class)
public abstract class ModuleMobEffectInstanceMixin {
	@Inject(method = "tickDownDuration", at = @At("HEAD"), cancellable = true)
	private void void$tick(CallbackInfo ci) {
		if (!Utils.canUpdate()) return;

		PotionSaver ps = ModuleHooks.get(PotionSaver.class);
		if (ps != null && ps.shouldFreeze(((MobEffectInstance) (Object) this).getEffect().value())) {
			ci.cancel();
		}
	}
}
