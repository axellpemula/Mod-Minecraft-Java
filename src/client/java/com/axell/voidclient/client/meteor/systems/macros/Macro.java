/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/systems/macros/Macro.java
 * Void: the Starscript templates are compiled on every run (no dirty tracking).
 */

package com.axell.voidclient.client.meteor.systems.macros;

import com.axell.voidclient.client.meteor.settings.*;
import com.axell.voidclient.client.meteor.utils.misc.ISerializable;
import com.axell.voidclient.client.meteor.utils.misc.Keybind;
import com.axell.voidclient.client.meteor.utils.player.ChatUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

public class Macro implements ISerializable<Macro> {
    public final Settings settings = new Settings();

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    public Setting<String> name = sgGeneral.add(new StringSetting.Builder()
        .name("name")
        .description("The name of the macro.")
        .build()
    );

    public Setting<List<String>> messages = sgGeneral.add(new StringListSetting.Builder()
        .name("messages")
        .description("The messages for the macro to send.")
        .build()
    );

    public Setting<Keybind> keybind = sgGeneral.add(new KeybindSetting.Builder()
        .name("keybind")
        .description("The bind to run the macro.")
        .build()
    );


    public Macro() {
    }

    public Macro(Tag tag) {
        fromTag((CompoundTag) tag);
    }

    public boolean onAction(boolean isKey, int value, int modifiers) {
        if (!keybind.get().matches(isKey, value, modifiers) || mc.screen != null) return false;
        return onAction();
    }

    public boolean onAction() {
        for (String text : messages.get()) {
            if (text == null || text.isBlank()) continue;
            org.meteordev.starscript.Script script = com.axell.voidclient.client.meteor.utils.misc.MeteorStarscript.compile(text);
            if (script == null) continue;

            String message = com.axell.voidclient.client.meteor.utils.misc.MeteorStarscript.run(script);
            if (message != null) ChatUtils.sendPlayerMsg(message, false);
        }
        return true;
    }

    @Override
    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();

        tag.put("settings", settings.toTag());

        return tag;
    }

    @Override
    public Macro fromTag(CompoundTag tag) {
        if (tag.contains("settings")) {
            settings.fromTag(tag.getCompoundOrEmpty("settings"));
        }

        return this;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Macro macro = (Macro) o;
        return Objects.equals(macro.name.get(), this.name.get());
    }
}
