/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/GuiMessageMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.mixininterface.IGuiMessage;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(GuiMessage.class)
public abstract class ModuleBetterChatGuiMessageMixin implements IGuiMessage {
    @Unique
    private int void$id;
    @Unique
    private GameProfile void$sender;

    @Override
    public String void$getText() {
        return ((GuiMessage) (Object) this).content().getString();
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
}
