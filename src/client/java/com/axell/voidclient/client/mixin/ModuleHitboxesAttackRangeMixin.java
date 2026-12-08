/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/AttackRangeMixin.java
 * Hitboxes attack range. 1.21.11+ only (registered in VoidMixinPlugin).
 */

package com.axell.voidclient.client.mixin;

//? if >=1.21.11 {
import com.axell.voidclient.client.meteor.systems.modules.combat.CombatHooks;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.function.ToDoubleFunction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.phys.Vec3;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AttackRange.class)
public abstract class ModuleHitboxesAttackRangeMixin {
	@ModifyExpressionValue(method = "isInRange(Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/ToDoubleFunction;D)Z", at = @At(value = "FIELD", target = "Lnet/minecraft/world/item/component/AttackRange;hitboxMargin:F", opcode = Opcodes.GETFIELD))
	private float void$modifyHitboxMargin(float original, LivingEntity attacker, ToDoubleFunction<Vec3> distanceFunction, double extraBuffer) {
		return original + (float) CombatHooks.hitboxValue(attacker);
	}
}
//?}
