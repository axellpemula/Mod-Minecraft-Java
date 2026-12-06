/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/WebBlockMixin.java
 * Also SweetBerryBushBlockMixin. NoSlow cobweb / berry bush.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.movement.NoSlow;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

@Mixin({WebBlock.class, SweetBerryBushBlock.class})
public abstract class ModuleSlowBlocksMixin {
	@Inject(method = "entityInside", at = @At("HEAD"), cancellable = true)
	private void void$onEntityCollision(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effectApplier, boolean isPrecise, CallbackInfo ci) {
		if (mc == null || entity != mc.player) return;
		NoSlow noSlow = ModuleHooks.get(NoSlow.class);
		if (noSlow == null) return;

		boolean web = (Object) this instanceof WebBlock;
		if (web ? noSlow.cobweb() : noSlow.berryBush()) ci.cancel();
	}
}
