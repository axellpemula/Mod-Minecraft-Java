/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/GuiMessageVisibleMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.mixininterface.IGuiMessageVisible;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(GuiMessage.Line.class)
public abstract class ModuleBetterChatGuiMessageLineMixin implements IGuiMessageVisible {
    @Unique
    private int void$id;
    @Unique
    private GameProfile void$sender;
    @Unique
    private boolean void$startOfEntry;

    @Override
    public String void$getText() {
        StringBuilder sb = new StringBuilder();

        ((GuiMessage.Line) (Object) this).content().accept((index, style, codePoint) -> {
            sb.appendCodePoint(codePoint);
            return true;
        });

        return sb.toString();
    }

    @Override
    public int void$getId() {
        return void$id;
    }

    @Override
    public void void$setId(int id) {
        void$id = id;
    }

    @Override
    public GameProfile void$getSender() {
        return void$sender;
    }

    @Override
    public void void$setSender(GameProfile profile) {
        void$sender = profile;
    }

    @Override
    public boolean void$isStartOfEntry() {
        return void$startOfEntry;
    }

    @Override
    public void void$setStartOfEntry(boolean start) {
        void$startOfEntry = start;
    }
}
