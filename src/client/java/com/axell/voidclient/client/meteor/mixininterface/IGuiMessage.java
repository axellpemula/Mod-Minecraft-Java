/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixininterface/IGuiMessage.java
 */

package com.axell.voidclient.client.meteor.mixininterface;

import com.mojang.authlib.GameProfile;

public interface IGuiMessage {
    String void$getText();

    int void$getId();

    void void$setId(int id);

    GameProfile void$getSender();

    void void$setSender(GameProfile profile);
}
