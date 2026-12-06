/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixininterface/IGuiMessageVisible.java
 */

package com.axell.voidclient.client.meteor.mixininterface;

public interface IGuiMessageVisible extends IGuiMessage {
    boolean void$isStartOfEntry();

    void void$setStartOfEntry(boolean start);
}
