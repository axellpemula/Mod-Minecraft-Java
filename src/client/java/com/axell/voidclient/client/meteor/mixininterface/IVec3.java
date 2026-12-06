/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixininterface/IVec3.java
 */

package com.axell.voidclient.client.meteor.mixininterface;

import net.minecraft.core.Vec3i;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

@SuppressWarnings("UnusedReturnValue")
public interface IVec3 {
    Vec3 void$set(double x, double y, double z);

    default Vec3 void$set(Vec3i vec) {
        return void$set(vec.getX(), vec.getY(), vec.getZ());
    }

    default Vec3 void$set(Vector3d vec) {
        return void$set(vec.x, vec.y, vec.z);
    }

    default Vec3 void$set(Vec3 pos) {
        return void$set(pos.x, pos.y, pos.z);
    }

    Vec3 void$setXZ(double x, double z);

    Vec3 void$setY(double y);
}
