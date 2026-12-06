/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/ItemRendererMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.NoRender;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
//? if >=26.1 {
/*import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
*///?} else {
import net.minecraft.client.renderer.entity.ItemRenderer;
//?}

// NoRender: enchantment glint (1.21.x ItemRenderer.renderItem argument, 26.1 ItemFeatureRenderer local).
//? if >=26.1 {
/*@Mixin(ItemFeatureRenderer.class)
*///?} else {
@Mixin(ItemRenderer.class)
//?}
public abstract class ModuleNoRenderItemGlintMixin {
	//? if >=26.1 {
	/*@ModifyVariable(method = "renderItem", at = @At("STORE"), name = "foilType")
	private ItemStackRenderState.FoilType void$noGlint(ItemStackRenderState.FoilType foilType) {
		return ModuleHooks.noRender(NoRender::noEnchantGlint) ? ItemStackRenderState.FoilType.NONE : foilType;
	}
	*///?} else {
	@ModifyVariable(method = "renderItem(Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II[ILjava/util/List;Lnet/minecraft/client/renderer/rendertype/RenderType;Lnet/minecraft/client/renderer/item/ItemStackRenderState$FoilType;)V", at = @At("HEAD"), argsOnly = true)
	private static ItemStackRenderState.FoilType void$noGlint(ItemStackRenderState.FoilType foilType) {
		return ModuleHooks.noRender(NoRender::noEnchantGlint) ? ItemStackRenderState.FoilType.NONE : foilType;
	}
	//?}
}
