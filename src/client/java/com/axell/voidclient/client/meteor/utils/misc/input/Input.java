/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/utils/misc/input/Input.java
 */

package com.axell.voidclient.client.meteor.utils.misc.input;

import com.axell.voidclient.client.mixin.KeyBindingAccessor;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

public class Input {
    private static final boolean[] keys = new boolean[512];
    private static final boolean[] buttons = new boolean[16];
    private static final int MOD_KEYS = GLFW.GLFW_MOD_SHIFT
        | GLFW.GLFW_MOD_CONTROL
        | GLFW.GLFW_MOD_ALT
        | GLFW.GLFW_MOD_SUPER;

    /** False while a text field has focus, so typing does not trigger binds (Meteor: GuiKeyEvents.canUseKeys). */
    public static boolean canUseKeys = true;

    private Input() {
    }

    public static void setKeyState(int key, boolean pressed) {
        if (key >= 0 && key < keys.length) keys[key] = pressed;
    }

    public static void setButtonState(int button, boolean pressed) {
        if (button >= 0 && button < buttons.length) buttons[button] = pressed;
    }

    public static int getKey(KeyMapping bind) {
        return ((KeyBindingAccessor) bind).void$getKey().getValue();
    }

    public static void setKeyState(KeyMapping bind, boolean pressed) {
        setKeyState(getKey(bind), pressed);
    }

    public static boolean isPressed(KeyMapping bind) {
        return isKeyPressed(getKey(bind)) || isButtonPressed(getKey(bind));
    }

    public static boolean isKeyPressed(int key) {
        if (!canUseKeys) return false;
        if (key == InputConstants.UNKNOWN.getValue()) return false;
        return key >= 0 && key < keys.length && keys[key];
    }

    public static boolean isButtonPressed(int button) {
        if (button == -1) return false;
        return button >= 0 && button < buttons.length && buttons[button];
    }

    public static int getModifier(int key) {
        return switch (key) {
            case GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT -> GLFW.GLFW_MOD_SHIFT;
            case GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL -> GLFW.GLFW_MOD_CONTROL;
            case GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT -> GLFW.GLFW_MOD_ALT;
            case GLFW.GLFW_KEY_LEFT_SUPER, GLFW.GLFW_KEY_RIGHT_SUPER -> GLFW.GLFW_MOD_SUPER;
            default -> 0;
        };
    }

    public static boolean modsMatch(int currentMods, int... desiredMods) {
        int desiredMask = 0;
        for (int mod : desiredMods) {
            // a required modifier isn't held
            if ((currentMods & mod) == 0) return false;
            desiredMask |= mod;
        }
        // nothing extra is held, discounting capslock & numlock
        return (currentMods & MOD_KEYS & ~desiredMask) == 0;
    }
}
