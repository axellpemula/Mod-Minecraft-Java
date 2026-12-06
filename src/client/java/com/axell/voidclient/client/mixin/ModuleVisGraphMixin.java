/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/VisGraphMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.world.ChunkOcclusionEvent;
import com.axell.voidclient.client.meteor.systems.modules.Modules;
import net.minecraft.client.renderer.chunk.VisGraph;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Freecam: no cave culling while the camera can be inside blocks. */
@Mixin(VisGraph.class)
public abstract class ModuleVisGraphMixin {
	@Inject(method = "setOpaque", at = @At("HEAD"), cancellable = true)
	private void void$onSetOpaque(BlockPos pos, CallbackInfo ci) {
		if (Modules.get() == null) return;
		if (VoidCore.EVENT_BUS.post(ChunkOcclusionEvent.get()).isCancelled()) ci.cancel();
	}
}
