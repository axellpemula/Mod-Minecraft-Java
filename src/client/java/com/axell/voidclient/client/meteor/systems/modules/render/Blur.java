/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Void: Meteor's own blur shaders/framebuffers are replaced by vanilla's menu blur (GuiGraphics#blurBeforeThisStratum,
 * radius from Options#getMenuBackgroundBlurriness); settings and the fade logic follow Meteor.
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/systems/modules/render/Blur.java
 */

package com.axell.voidclient.client.meteor.systems.modules.render;

import com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen;
import com.axell.voidclient.client.meteor.events.render.Render2DEvent;
import com.axell.voidclient.client.meteor.settings.BoolSetting;
import com.axell.voidclient.client.meteor.settings.IntSetting;
import com.axell.voidclient.client.meteor.settings.Setting;
import com.axell.voidclient.client.meteor.settings.SettingGroup;
import com.axell.voidclient.client.meteor.systems.modules.Categories;
import com.axell.voidclient.client.meteor.systems.modules.Module;
import com.axell.voidclient.client.meteor.systems.modules.Modules;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

public class Blur extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgScreens = settings.createGroup("Screens");

    // General

    private final Setting<Integer> strength = sgGeneral.add(new IntSetting.Builder()
        .name("strength")
        .description("How strong the blur should be.")
        .defaultValue(5)
        .min(1)
        .max(10)
        .sliderRange(1, 10)
        .build()
    );

    private final Setting<Integer> fadeTime = sgGeneral.add(new IntSetting.Builder()
        .name("fade-time")
        .description("How long the fade will last in milliseconds.")
        .defaultValue(100)
        .min(0)
        .sliderMax(500)
        .build()
    );

    // Screens

    private final Setting<Boolean> dashboard = sgScreens.add(new BoolSetting.Builder()
        .name("dashboard")
        .description("Applies blur to the client dashboard.")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> inventories = sgScreens.add(new BoolSetting.Builder()
        .name("inventories")
        .description("Applies blur to inventory screens.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> chat = sgScreens.add(new BoolSetting.Builder()
        .name("chat")
        .description("Applies blur when in chat.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> other = sgScreens.add(new BoolSetting.Builder()
        .name("other")
        .description("Applies blur to all other screen types.")
        .defaultValue(true)
        .build()
    );

    private boolean enabled;
    private long fadeEndAt = -1;
    private double progress;

    public Blur() {
        super(Categories.Render, "blur", "Blurs background when in GUI screens.");
    }

    @Override
    public void onDeactivate() {
        enabled = false;
        fadeEndAt = -1;
        progress = 0;
    }

    /** Meteor's fade state machine; returns the current blur progress (0 = none, 1 = full). */
    private double update() {
        boolean shouldRender = shouldRender();
        long time = System.currentTimeMillis();

        if (enabled) {
            if (!shouldRender) {
                if (fadeEndAt == -1) fadeEndAt = time + fadeTime.get();

                if (time >= fadeEndAt) {
                    enabled = false;
                    fadeEndAt = -1;
                }
            }
        } else if (shouldRender) {
            enabled = true;
            fadeEndAt = time + fadeTime.get();
        }

        if (!enabled) return progress = 0;

        progress = 1;
        if (time < fadeEndAt && fadeTime.get() > 0) {
            if (shouldRender) progress = 1 - (fadeEndAt - time) / fadeTime.get().doubleValue();
            else progress = (fadeEndAt - time) / fadeTime.get().doubleValue();
        } else {
            fadeEndAt = -1;
        }

        return progress;
    }

    private boolean shouldRender() {
        if (!isActive()) return false;
        Screen screen = mc.screen;

        if (screen instanceof VoidDashboardScreen) return dashboard.get();
        if (screen instanceof AbstractContainerScreen) return inventories.get();
        if (screen instanceof ChatScreen) return chat.get();
        if (screen != null) return other.get();

        return false;
    }

    /** ModuleOptionsMixin (Options#getMenuBackgroundBlurriness): blur radius while this module blurs, else -1. */
    public static int radiusOverride() {
        if (Modules.get() == null) return -1;
        Blur blur = Modules.get().get(Blur.class);
        if (blur == null || !blur.enabled) return -1;
        return (int) Math.round(blur.strength.get() * blur.progress);
    }

    /** ModuleScreenMixin: after a screen drew its background. */
    public static void onScreenBackground(GuiGraphics graphics) {
        if (Modules.get() == null) return;
        Blur blur = Modules.get().get(Blur.class);
        if (blur == null || !blur.isActive()) return;
        if (blur.update() > 0) blur(graphics);
    }

    // Fade-out after the screen closed
    @EventHandler
    private void onRender2D(Render2DEvent event) {
        if (mc.screen != null) return;
        if (update() > 0) blur(event.graphics);
    }

    private static void blur(GuiGraphics graphics) {
        try {
            graphics.blurBeforeThisStratum();
        } catch (IllegalStateException ignored) {
            // the screen already blurred this frame (only one blur per frame)
        }
    }
}
