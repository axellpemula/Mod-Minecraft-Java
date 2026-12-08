/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixininterface/IEntityRenderState.java
 */

package com.axell.voidclient.client.meteor.mixininterface;

import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

public interface IEntityRenderState {
    /**
     * The entity this render state was extracted from. Void: set at the end of EntityRenderer#extractRenderState
     * (ModuleEntityRendererMixin), so it is not available inside a renderer's own extractRenderState before super returns.
     */
    @Nullable
    Entity void$getEntity();

    void void$setEntity(Entity entity);
}
