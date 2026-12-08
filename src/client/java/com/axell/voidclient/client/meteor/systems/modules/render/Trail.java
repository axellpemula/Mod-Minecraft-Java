/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/systems/modules/render/Trail.java
 */

package com.axell.voidclient.client.meteor.systems.modules.render;

import com.axell.voidclient.client.meteor.events.world.TickEvent;
import com.axell.voidclient.client.meteor.settings.BoolSetting;
import com.axell.voidclient.client.meteor.settings.ParticleTypeListSetting;
import com.axell.voidclient.client.meteor.settings.Setting;
import com.axell.voidclient.client.meteor.settings.SettingGroup;
import com.axell.voidclient.client.meteor.systems.modules.Categories;
import com.axell.voidclient.client.meteor.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;

import java.util.List;

public class Trail extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<List<ParticleType<?>>> particles = sgGeneral.add(new ParticleTypeListSetting.Builder()
        .name("particles")
        .description("Particles to draw.")
        .defaultValue(ParticleTypes.DRIPPING_OBSIDIAN_TEAR, ParticleTypes.CAMPFIRE_COSY_SMOKE)
        .build()
    );

    private final Setting<Boolean> pause = sgGeneral.add(new BoolSetting.Builder()
        .name("pause-when-stationary")
        .description("Whether or not to add particles when you are not moving.")
        .defaultValue(true)
        .build()
    );

    public Trail() {
        super(Categories.Render, "trail", "Renders a customizable trail behind your player.");
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (pause.get()
            && mc.player.getX() == mc.player.xo
            && mc.player.getY() == mc.player.yo
            && mc.player.getZ() == mc.player.zo) return;

        for (ParticleType<?> particleType : particles.get()) {
            if (particleType instanceof SimpleParticleType simpleParticleType) {
                mc.level.addParticle(simpleParticleType, mc.player.getX(), mc.player.getY(), mc.player.getZ(), 0, 0, 0);
            }
        }
    }
}
