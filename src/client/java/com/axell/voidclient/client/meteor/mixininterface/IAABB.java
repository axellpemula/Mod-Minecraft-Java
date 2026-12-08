/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixininterface/IAABB.java
 */

package com.axell.voidclient.client.meteor.mixininterface;

import net.minecraft.core.BlockPos;

public interface IAABB {
    void void$expand(double v);

    void void$set(double x1, double y1, double z1, double x2, double y2, double z2);

    default void void$set(BlockPos pos) {
        void$set(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1);
    }
}
