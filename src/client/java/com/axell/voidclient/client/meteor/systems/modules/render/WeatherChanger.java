/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/systems/modules/render/WeatherChanger.java
 */

package com.axell.voidclient.client.meteor.systems.modules.render;

import com.axell.voidclient.client.meteor.events.packets.PacketEvent;
import com.axell.voidclient.client.meteor.events.world.TickEvent;
import com.axell.voidclient.client.meteor.settings.DoubleSetting;
import com.axell.voidclient.client.meteor.settings.Setting;
import com.axell.voidclient.client.meteor.settings.SettingGroup;
import com.axell.voidclient.client.meteor.systems.modules.Categories;
import com.axell.voidclient.client.meteor.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;

public class WeatherChanger extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Double> rainLevel = sgGeneral.add(new DoubleSetting.Builder()
        .name("rain-level")
        .description("The specified rain level to be set.")
        .defaultValue(0)
        .sliderRange(0, 1)
        .build()
    );

    private final Setting<Double> thunderLevel = sgGeneral.add(new DoubleSetting.Builder()
        .name("thunder-level")
        .description("The specified thunder level to be set.")
        .defaultValue(0)
        .sliderRange(0, 1)
        .build()
    );

    private float oldThunderLevel;
    private float oldRainLevel;

    public WeatherChanger() {
        super(Categories.Render, "weather-changer", "Allows you to override the world's current weather.");
    }

    @Override
    public void onActivate() {
        if (mc.level == null) return;

        oldThunderLevel = mc.level.getThunderLevel(1f);
        oldRainLevel = mc.level.getRainLevel(1f);
    }

    @Override
    public void onDeactivate() {
        if (mc.level == null) return;

        mc.level.setRainLevel(oldRainLevel);
        mc.level.setThunderLevel(oldThunderLevel);
    }

    @EventHandler
    private void onPacketReceive(PacketEvent.Receive event) {
        if (!(event.packet instanceof ClientboundGameEventPacket packet)) return;

        ClientboundGameEventPacket.Type type = packet.getEvent();
        if (!isWeatherPacket(type)) return;

        if (type == ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE) {
            oldThunderLevel = packet.getParam();
        } else if (type == ClientboundGameEventPacket.RAIN_LEVEL_CHANGE) {
            oldRainLevel = packet.getParam();
        }

        event.cancel();
    }

    private boolean isWeatherPacket(ClientboundGameEventPacket.Type type) {
        return type == ClientboundGameEventPacket.START_RAINING
            || type == ClientboundGameEventPacket.STOP_RAINING
            || type == ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE
            || type == ClientboundGameEventPacket.RAIN_LEVEL_CHANGE;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.level == null) return;

        mc.level.setRainLevel(rainLevel.get().floatValue());
        mc.level.setThunderLevel(thunderLevel.get().floatValue());
    }
}
