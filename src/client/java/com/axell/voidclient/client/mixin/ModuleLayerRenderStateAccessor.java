/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/LayerRenderStateAccessor.java
 */

package com.axell.voidclient.client.mixin;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(ItemStackRenderState.LayerRenderState.class)
public interface ModuleLayerRenderStateAccessor {
	//? if >=26.1 {
	/*@Accessor("itemTransform")
	*///?} else {
	@Accessor("transform")
	//?}
	ItemTransform void$getTransform();

	// Void: Meteor reads layer.quads (public in 26.3)
	@Accessor("quads")
	List<BakedQuad> void$getQuads();
}
