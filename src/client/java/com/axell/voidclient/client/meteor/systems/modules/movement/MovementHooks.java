/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/EntityFluidInteractionMixin.java
 * Shared bodies of movement mixin hooks that exist in different vanilla classes per version
 * (mixins can't call each other, so the logic lives outside the mixin package).
 */

package com.axell.voidclient.client.meteor.systems.modules.movement;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import net.minecraft.world.phys.Vec3;

public final class MovementHooks {
    private MovementHooks() {
    }

    /** Velocity "liquids": scales the fluid current pushing the local player. */
    public static Vec3 velocityFluidFlow(Vec3 flow) {
        Velocity velocity = ModuleHooks.get(Velocity.class);
        if (velocity != null && velocity.isActive() && velocity.liquids.get()) {
            double h = velocity.getHorizontal(velocity.liquidsHorizontal);
            double v = velocity.getVertical(velocity.liquidsVertical);
            flow = flow.multiply(h, v, h);
        }

        return flow;
    }

    /** NoSlow "hunger": the food threshold for sprinting (6) becomes -1. */
    public static float sprintFoodThreshold(float constant) {
        NoSlow noSlow = ModuleHooks.get(NoSlow.class);
        return noSlow != null && noSlow.hunger() ? -1 : constant;
    }
}
