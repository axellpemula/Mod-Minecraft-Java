/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/EntityRendererMixin.java
 * Hitboxes F3+B rendering on 1.21.10 only (registered in VoidMixinPlugin); taken from the 1.21.10 Meteor branch (createHitbox = Mojang extractHitboxes).
 */

package com.axell.voidclient.client.mixin;

//? if <1.21.11 {
/*import com.axell.voidclient.client.meteor.systems.modules.combat.CombatHooks;
import com.google.common.collect.ImmutableList;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.HitboxRenderState;
import net.minecraft.client.renderer.entity.state.HitboxesRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityRenderer.class)
public abstract class ModuleHitboxesEntityRendererMixin {
	@ModifyReturnValue(method = "extractHitboxes(Lnet/minecraft/world/entity/Entity;FZ)Lnet/minecraft/client/renderer/entity/state/HitboxesRenderState;", at = @At("RETURN"))
	private HitboxesRenderState void$createHitbox(HitboxesRenderState original, Entity entity, float tickProgress, boolean green) {
		double v = CombatHooks.hitboxValue(entity);
		if (v == 0 || original == null) return original;

		ImmutableList.Builder<HitboxRenderState> builder = new ImmutableList.Builder<>();
		for (HitboxRenderState hitbox : original.hitboxes()) {
			builder.add(new HitboxRenderState(
				hitbox.x0() - v, hitbox.y0() - v, hitbox.z0() - v,
				hitbox.x1() + v, hitbox.y1() + v, hitbox.z1() + v,
				hitbox.offsetX(), hitbox.offsetY(), hitbox.offsetZ(),
				hitbox.red(), hitbox.green(), hitbox.blue()
			));
		}

		return new HitboxesRenderState(original.viewX(), original.viewY(), original.viewZ(), builder.build());
	}
}
*///?}
