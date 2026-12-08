/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 */

package com.axell.voidclient.client.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Sets Entity#position without setPos side effects (section tracking, bounding box); Freecam's crosshair pick. */
@Mixin(Entity.class)
public interface EntityPositionAccessor {
	@Accessor("position")
	void void$setPosition(Vec3 position);
}
