/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/EntityFluidInteractionMixin.java
 * Velocity "liquids". 26.1+ only (older versions: ModuleMovementEntityMixin).
 */

package com.axell.voidclient.client.mixin;

//? if >=26.1 {
/*import com.axell.voidclient.client.meteor.systems.modules.movement.MovementHooks;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

@Mixin(EntityFluidInteraction.class)
public abstract class ModuleEntityFluidInteractionMixin {
	@ModifyExpressionValue(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/material/FluidState;getFlow(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 void$modifyFluidFlow(Vec3 flow, final Entity entity, final boolean ignoreCurrent) {
		if (mc == null || entity != mc.player) return flow;
		return MovementHooks.velocityFluidFlow(flow);
	}
}
*///?}
