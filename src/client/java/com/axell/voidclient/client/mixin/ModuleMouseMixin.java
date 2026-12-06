/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/MouseHandlerMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.meteor.MouseClickEvent;
import com.axell.voidclient.client.meteor.events.meteor.MouseScrollEvent;
import com.axell.voidclient.client.meteor.utils.misc.input.Input;
import com.axell.voidclient.client.meteor.utils.misc.input.KeyAction;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class ModuleMouseMixin {
	@Shadow
	public abstract double xpos();

	@Shadow
	public abstract double ypos();

	@Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
	private void void$onMouseButton(long handle, MouseButtonInfo rawButtonInfo, int action, CallbackInfo ci) {
		Input.setButtonState(rawButtonInfo.button(), action != GLFW.GLFW_RELEASE);

		// window pixels (Meteor scales to GUI coordinates for its own widgets, which Void does not use)
		MouseButtonEvent click = new MouseButtonEvent(xpos(), ypos(), rawButtonInfo);
		if (VoidCore.EVENT_BUS.post(MouseClickEvent.get(click, KeyAction.get(action))).isCancelled()) ci.cancel();
	}

	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void void$onMouseScroll(long handle, double xoffset, double yoffset, CallbackInfo ci) {
		if (VoidCore.EVENT_BUS.post(MouseScrollEvent.get(yoffset)).isCancelled()) ci.cancel();
	}
}
