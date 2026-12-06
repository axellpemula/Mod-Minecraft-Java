/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/ItemStackMixin.java
 * Only FinishUsingItemEvent / StoppedUsingItemEvent (MiddleClickExtra).
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.entity.player.FinishUsingItemEvent;
import com.axell.voidclient.client.meteor.events.entity.player.StoppedUsingItemEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public abstract class ModulePlayerItemStackMixin {
	@Inject(method = "finishUsingItem", at = @At("HEAD"))
	private void void$onFinishUsingItem(Level level, LivingEntity livingEntity, CallbackInfoReturnable<ItemStack> cir) {
		if (VoidCore.mc != null && livingEntity == Minecraft.getInstance().player) {
			VoidCore.EVENT_BUS.post(FinishUsingItemEvent.get((ItemStack) (Object) this));
		}
	}

	@Inject(method = "releaseUsing", at = @At("HEAD"))
	private void void$onReleaseUsing(Level level, LivingEntity entity, int remainingTime, CallbackInfo ci) {
		if (VoidCore.mc != null && entity == Minecraft.getInstance().player) {
			VoidCore.EVENT_BUS.post(StoppedUsingItemEvent.get((ItemStack) (Object) this));
		}
	}
}
