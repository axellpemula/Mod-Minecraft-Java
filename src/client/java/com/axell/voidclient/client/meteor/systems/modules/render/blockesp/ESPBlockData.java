/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/systems/modules/render/blockesp/ESPBlockData.java
 */

package com.axell.voidclient.client.meteor.systems.modules.render.blockesp;

import com.axell.voidclient.client.meteor.renderer.ShapeMode;
import com.axell.voidclient.client.meteor.settings.*;
import com.axell.voidclient.client.meteor.utils.misc.IChangeable;
import com.axell.voidclient.client.meteor.utils.render.color.SettingColor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

public class ESPBlockData implements IGeneric<ESPBlockData>, IChangeable, IBlockData<ESPBlockData> {
    public ShapeMode shapeMode;
    public SettingColor lineColor;
    public SettingColor sideColor;

    public boolean tracer;
    public SettingColor tracerColor;

    private boolean changed;

    public ESPBlockData(ShapeMode shapeMode, SettingColor lineColor, SettingColor sideColor, boolean tracer, SettingColor tracerColor) {
        this.shapeMode = shapeMode;
        this.lineColor = lineColor;
        this.sideColor = sideColor;

        this.tracer = tracer;
        this.tracerColor = tracerColor;
    }

    // Void: Meteor edits these values in ESPBlockDataScreen (a WindowScreen). The same settings are built here and
    // drawn inline by the dashboard; the first change of a per-block copy stores it in the BlockDataSetting map.

    @Override
    public Settings createSettings(Block block, BlockDataSetting<ESPBlockData> setting) {
        return createSettings(setting, () -> setting.get().put(block, this));
    }

    @Override
    public Settings createSettings(GenericSetting<ESPBlockData> setting) {
        return createSettings(setting, null);
    }

    private Settings createSettings(Setting<?> setting, @Nullable Runnable firstChangeConsumer) {
        Runnable onChanged = () -> {
            if (!isChanged() && firstChangeConsumer != null) firstChangeConsumer.run();
            setting.onChanged();
            changed();
        };

        Settings settings = new Settings();
        SettingGroup sgGeneral = settings.getDefaultGroup();
        SettingGroup sgTracer = settings.createGroup("Tracer");

        sgGeneral.add(new EnumSetting.Builder<ShapeMode>()
            .name("shape-mode")
            .description("How the shape is rendered.")
            .defaultValue(ShapeMode.Lines)
            .onModuleActivated(shapeModeSetting -> shapeModeSetting.set(shapeMode))
            .onChanged(shapeMode -> {
                if (this.shapeMode != shapeMode) {
                    this.shapeMode = shapeMode;
                    onChanged.run();
                }
            })
            .build()
        );

        sgGeneral.add(new ColorSetting.Builder()
            .name("line-color")
            .description("Color of lines.")
            .defaultValue(new SettingColor(0, 255, 200))
            .onModuleActivated(settingColorSetting -> settingColorSetting.get().set(lineColor))
            .onChanged(settingColor -> {
                if (!lineColor.equals(settingColor)) {
                    lineColor.set(settingColor);
                    onChanged.run();
                }
            })
            .build()
        );

        sgGeneral.add(new ColorSetting.Builder()
            .name("side-color")
            .description("Color of sides.")
            .defaultValue(new SettingColor(0, 255, 200, 25))
            .onModuleActivated(settingColorSetting -> settingColorSetting.get().set(sideColor))
            .onChanged(settingColor -> {
                if (!sideColor.equals(settingColor)) {
                    sideColor.set(settingColor);
                    onChanged.run();
                }
            })
            .build()
        );

        sgTracer.add(new BoolSetting.Builder()
            .name("tracer")
            .description("If tracer line is allowed to this block.")
            .defaultValue(true)
            .onModuleActivated(booleanSetting -> booleanSetting.set(tracer))
            .onChanged(aBoolean -> {
                if (tracer != aBoolean) {
                    tracer = aBoolean;
                    onChanged.run();
                }
            })
            .build()
        );

        sgTracer.add(new ColorSetting.Builder()
            .name("tracer-color")
            .description("Color of tracer line.")
            .defaultValue(new SettingColor(0, 255, 200, 125))
            .onModuleActivated(settingColorSetting -> settingColorSetting.get().set(tracerColor))
            .onChanged(settingColor -> {
                if (!tracerColor.equals(settingColor)) {
                    tracerColor.set(settingColor);
                    onChanged.run();
                }
            })
            .build()
        );

        settings.onActivated();
        return settings;
    }

    @Override
    public boolean isChanged() {
        return changed;
    }

    public void changed() {
        changed = true;
    }

    public void tickRainbow() {
        lineColor.update();
        sideColor.update();
        tracerColor.update();
    }

    @Override
    public ESPBlockData set(ESPBlockData value) {
        shapeMode = value.shapeMode;
        lineColor.set(value.lineColor);
        sideColor.set(value.sideColor);

        tracer = value.tracer;
        tracerColor.set(value.tracerColor);

        changed = value.changed;

        return this;
    }

    @Override
    public ESPBlockData copy() {
        return new ESPBlockData(shapeMode, new SettingColor(lineColor), new SettingColor(sideColor), tracer, new SettingColor(tracerColor));
    }

    @Override
    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();

        tag.putString("shapeMode", shapeMode.name());
        tag.put("lineColor", lineColor.toTag());
        tag.put("sideColor", sideColor.toTag());

        tag.putBoolean("tracer", tracer);
        tag.put("tracerColor", tracerColor.toTag());

        tag.putBoolean("changed", changed);

        return tag;
    }

    @Override
    public ESPBlockData fromTag(CompoundTag tag) {
        shapeMode = ShapeMode.valueOf(tag.getStringOr("shapeMode", ""));
        lineColor.fromTag(tag.getCompoundOrEmpty("lineColor"));
        sideColor.fromTag(tag.getCompoundOrEmpty("sideColor"));

        tracer = tag.getBooleanOr("tracer", false);
        tracerColor.fromTag(tag.getCompoundOrEmpty("tracerColor"));

        changed = tag.getBooleanOr("changed", false);

        return this;
    }
}
