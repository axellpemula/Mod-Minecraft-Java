/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/EntityHitboxDebugRendererMixin.java
 * Hitboxes F3+B rendering. 1.21.11+ only (registered in VoidMixinPlugin; 1.21.10 uses ModuleHitboxesEntityRendererMixin).
 */

package com.axell.voidclient.client.mixin;

//? if >=1.21.11 {
import com.axell.voidclient.client.meteor.systems.modules.combat.CombatHooks;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.debug.EntityHitboxDebugRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityHitboxDebugRenderer.class)
public abstract class ModuleHitboxesDebugRendererMixin {
	@ModifyExpressionValue(method = "showHitboxes", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;", ordinal = 0))
	private AABB void$createHitbox(AABB original, Entity entity, float partialTicks, boolean isServerEntity) {
		return CombatHooks.inflateHitbox(original, entity);
	}
}
//?}
