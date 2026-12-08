/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/pathing/BaritoneUtils.java
 * Void: IS_AVAILABLE is decided here (class lookup without initialising BaritoneAPI) so modules can check it
 * while they are registered; Meteor sets it in PathManagers#init.
 */

package com.axell.voidclient.client.meteor.pathing;

import baritone.api.BaritoneAPI;

public class BaritoneUtils {
    public static boolean IS_AVAILABLE = exists("baritone.api.BaritoneAPI");

    private BaritoneUtils() {
    }

    public static String getPrefix() {
        if (IS_AVAILABLE) {
            return BaritoneAPI.getSettings().prefix.value;
        }

        return "";
    }

    /** Void: true when the class is on the classpath; does not run its static initialiser. */
    private static boolean exists(String name) {
        try {
            Class.forName(name, false, BaritoneUtils.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }
}
