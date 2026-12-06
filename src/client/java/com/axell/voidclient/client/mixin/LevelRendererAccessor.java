/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 */

package com.axell.voidclient.client.mixin;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.server.level.BlockDestructionProgress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.SortedSet;

/** BreakIndicators: block-breaking progress of other players (Meteor reads this through ClientLevel on 26.3). */
@Mixin(LevelRenderer.class)
public interface LevelRendererAccessor {
	@Accessor("destructionProgress")
	Long2ObjectMap<SortedSet<BlockDestructionProgress>> void$getDestructionProgress();

	/** Block break progress by breaker entity id (Surround, Meteor's LevelRendererAccessor). */
	@Accessor("destroyingBlocks")
	it.unimi.dsi.fastutil.ints.Int2ObjectMap<BlockDestructionProgress> void$getDestroyingBlocks();
}
