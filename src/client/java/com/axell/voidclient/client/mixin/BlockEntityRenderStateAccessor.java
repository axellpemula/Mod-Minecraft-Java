/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 */

package com.axell.voidclient.client.mixin;

import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Xray / NoRender: block state of a block entity render state (public on 1.21.x, private on 26.1). */
@Mixin(BlockEntityRenderState.class)
public interface BlockEntityRenderStateAccessor {
	@Accessor("blockState")
	BlockState void$getBlockState();
}
