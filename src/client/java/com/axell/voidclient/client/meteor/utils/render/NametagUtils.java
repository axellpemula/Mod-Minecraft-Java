/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/utils/render/NametagUtils.java
 */

package com.axell.voidclient.client.meteor.utils.render;

import com.axell.voidclient.client.compat.GuiCompat;
import com.axell.voidclient.client.compat.ClientCompat;
import com.axell.voidclient.client.meteor.renderer.Renderer2D;
import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.render.Zoom;
import com.axell.voidclient.client.meteor.utils.Utils;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import org.joml.*;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

public class NametagUtils {
    private static final Vector4f vec4 = new Vector4f();
    private static final Vector4f mmMat4 = new Vector4f();
    private static final Vector4f pmMat4 = new Vector4f();
    private static final Vector3d camera = new Vector3d();
    private static final Vector3d cameraNegated = new Vector3d();
    private static final Matrix4f model = new Matrix4f();
    private static final Matrix4f projection = new Matrix4f();
    private static double windowScale;

    public static double scale;

    private NametagUtils() {
    }

    public static void onRender(Matrix4fc modelView) {
        model.set(modelView);
        NametagUtils.projection.set(RenderUtils.projection);

        Utils.set(camera, ClientCompat.camPos(mc.gameRenderer.getMainCamera()));
        cameraNegated.set(camera);
        cameraNegated.negate();

        windowScale = mc.getWindow().calculateScale(1, false);
    }

    public static boolean to2D(Vector3d pos, double scale) {
        return to2D(pos, scale, true);
    }

    public static boolean to2D(Vector3d pos, double scale, boolean distanceScaling) {
        return to2D(pos, scale, distanceScaling, false);
    }

    public static boolean to2D(Vector3d pos, double scale, boolean distanceScaling, boolean allowBehind) {
        Zoom zoom = Modules.get().get(Zoom.class);
        NametagUtils.scale = scale * zoom.getScaling();
        if (distanceScaling) {
            NametagUtils.scale *= getScale(pos);
        }

        vec4.set(cameraNegated.x + pos.x, cameraNegated.y + pos.y, cameraNegated.z + pos.z, 1);

        vec4.mul(model, mmMat4);
        mmMat4.mul(projection, pmMat4);

        boolean behind = pmMat4.w <= 0.f;

        if (behind && !allowBehind) return false;

        toScreen(pmMat4);
        double x = pmMat4.x * mc.getWindow().getWidth();
        double y = pmMat4.y * mc.getWindow().getHeight();

        if (behind) {
            x = mc.getWindow().getWidth() - x;
            y = mc.getWindow().getHeight() - y;
        }

        if (Double.isInfinite(x) || Double.isInfinite(y)) return false;

        pos.set(x / windowScale, mc.getWindow().getHeight() - y / windowScale, allowBehind ? pmMat4.w : pmMat4.z);
        return true;
    }

    public static void begin(Vector3d pos) {
        // Void: Renderer2D.MATRICES stands in for RenderSystem.getModelViewStack()
        Matrix3x2fStack matrices = Renderer2D.MATRICES;
        matrices.pushMatrix();
        matrices.translate((float) pos.x, (float) pos.y);
        matrices.scale((float) scale, (float) scale);
    }

    public static void begin(Vector3d pos, GuiGraphics graphics) {
        begin(pos);

        Matrix3x2fStack matrices = graphics.pose();
        matrices.pushMatrix();
        matrices.scale((float) (1.0 / mc.getWindow().getGuiScale()));
        matrices.translate((float) pos.x, (float) pos.y);
        matrices.scale((float) scale, (float) scale);
    }

    public static void end() {
        Renderer2D.MATRICES.popMatrix();
    }

    public static void end(GuiGraphics graphics) {
        end();
        GuiCompat.pop(graphics);
    }

    private static double getScale(Vector3d pos) {
        double dist = camera.distance(pos);
        return Mth.clamp(1 - dist * 0.01, 0.5, Integer.MAX_VALUE);
    }

    private static void toScreen(Vector4f vec) {
        float newW = 1.0f / vec.w * 0.5f;

        vec.x = vec.x * newW + 0.5f;
        vec.y = vec.y * newW + 0.5f;
        vec.z = vec.z * newW + 0.5f;
        vec.w = newW;
    }
}
