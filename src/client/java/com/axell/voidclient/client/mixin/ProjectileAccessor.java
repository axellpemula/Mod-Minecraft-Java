/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 */

package com.axell.voidclient.client.mixin;

import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Trajectories: whether a projectile bounces off the world border (protected in vanilla; public on Meteor's 26.3). */
@Mixin(Projectile.class)
public interface ProjectileAccessor {
	@Invoker("shouldBounceOnWorldBorder")
	boolean void$shouldBounceOnWorldBorder();
}
