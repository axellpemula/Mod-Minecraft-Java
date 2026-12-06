/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/renderer/text/TextRenderer.java
 */

package com.axell.voidclient.client.meteor.renderer.text;

import com.axell.voidclient.client.meteor.utils.render.color.Color;
import net.minecraft.client.gui.GuiGraphics;

public interface TextRenderer {
    static TextRenderer get() {
        // Void: vanilla font only (Meteor's custom font renderer is not ported)
        return VanillaTextRenderer.INSTANCE;
    }

    void setAlpha(double a);

    void begin(GuiGraphics graphics, double scale, boolean scaleOnly, boolean big);
    default void begin(GuiGraphics graphics, double scale) { begin(graphics, scale, false, false); }
    default void begin(GuiGraphics graphics) { begin(graphics, 1, false, false); }

    default void beginBig(GuiGraphics graphics) { begin(graphics, 1, false, true); }

    double getWidth(String text, int length, boolean shadow);
    default double getWidth(String text, boolean shadow) { return getWidth(text, text.length(), shadow); }
    default double getWidth(String text) { return getWidth(text, text.length(), false); }

    double getHeight(boolean shadow);
    default double getHeight() { return getHeight(false); }

    double render(String text, double x, double y, Color color, boolean shadow);
    default double render(String text, double x, double y, Color color) { return render(text, x, y, color, false); }

    boolean isBuilding();

    void end();
}
