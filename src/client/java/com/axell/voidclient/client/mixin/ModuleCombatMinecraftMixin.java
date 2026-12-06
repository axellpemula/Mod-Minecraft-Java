/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/MinecraftMixin.java
 * Only DoAttackEvent (AttributeSwap).
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.entity.player.DoAttackEvent;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class ModuleCombatMinecraftMixin {
	@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
	private void void$onStartAttack(CallbackInfoReturnable<Boolean> cir) {
		com.axell.voidclient.client.meteor.utils.misc.CPSUtils.onAttack(); // Starscript {cps}
		if (VoidCore.EVENT_BUS != null && VoidCore.EVENT_BUS.post(DoAttackEvent.get()).isCancelled()) cir.setReturnValue(false);
	}
}
