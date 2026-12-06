/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/FoodDataMixin.java
 * NoSlow hunger. 1.21.11+ only (1.21.10 checks food in LocalPlayer, see ModuleMovementLocalPlayerMixin).
 */

package com.axell.voidclient.client.mixin;

//? if >=1.21.11 {
import com.axell.voidclient.client.meteor.systems.modules.movement.MovementHooks;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FoodData.class)
public abstract class ModuleFoodDataMixin {
	@ModifyExpressionValue(method = "hasEnoughFood()Z", at = @At(value = "CONSTANT", args = "floatValue=6.0f"))
	private float void$onHunger(float constant) {
		return MovementHooks.sprintFoodThreshold(constant);
	}
}
//?}
