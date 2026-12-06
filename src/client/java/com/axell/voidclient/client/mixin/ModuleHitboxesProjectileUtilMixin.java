/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/ProjectileUtilMixin.java
 * Hitboxes for multi-hit (spear) targeting. 1.21.11+ only (registered in VoidMixinPlugin); @WrapOperation on the receiver instead of a named @Local.
 */

package com.axell.voidclient.client.mixin;

//? if >=1.21.11 {
import com.axell.voidclient.client.meteor.systems.modules.combat.CombatHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ProjectileUtil.class)
public abstract class ModuleHitboxesProjectileUtilMixin {
	@WrapOperation(
		method = "getManyEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;FLnet/minecraft/world/level/ClipContext$Block;Z)Ljava/util/Collection;",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;")
	)
	private static AABB void$modifyHitboxMargin(Entity entity, Operation<AABB> original) {
		return CombatHooks.inflateHitbox(original.call(entity), entity);
	}
}
//?}
