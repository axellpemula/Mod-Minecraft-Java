/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/ClientLevelMixin.java
 * Only EntityAddedEvent / EntityRemovedEvent.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.entity.EntityAddedEvent;
import com.axell.voidclient.client.meteor.events.entity.EntityRemovedEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public abstract class ModuleEntityEventsClientLevelMixin {
	@Shadow
	public abstract @Nullable Entity getEntity(int id);

	@Inject(method = "addEntity", at = @At("TAIL"))
	private void void$onAddEntity(Entity entity, CallbackInfo ci) {
		if (entity != null && VoidCore.EVENT_BUS != null) VoidCore.EVENT_BUS.post(EntityAddedEvent.get(entity));
	}

	@Inject(method = "removeEntity", at = @At("HEAD"))
	private void void$onRemoveEntity(int id, Entity.RemovalReason reason, CallbackInfo ci) {
		Entity entity = getEntity(id);
		if (entity != null && VoidCore.EVENT_BUS != null) VoidCore.EVENT_BUS.post(EntityRemovedEvent.get(entity));
	}
}
