/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/systems/modules/render/Blur.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.movement.GUIMove;
import com.axell.voidclient.client.meteor.systems.modules.render.Blur;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.lwjgl.glfw.GLFW;

/**
 * Blur: blurs everything behind a screen right after its background (Meteor renders its own blur pass instead).
 * GUIMove: arrow keys / space stay with the player instead of the screen (Meteor ScreenMixin).
 */
@Mixin(Screen.class)
public abstract class ModuleScreenMixin {
	//? if >=26.1 {
	/*@Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;extractBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V", shift = At.Shift.AFTER))
	*///?} else {
	@Inject(method = "renderWithTooltipAndSubtitles", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;renderBackground(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", shift = At.Shift.AFTER))
	//?}
	private void void$blur(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		Blur.onScreenBackground(graphics);
	}

	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
	private void void$onKeyPressed(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
		GUIMove guiMove = ModuleHooks.get(GUIMove.class);
		if (guiMove == null) return;

		int key = event.key();
		boolean arrow = key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_DOWN || key == GLFW.GLFW_KEY_UP;
		if ((guiMove.disableArrows() && arrow) || (guiMove.disableSpace() && key == GLFW.GLFW_KEY_SPACE)) cir.setReturnValue(true);
	}
}
