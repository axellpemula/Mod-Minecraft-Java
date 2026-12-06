/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/PowderSnowBlockMixin.java
 * Jesus powder snow.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.movement.Jesus;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.PowderSnowBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

@Mixin(PowderSnowBlock.class)
public abstract class ModulePowderSnowBlockMixin {
	@ModifyReturnValue(method = "canEntityWalkOnPowderSnow", at = @At("RETURN"))
	private static boolean void$onCanWalkOnPowderSnow(boolean original, Entity entity) {
		if (mc == null || entity != mc.player) return original;
		Jesus jesus = ModuleHooks.get(Jesus.class);
		return (jesus != null && jesus.canWalkOnPowderSnow()) || original;
	}
}
