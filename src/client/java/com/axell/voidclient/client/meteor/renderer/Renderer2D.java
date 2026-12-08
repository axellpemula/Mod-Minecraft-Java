/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/renderer/Renderer2D.java
 *
 * Void: same drawing API as Meteor's Renderer2D, but instead of Meteor's own mesh / pipeline code the shapes are
 * collected on the CPU and handed to the vanilla GUI renderer (GuiVectorRenderer) of the HUD pass that posted
 * Render2DEvent. Coordinates are framebuffer pixels like in Meteor; MATRICES takes the place of
 * RenderSystem.getModelViewStack() (NametagUtils pushes its translate / scale there). Textured quads are not
 * ported yet.
 */

package com.axell.voidclient.client.meteor.renderer;

import com.axell.voidclient.client.compat.GuiCompat;
import com.axell.voidclient.client.gui.GuiVectorRenderer;
import com.axell.voidclient.client.meteor.utils.render.color.Color;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix3x2fStack;
import org.joml.Vector2f;

public class Renderer2D {
    public static final Renderer2D COLOR = new Renderer2D();

    /** Replaces RenderSystem.getModelViewStack() for 2D drawing (framebuffer pixel space). */
    public static final Matrix3x2fStack MATRICES = new Matrix3x2fStack(16);

    /** Set by VoidCore while Render2DEvent is posted. */
    private static GuiGraphics graphics;

    private static final float LINE_WIDTH = 1;

    // 4 vertices per quad (triangles repeat their last vertex): x, y in GUI space + ARGB color
    private final FloatArrayList xy = new FloatArrayList();
    private final IntArrayList colors = new IntArrayList();
    private final Vector2f tmp = new Vector2f();
    private double alpha = 1;
    private boolean building;
    private float minX, minY, maxX, maxY;

    public static void setGraphics(GuiGraphics graphics) {
        Renderer2D.graphics = graphics;
    }

    public void setAlpha(double alpha) {
        this.alpha = alpha;
    }

    public void begin() {
        xy.clear();
        colors.clear();
        minX = minY = Float.MAX_VALUE;
        maxX = maxY = -Float.MAX_VALUE;
        building = true;
    }

    public void end() {
        building = false;
    }

    public boolean isBuilding() {
        return building;
    }

    public void render() {
        building = false;
        if (graphics == null || colors.isEmpty()) return;

        float[] v = xy.toFloatArray();
        int[] c = colors.toIntArray();

        GuiCompat.push(graphics);
        graphics.pose().identity();
        GuiVectorRenderer.submitQuads(graphics, false, minX, minY, maxX, maxY, (vc, pose) -> {
            for (int i = 0; i + 3 < c.length; i += 4) {
                GuiVectorRenderer.putQuad(vc, pose,
                    v[i * 2], v[i * 2 + 1], c[i],
                    v[i * 2 + 2], v[i * 2 + 3], c[i + 1],
                    v[i * 2 + 4], v[i * 2 + 5], c[i + 2],
                    v[i * 2 + 6], v[i * 2 + 7], c[i + 3]);
            }
        });
        GuiCompat.pop(graphics);
    }

    // Tris

    public void triangle(double x1, double y1, double x2, double y2, double x3, double y3, Color color) {
        int c = packed(color);
        vertex(x1, y1, c);
        vertex(x2, y2, c);
        vertex(x3, y3, c);
        vertex(x3, y3, c);
    }

    // Lines (drawn as thin quads)

    public void line(double x1, double y1, double x2, double y2, Color color) {
        double dx = x2 - x1, dy = y2 - y1;
        double len = Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-4) return;

        double nx = -dy / len * (LINE_WIDTH / 2), ny = dx / len * (LINE_WIDTH / 2);
        int c = packed(color);
        vertex(x1 + nx, y1 + ny, c);
        vertex(x2 + nx, y2 + ny, c);
        vertex(x2 - nx, y2 - ny, c);
        vertex(x1 - nx, y1 - ny, c);
    }

    public void boxLines(double x, double y, double width, double height, Color color) {
        line(x, y, x, y + height, color);
        line(x, y + height, x + width, y + height, color);
        line(x + width, y + height, x + width, y, color);
        line(x + width, y, x, y, color);
    }

    // Quads

    public void quad(double x, double y, double width, double height, Color cTopLeft, Color cTopRight, Color cBottomRight, Color cBottomLeft) {
        vertex(x, y, packed(cTopLeft));
        vertex(x, y + height, packed(cBottomLeft));
        vertex(x + width, y + height, packed(cBottomRight));
        vertex(x + width, y, packed(cTopRight));
    }

    public void quad(double x, double y, double width, double height, Color color) {
        quad(x, y, width, height, color, color, color, color);
    }

    // Internal

    private int packed(Color color) {
        int a = (int) (color.a * alpha);
        return (Math.max(0, Math.min(255, a)) << 24) | (color.r << 16) | (color.g << 8) | color.b;
    }

    private void vertex(double x, double y, int color) {
        MATRICES.transformPosition((float) x, (float) y, tmp);
        float s = (float) (1.0 / Minecraft.getInstance().getWindow().getGuiScale());
        float gx = tmp.x * s, gy = tmp.y * s;

        xy.add(gx);
        xy.add(gy);
        colors.add(color);

        minX = Math.min(minX, gx);
        minY = Math.min(minY, gy);
        maxX = Math.max(maxX, gx);
        maxY = Math.max(maxY, gy);
    }
}
