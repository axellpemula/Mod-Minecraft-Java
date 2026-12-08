/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/systems/accounts/AccountCache.java
 * Void: the head is a vanilla texture drawn by PlayerHeadUtils#drawHead (null until loaded).
 */

package com.axell.voidclient.client.meteor.systems.accounts;

import com.axell.voidclient.client.meteor.utils.misc.ISerializable;
import com.axell.voidclient.client.meteor.utils.misc.NbtException;
import com.axell.voidclient.client.meteor.utils.network.MeteorExecutor;
import com.axell.voidclient.client.meteor.utils.render.PlayerHeadUtils;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.util.UndashedUuid;
import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

public class AccountCache implements ISerializable<AccountCache> {
    public String username = "";
    public String uuid = "";
    private PlayerHeadUtils.Skin headTexture;
    private volatile boolean loadingHead;

    /** The downloaded skin, or null while it loads / when the account has none. */
    public PlayerHeadUtils.Skin getHeadTexture() {
        return headTexture;
    }

    public void loadHead() {
        loadHead(null);
    }

    public void loadHead(Runnable callback) {
        if (headTexture != null || uuid == null || uuid.isBlank()) {
            if (callback != null) mc.execute(callback);
            return;
        }

        if (loadingHead) return;

        loadingHead = true;

        MeteorExecutor.execute(() -> {
            UUID id;
            try {
                id = UndashedUuid.fromStringLenient(uuid);
            } catch (IllegalArgumentException e) {
                loadingHead = false;
                return;
            }
            NativeImage skin = PlayerHeadUtils.fetchSkin(id);

            mc.execute(() -> {
                if (skin != null) headTexture = PlayerHeadUtils.register(id, skin);
                loadingHead = false;
                if (callback != null) callback.run();
            });
        });
    }

    @Override
    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();

        tag.putString("username", username);
        tag.putString("uuid", uuid);

        return tag;
    }

    @Override
    public AccountCache fromTag(CompoundTag tag) {
        if (tag.getString("username").isEmpty() || tag.getString("uuid").isEmpty()) throw new NbtException();

        username = tag.getString("username").get();
        uuid = tag.getString("uuid").get();
        loadHead();

        return this;
    }
}
