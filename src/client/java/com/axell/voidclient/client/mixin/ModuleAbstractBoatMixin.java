/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/AbstractBoatMixin.java
 * EntityControl "lock yaw".
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.movement.EntityControl;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractBoat.class)
public abstract class ModuleAbstractBoatMixin {
	private static boolean void$lockYaw() {
		EntityControl entityControl = ModuleHooks.get(EntityControl.class);
		return entityControl != null && entityControl.isActive() && entityControl.lockYaw.get();
	}

	@ModifyExpressionValue(method = "controlBoat", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;inputLeft:Z", opcode = Opcodes.GETFIELD))
	private boolean void$modifyPressingLeft(boolean original) {
		return !void$lockYaw() && original;
	}

	@ModifyExpressionValue(method = "controlBoat", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;inputRight:Z", opcode = Opcodes.GETFIELD))
	private boolean void$modifyPressingRight(boolean original) {
		return !void$lockYaw() && original;
	}
}
