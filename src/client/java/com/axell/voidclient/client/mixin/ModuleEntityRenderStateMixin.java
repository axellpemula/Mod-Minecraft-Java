/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/EntityRenderStateMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.mixininterface.IEntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EntityRenderState.class)
public abstract class ModuleEntityRenderStateMixin implements IEntityRenderState {
	@Unique
	private Entity void$entity;

	@Override
	public Entity void$getEntity() {
		return void$entity;
	}

	@Override
	public void void$setEntity(Entity entity) {
		void$entity = entity;
	}
}
