/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/pathing/PathManagers.java
 * Void: init runs on CLIENT_STARTED (Baritone needs a finished Minecraft instance); no Voyager lookup (its
 * PathManager implements Meteor's interface); registers the Baritone Starscript variables.
 */

package com.axell.voidclient.client.meteor.pathing;

import com.axell.voidclient.client.meteor.VoidCore;

public class PathManagers {
    private static IPathManager INSTANCE = new NopPathManager();
    private static boolean initialized;

    public static IPathManager get() {
        return INSTANCE;
    }

    public static void init() {
        if (initialized) return;
        initialized = true;

        if (BaritoneUtils.IS_AVAILABLE) {
            try {
                INSTANCE = new BaritonePathManager();
                BaritoneStarscript.register();
            } catch (Throwable t) {
                // an incompatible Baritone build (e.g. the obfuscated standalone jar) must not take the client down
                VoidCore.LOG.error("Baritone found but could not be hooked, path manager disabled", t);
                BaritoneUtils.IS_AVAILABLE = false;
                INSTANCE = new NopPathManager();
            }
        }

        VoidCore.LOG.info("Path Manager: {}", INSTANCE.getName());
    }
}
