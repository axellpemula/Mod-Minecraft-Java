/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/LevelChunkMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.world.BlockUpdateEvent;
import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.compat.McCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** BlockESP: client-side block changes. */
@Mixin(LevelChunk.class)
public abstract class ModuleLevelChunkMixin {
	@Inject(method = "setBlockState", at = @At("TAIL"))
	private void void$onSetBlockState(BlockPos pos, BlockState state, int flags, CallbackInfoReturnable<BlockState> cir) {
		// Void: skip no-op updates (null old state) so listeners never see a null oldState.
		if (Modules.get() == null || !McCompat.isClient(((LevelChunk) (Object) this).getLevel()) || cir.getReturnValue() == null) return;
		VoidCore.EVENT_BUS.post(BlockUpdateEvent.get(pos, cir.getReturnValue(), state));
	}
}
