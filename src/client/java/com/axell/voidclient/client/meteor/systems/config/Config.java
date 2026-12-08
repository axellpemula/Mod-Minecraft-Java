/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 *
 * Stand-in for Meteor Client's Config system: only the values the ported modules read. The options
 * are fixed for now (Void's own settings live in the dashboard).
 */
package com.axell.voidclient.client.meteor.systems.config;

import com.axell.voidclient.client.meteor.settings.BoolSetting;
import com.axell.voidclient.client.meteor.settings.ColorSetting;
import com.axell.voidclient.client.meteor.settings.Setting;
import com.axell.voidclient.client.meteor.utils.render.color.SettingColor;

public final class Config {
    private static final Config INSTANCE = new Config();

    public final Setting<SettingColor> friendColor = new ColorSetting.Builder()
        .name("friend-color")
        .description("The color used to show friends.")
        .defaultValue(new SettingColor(0, 255, 180))
        .build();

    public final Setting<Boolean> useTeamColor = new BoolSetting.Builder()
        .name("use-team-color")
        .description("Uses player's team color for rendering things like esp and tracers.")
        .defaultValue(true)
        .build();

    public final Setting<Boolean> customFont = new BoolSetting.Builder()
        .name("custom-font")
        .description("Void uses the vanilla font.")
        .defaultValue(false)
        .build();

    private Config() {
    }

    public static Config get() {
        return INSTANCE;
    }
}
