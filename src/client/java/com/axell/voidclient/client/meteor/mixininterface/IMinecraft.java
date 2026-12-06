/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixininterface/IMinecraft.java
 * Void: only the click helpers used by Utils#leftClick / #rightClick (implemented by ModulePlayerMinecraftMixin).
 */

package com.axell.voidclient.client.meteor.mixininterface;

public interface IMinecraft {
    void void$rightClick();

    /** Called around TickEvent.Pre: {@code pre=true} before posting, {@code false} after (runs a queued right click). */
    void void$preTick(boolean pre);

    int void$getMissTime();

    void void$setMissTime(int missTime);

    boolean void$startAttack();
}
