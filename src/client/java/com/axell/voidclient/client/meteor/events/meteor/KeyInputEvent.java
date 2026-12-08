/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/events/meteor/KeyInputEvent.java
 */

package com.axell.voidclient.client.meteor.events.meteor;

import com.axell.voidclient.client.meteor.events.Cancellable;
import com.axell.voidclient.client.meteor.utils.misc.input.KeyAction;

public class KeyInputEvent extends Cancellable {
    private static final KeyInputEvent INSTANCE = new KeyInputEvent();

    public net.minecraft.client.input.KeyEvent input;
    public KeyAction action;

    public static KeyInputEvent get(net.minecraft.client.input.KeyEvent input, KeyAction action) {
        INSTANCE.setCancelled(false);
        INSTANCE.input = input;
        INSTANCE.action = action;
        return INSTANCE;
    }

    public int key() {
        return INSTANCE.input.key();
    }

    public int modifiers() {
        return INSTANCE.input.modifiers();
    }
}
