/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/GuiMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.NoRender;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// NoRender: HUD overlays (1.21.x render*, 26.1 extract*).
@Mixin(Gui.class)
public abstract class ModuleNoRenderGuiMixin {
	//? if >=26.1 {
	/*@Inject(method = "extractEffects", at = @At("HEAD"), cancellable = true)
	*///?} else {
	@Inject(method = "renderEffects", at = @At("HEAD"), cancellable = true)
	//?}
	private void void$noEffects(CallbackInfo ci) {
		if (ModuleHooks.noRender(NoRender::noPotionIcons)) ci.cancel();
	}

	//? if >=26.1 {
	/*@Inject(method = "extractPortalOverlay", at = @At("HEAD"), cancellable = true)
	*///?} else {
	@Inject(method = "renderPortalOverlay", at = @At("HEAD"), cancellable = true)
	//?}
	private void void$noPortal(CallbackInfo ci) {
		if (ModuleHooks.noRender(NoRender::noPortalOverlay)) ci.cancel();
	}

	//? if >=26.1 {
	/*@Inject(method = "extractVignette", at = @At("HEAD"), cancellable = true)
	*///?} else {
	@Inject(method = "renderVignette", at = @At("HEAD"), cancellable = true)
	//?}
	private void void$noVignette(CallbackInfo ci) {
		if (ModuleHooks.noRender(NoRender::noVignette)) ci.cancel();
	}

	@Inject(method = "displayScoreboardSidebar", at = @At("HEAD"), cancellable = true)
	private void void$noScoreboardDisplay(CallbackInfo ci) {
		if (ModuleHooks.noRender(NoRender::noScoreboard)) ci.cancel();
	}

	//? if >=26.1 {
	/*@Inject(method = "extractScoreboardSidebar", at = @At("HEAD"), cancellable = true)
	*///?} else {
	@Inject(method = "renderScoreboardSidebar", at = @At("HEAD"), cancellable = true)
	//?}
	private void void$noScoreboard(CallbackInfo ci) {
		if (ModuleHooks.noRender(NoRender::noScoreboard)) ci.cancel();
	}

	//? if >=26.1 {
	/*@Inject(method = "extractSpyglassOverlay", at = @At("HEAD"), cancellable = true)
	*///?} else {
	@Inject(method = "renderSpyglassOverlay", at = @At("HEAD"), cancellable = true)
	//?}
	private void void$noSpyglass(CallbackInfo ci) {
		if (ModuleHooks.noRender(NoRender::noSpyglassOverlay)) ci.cancel();
	}

	//? if >=26.1 {
	/*@Inject(method = "extractCrosshair", at = @At("HEAD"), cancellable = true)
	*///?} else {
	@Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
	//?}
	private void void$noCrosshair(CallbackInfo ci) {
		if (ModuleHooks.noRender(NoRender::noCrosshair)) ci.cancel();
	}

	//? if >=26.1 {
	/*@Inject(method = "extractTitle", at = @At("HEAD"), cancellable = true)
	*///?} else {
	@Inject(method = "renderTitle", at = @At("HEAD"), cancellable = true)
	//?}
	private void void$noTitle(CallbackInfo ci) {
		if (ModuleHooks.noRender(NoRender::noTitle)) ci.cancel();
	}

	//? if >=26.1 {
	/*@Inject(method = "extractSelectedItemName", at = @At("HEAD"), cancellable = true)
	*///?} else {
	@Inject(method = "renderSelectedItemName", at = @At("HEAD"), cancellable = true)
	//?}
	private void void$noHeldItemName(CallbackInfo ci) {
		if (ModuleHooks.noRender(NoRender::noHeldItemName)) ci.cancel();
	}

	//? if >=26.1 {
	/*@Inject(method = "extractConfusionOverlay", at = @At("HEAD"), cancellable = true)
	*///?} else {
	@Inject(method = "renderConfusionOverlay", at = @At("HEAD"), cancellable = true)
	//?}
	private void void$noNausea(CallbackInfo ci) {
		if (ModuleHooks.noRender(NoRender::noNausea)) ci.cancel();
	}

	//? if >=26.1 {
	/*@ModifyArg(method = "extractCameraOverlays", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;extractTextureOverlay(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/resources/Identifier;F)V", ordinal = 0), index = 2)
	*///?} else {
	@ModifyArg(method = "renderCameraOverlays", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;renderTextureOverlay(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/resources/Identifier;F)V", ordinal = 0), index = 2)
	//?}
	private float void$noPumpkin(float alpha) {
		return ModuleHooks.noRender(NoRender::noPumpkinOverlay) ? 0f : alpha;
	}

	//? if >=26.1 {
	/*@ModifyArg(method = "extractCameraOverlays", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;extractTextureOverlay(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/resources/Identifier;F)V", ordinal = 1), index = 2)
	*///?} else {
	@ModifyArg(method = "renderCameraOverlays", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;renderTextureOverlay(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/resources/Identifier;F)V", ordinal = 1), index = 2)
	//?}
	private float void$noPowderedSnow(float alpha) {
		return ModuleHooks.noRender(NoRender::noPowderedSnowOverlay) ? 0f : alpha;
	}
}
