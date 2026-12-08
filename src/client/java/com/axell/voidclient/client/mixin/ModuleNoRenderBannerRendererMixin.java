/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/BannerRendererMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.NoRender;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BannerRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if >=26.1 {
/*import net.minecraft.client.resources.model.sprite.SpriteGetter;
*///?} else {
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.MaterialSet;
//?}

// NoRender banners: None skips placed banners, Pillar draws only the pole and bar. Void: Pillar mode skips the flag
// (submitPatterns) inside submitBanner instead of re-submitting the pole model, which works the same on every version;
// banner items are not affected because the flag is only set around the block entity submit.
@Mixin(BannerRenderer.class)
public abstract class ModuleNoRenderBannerRendererMixin {
	@Unique
	private static boolean void$pillar;

	@Inject(method = "submit(Lnet/minecraft/client/renderer/blockentity/state/BannerRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V", at = @At("HEAD"), cancellable = true)
	private void void$bannerHead(CallbackInfo ci) {
		NoRender noRender = ModuleHooks.get(NoRender.class);
		NoRender.BannerRenderMode mode = noRender == null ? NoRender.BannerRenderMode.Everything : noRender.getBannerRenderMode();
		if (mode == NoRender.BannerRenderMode.None) {
			ci.cancel();
			return;
		}
		void$pillar = mode == NoRender.BannerRenderMode.Pillar;
	}

	@Inject(method = "submit(Lnet/minecraft/client/renderer/blockentity/state/BannerRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V", at = @At("RETURN"))
	private void void$bannerTail(CallbackInfo ci) {
		void$pillar = false;
	}

	//? if >=26.1 {
	/*@WrapWithCondition(method = "submitBanner", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/blockentity/BannerRenderer;submitPatterns(Lnet/minecraft/client/resources/model/sprite/SpriteGetter;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IILnet/minecraft/client/model/Model;Ljava/lang/Object;ZLnet/minecraft/world/item/DyeColor;Lnet/minecraft/world/level/block/entity/BannerPatternLayers;Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"))
	*///?} else {
	@WrapWithCondition(method = "submitBanner", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/blockentity/BannerRenderer;submitPatterns(Lnet/minecraft/client/resources/model/MaterialSet;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IILnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/client/resources/model/Material;ZLnet/minecraft/world/item/DyeColor;Lnet/minecraft/world/level/block/entity/BannerPatternLayers;ZLnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;I)V"))
	//?}
	//? if >=26.1 {
	/*private static boolean void$pillarFlag(SpriteGetter sprites, PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay, Model<?> model, Object state, boolean base, DyeColor color, BannerPatternLayers patterns, ModelFeatureRenderer.CrumblingOverlay crumbling) {
	*///?} else {
	private static boolean void$pillarFlag(MaterialSet materials, PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay, Model<?> model, Object state, Material material, boolean base, DyeColor color, BannerPatternLayers patterns, boolean glint, ModelFeatureRenderer.CrumblingOverlay crumbling, int outline) {
	//?}
		return !void$pillar;
	}
}
