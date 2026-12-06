/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/utils/render/color/RainbowColors.java
 */

package com.axell.voidclient.client.meteor.utils.render.color;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.world.TickEvent;
import com.axell.voidclient.client.meteor.settings.Setting;
import meteordevelopment.orbit.EventHandler;

import java.util.ArrayList;
import java.util.List;

public class RainbowColors {
    private static final List<Setting<SettingColor>> colorSettings = new ArrayList<>();
    private static final List<Setting<List<SettingColor>>> colorListSettings = new ArrayList<>();
    private static final List<SettingColor> colors = new ArrayList<>();
    private static final List<Runnable> listeners = new ArrayList<>();

    public static final RainbowColor GLOBAL = new RainbowColor();
    /** Hue steps per tick, in percent (Meteor's Config "rainbow-speed" default 0.5). */
    public static double speed = 0.5;

    private RainbowColors() {
    }

    public static void init() {
        VoidCore.EVENT_BUS.subscribe(RainbowColors.class);
    }
    public static void addSetting(Setting<SettingColor> setting) {
        colorSettings.add(setting);
    }

    public static void addSettingList(Setting<List<SettingColor>> setting) {
        colorListSettings.add(setting);
    }

    public static void removeSetting(Setting<SettingColor> setting) {
        colorSettings.remove(setting);
    }

    public static void removeSettingList(Setting<List<SettingColor>> setting) {
        colorListSettings.remove(setting);
    }

    public static void add(SettingColor color) {
        colors.add(color);
    }

    public static void register(Runnable runnable) {
        listeners.add(runnable);
    }

    @EventHandler
    private static void onTick(TickEvent.Post event) {
        GLOBAL.setSpeed(speed / 100);
        GLOBAL.getNext();

        for (Setting<SettingColor> setting : colorSettings) {
            if (setting.module == null || setting.module.isActive()) setting.get().update();
        }

        for (Setting<List<SettingColor>> setting : colorListSettings) {
            if (setting.module == null || setting.module.isActive()) {
                for (SettingColor color : setting.get()) color.update();
            }
        }

        for (SettingColor color : colors) {
            color.update();
        }


        for (Runnable listener : listeners) listener.run();
    }
}
