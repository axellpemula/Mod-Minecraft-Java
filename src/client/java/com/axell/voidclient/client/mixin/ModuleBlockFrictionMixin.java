/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/BlockMixin.java
 * Only getFriction (Slippy, NoSlow slime).
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.movement.NoSlow;
import com.axell.voidclient.client.meteor.systems.modules.movement.Slippy;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Block.class)
public abstract class ModuleBlockFrictionMixin {
	@ModifyReturnValue(method = "getFriction", at = @At("RETURN"))
	private float void$getFriction(float original) {
		Slippy slippy = ModuleHooks.get(Slippy.class);
		if (slippy == null) return original;
		Block block = (Block) (Object) this;

		if (slippy.isActive() && (slippy.listMode.get() == Slippy.ListMode.Whitelist ? slippy.allowedBlocks.get().contains(block) : !slippy.ignoredBlocks.get().contains(block))) {
			return slippy.friction.get().floatValue();
		}

		NoSlow noSlow = ModuleHooks.get(NoSlow.class);
		if (block == Blocks.SLIME_BLOCK && noSlow != null && noSlow.slimeBlock()) return 0.6F;
		return original;
	}
}
