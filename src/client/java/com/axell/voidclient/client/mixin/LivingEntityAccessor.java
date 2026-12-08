/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/LivingEntityAccessor.java
 */

package com.axell.voidclient.client.mixin;

import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
	@Invoker("jumpInLiquid")
	void void$swimUpwards(TagKey<Fluid> fluid);

	@Accessor("jumping")
	boolean void$isJumping();

	@Accessor("noJumpDelay")
	int void$getJumpCooldown();

	@Accessor("noJumpDelay")
	void void$setJumpCooldown(int cooldown);
}
