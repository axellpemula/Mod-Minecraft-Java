/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/KeyboardHandlerMixin.java
 * Only the key part (module/setting binds); Meteor's GUI key repeat and char events are not ported.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.meteor.KeyInputEvent;
import com.axell.voidclient.client.meteor.utils.misc.input.Input;
import com.axell.voidclient.client.meteor.utils.misc.input.KeyAction;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public abstract class ModuleKeyboardMixin {
	@Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
	private void void$onKey(long handle, int action, KeyEvent event, CallbackInfo ci) {
		int modifiers = event.modifiers();
		if (event.key() == InputConstants.UNKNOWN.getValue()) return;

		// on Linux/X11 the modifier is not active when the key is pressed and still active when the key is released
		// https://github.com/glfw/glfw/issues/1630
		if (action == GLFW.GLFW_PRESS) {
			modifiers |= Input.getModifier(event.key());
		} else if (action == GLFW.GLFW_RELEASE) {
			modifiers &= ~Input.getModifier(event.key());
		}

		if (Input.canUseKeys) {
			Input.setKeyState(event.key(), action != GLFW.GLFW_RELEASE);
			if (VoidCore.EVENT_BUS.post(KeyInputEvent.get(new KeyEvent(event.key(), event.scancode(), modifiers), KeyAction.get(action))).isCancelled())
				ci.cancel();
		}
	}
}
