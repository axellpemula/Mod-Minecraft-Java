/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/events/render/Render2DEvent.java
 */

package com.axell.voidclient.client.meteor.events.render;

import com.axell.voidclient.client.meteor.utils.Utils;
import net.minecraft.client.gui.GuiGraphics;

public class Render2DEvent {
    private static final Render2DEvent INSTANCE = new Render2DEvent();

    public GuiGraphics graphics;
    public int screenWidth, screenHeight;
    public double frameTime;
    public float tickDelta;

    public static Render2DEvent get(GuiGraphics graphics, int screenWidth, int screenHeight, float tickDelta) {
        INSTANCE.graphics = graphics;
        INSTANCE.screenWidth = screenWidth;
        INSTANCE.screenHeight = screenHeight;
        INSTANCE.frameTime = Utils.frameTime;
        INSTANCE.tickDelta = tickDelta;
        return INSTANCE;
    }
}
