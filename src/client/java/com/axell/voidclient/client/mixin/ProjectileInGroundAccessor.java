/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/ProjectileInGroundAccessor.java
 */

package com.axell.voidclient.client.mixin;

import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Trajectories: skips arrows that are already stuck in a block. */
@Mixin(AbstractArrow.class)
public interface ProjectileInGroundAccessor {
	@Invoker("isInGround")
	boolean void$isInGround();
}
