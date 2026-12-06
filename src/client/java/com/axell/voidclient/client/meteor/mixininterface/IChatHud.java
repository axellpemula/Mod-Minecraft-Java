/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixininterface/IChatHud.java
 */

package com.axell.voidclient.client.meteor.mixininterface;

import net.minecraft.network.chat.Component;

public interface IChatHud {
    void void$add(Component message, int id);
}
