/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/CrossbowItemAccessor.java
 */

package com.axell.voidclient.client.mixin;

import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.component.ChargedProjectiles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Trajectories: launch speed of a loaded crossbow. */
@Mixin(CrossbowItem.class)
public interface CrossbowItemAccessor {
	@Invoker("getShootingPower")
	static float void$getShootingPower(ChargedProjectiles projectiles) {
		throw new AssertionError();
	}
}
