/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/EntityMixin.java
 * Only the Hitboxes pick radius.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.combat.CombatHooks;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class ModuleCombatEntityMixin {
	@Inject(method = "getPickRadius", at = @At("HEAD"), cancellable = true)
	private void void$onGetPickRadius(CallbackInfoReturnable<Float> cir) {
		double v = CombatHooks.hitboxValue((Entity) (Object) this);
		if (v != 0) cir.setReturnValue((float) v);
	}
}
