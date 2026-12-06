/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/Vec3Mixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.mixininterface.IVec3;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;

/** Mutable Vec3 for the movement modules (Meteor IVec3). */
@Mixin(Vec3.class)
public abstract class ModuleVec3Mixin implements IVec3 {
	@Shadow @Final @Mutable public double x;
	@Shadow @Final @Mutable public double y;
	@Shadow @Final @Mutable public double z;

	@Override
	public Vec3 void$set(double x, double y, double z) {
		this.x = x;
		this.y = y;
		this.z = z;
		return (Vec3) (Object) this;
	}

	@Override
	public Vec3 void$setXZ(double x, double z) {
		this.x = x;
		this.z = z;
		return (Vec3) (Object) this;
	}

	@Override
	public Vec3 void$setY(double y) {
		this.y = y;
		return (Vec3) (Object) this;
	}
}
