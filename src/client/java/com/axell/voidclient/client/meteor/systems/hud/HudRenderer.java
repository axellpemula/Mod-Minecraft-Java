/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/systems/hud/HudRenderer.java
 * Void: vanilla font only (no custom font atlas). Shapes go through Void's Renderer2D and are flushed before every
 * item / texture / entity draw so the vanilla GUI renderer keeps Meteor's paint order (backgrounds below items,
 * text on top). Coordinates stay framebuffer pixels: begin() scales the GUI pose by 1 / gui scale.
 * drawString / renderItem are aliases of text / item because Stonecutter maps ".text(" / ".item(" to those names
 * for 1.21.10 (GuiGraphics renames).
 */

package com.axell.voidclient.client.meteor.systems.hud;

import com.axell.voidclient.client.compat.GuiCompat;
import com.axell.voidclient.client.meteor.renderer.Renderer2D;
import com.axell.voidclient.client.meteor.renderer.text.VanillaTextRenderer;
import com.axell.voidclient.client.meteor.utils.Utils;
import com.axell.voidclient.client.meteor.utils.render.RenderUtils;
import com.axell.voidclient.client.meteor.utils.render.color.Color;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

public class HudRenderer {
    public static final HudRenderer INSTANCE = new HudRenderer();

    private final List<Runnable> postTasks = new ArrayList<>();
    private final Renderer2D shapes = new Renderer2D();

    public GuiGraphics graphics;
    public double delta;

    private HudRenderer() {
    }

    private static Hud hud() {
        return Hud.get();
    }

    public void begin(GuiGraphics graphics) {
        this.graphics = graphics;
        this.delta = Utils.frameTime;

        Renderer2D.setGraphics(graphics);
        shapes.begin();

        GuiCompat.push(graphics);
        GuiCompat.scale(graphics, (float) (1.0 / mc.getWindow().getGuiScale()), (float) (1.0 / mc.getWindow().getGuiScale()));
        VanillaTextRenderer.INSTANCE.begin(graphics, 1);
    }

    public void end() {
        flush();
        VanillaTextRenderer.INSTANCE.end();

        for (Runnable task : postTasks) task.run();
        postTasks.clear();
        flush();

        GuiCompat.pop(graphics);
        Renderer2D.setGraphics(graphics); // same graphics as the Render2DEvent, other listeners keep drawing with it
        graphics = null;
    }

    /** Submits the shapes collected so far, so later items / textures are drawn above them. */
    private void flush() {
        shapes.render();
        shapes.begin();
    }

    public void line(double x1, double y1, double x2, double y2, Color color) {
        shapes.line(x1, y1, x2, y2, color);
    }

    public void quad(double x, double y, double width, double height, Color color) {
        shapes.quad(x, y, width, height, color);
    }

    public void quad(double x, double y, double width, double height, Color cTopLeft, Color cTopRight, Color cBottomRight, Color cBottomLeft) {
        shapes.quad(x, y, width, height, cTopLeft, cTopRight, cBottomRight, cBottomLeft);
    }

    public void triangle(double x1, double y1, double x2, double y2, double x3, double y3, Color color) {
        shapes.triangle(x1, y1, x2, y2, x3, y3, color);
    }

    /** Whole texture stretched over the rectangle (Meteor: Renderer2D.TEXTURE texQuad). */
    public void texture(Identifier id, double x, double y, double width, double height, Color color) {
        flush();
        int w = (int) Math.round(width), h = (int) Math.round(height);
        graphics.blit(RenderPipelines.GUI_TEXTURED, id, (int) Math.round(x), (int) Math.round(y), 0, 0, w, h, w, h, w, h, color.getPacked());
    }

    public double text(String text, double x, double y, Color color, boolean shadow, double scale) {
        if (scale == -1) scale = hud().getTextScale();

        VanillaTextRenderer.INSTANCE.scale = scale * 2;
        return VanillaTextRenderer.INSTANCE.render(text, x, y, color, shadow);
    }

    public double text(String text, double x, double y, Color color, boolean shadow) {
        return text(text, x, y, color, shadow, -1);
    }

    public double drawString(String text, double x, double y, Color color, boolean shadow, double scale) {
        return text(text, x, y, color, shadow, scale);
    }

    public double drawString(String text, double x, double y, Color color, boolean shadow) {
        return text(text, x, y, color, shadow, -1);
    }

    public double textWidth(String text, boolean shadow, double scale) {
        if (text.isEmpty()) return 0;

        VanillaTextRenderer.INSTANCE.scale = (scale == -1 ? hud().getTextScale() : scale) * 2;
        return VanillaTextRenderer.INSTANCE.getWidth(text, shadow);
    }

    public double textWidth(String text, boolean shadow) {
        return textWidth(text, shadow, -1);
    }

    public double textWidth(String text, double scale) {
        return textWidth(text, false, scale);
    }

    public double textWidth(String text) {
        return textWidth(text, false, -1);
    }

    public double textHeight(boolean shadow, double scale) {
        VanillaTextRenderer.INSTANCE.scale = (scale == -1 ? hud().getTextScale() : scale) * 2;
        return VanillaTextRenderer.INSTANCE.getHeight(shadow);
    }

    public double textHeight(boolean shadow) {
        return textHeight(shadow, -1);
    }

    public double textHeight() {
        return textHeight(false, -1);
    }

    public void post(Runnable task) {
        postTasks.add(task);
    }

    public void item(ItemStack itemStack, int x, int y, float scale, boolean overlay, String countOverlay) {
        flush();
        // the pose is already in framebuffer pixels (begin), so no extra 1 / gui scale here
        RenderUtils.drawItem(graphics, itemStack, x, y, scale, overlay, countOverlay, false);
    }

    public void item(ItemStack itemStack, int x, int y, float scale, boolean overlay) {
        item(itemStack, x, y, scale, overlay, null);
    }

    public void renderItem(ItemStack itemStack, int x, int y, float scale, boolean overlay, String countOverlay) {
        item(itemStack, x, y, scale, overlay, countOverlay);
    }

    public void renderItem(ItemStack itemStack, int x, int y, float scale, boolean overlay) {
        item(itemStack, x, y, scale, overlay, null);
    }

    public void entity(LivingEntity entity, int x, int y, int width, int height, float yaw, float pitch) {
        flush();

        float previousBodyYaw = entity.yBodyRot;
        float previousYaw = entity.getYRot();
        float previousPitch = entity.getXRot();
        float lastLastHeadYaw = entity.yHeadRotO;
        float lastHeadYaw = entity.yHeadRot;

        float tanYaw = (float) Math.atan((yaw) / 40.0f);
        float tanPitch = (float) Math.atan((pitch) / 40.0f);
        entity.yBodyRot = 180.0f + tanYaw * 20.0f;
        entity.setYRot(180.0f + tanYaw * 40.0f);
        entity.setXRot(-tanPitch * 20.0f);
        entity.yHeadRot = entity.getYRot();
        entity.yHeadRotO = entity.getYRot();

        var state = (LivingEntityRenderState) mc.getEntityRenderDispatcher().getRenderer(entity).createRenderState(entity, 1);

        entity.yBodyRot = previousBodyYaw;
        entity.setYRot(previousYaw);
        entity.setXRot(previousPitch);
        entity.yHeadRot = lastLastHeadYaw;
        entity.yHeadRotO = lastHeadYaw;

        // Void: the entity box is given in GUI coordinates, so draw it with the unscaled pose
        float s = 1.0f / (float) mc.getWindow().getGuiScale();
        int x1 = (int) (x * s);
        int y1 = (int) (y * s);
        int x2 = (int) ((x + width) * s);
        int y2 = (int) ((y + height) * s);

        float scale = Math.max(width, height) * s / 2f;
        Vector3f translation = new Vector3f(0, 1f, 0);
        Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI);

        GuiCompat.push(graphics);
        GuiCompat.scale(graphics, (float) mc.getWindow().getGuiScale(), (float) mc.getWindow().getGuiScale());
        //? if >=26.1 {
        /*graphics.entity(state, scale, translation, rotation, null, x1, y1, x2, y2);
        *///?} else {
        graphics.submitEntityRenderState(state, scale, translation, rotation, null, x1, y1, x2, y2);
        //?}
        GuiCompat.pop(graphics);
    }
}
