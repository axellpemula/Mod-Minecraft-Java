/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/ClientboundExplodePacketMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.mixininterface.IClientboundExplodePacket;
import java.util.Optional;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;

/** Lets Velocity scale explosion knockback. */
@Mixin(ClientboundExplodePacket.class)
public abstract class ModuleClientboundExplodePacketMixin implements IClientboundExplodePacket {
	@Shadow @Final @Mutable private Optional<Vec3> playerKnockback;

	@Override
	public void void$setVelocityX(float velocity) {
		Vec3 kb = playerKnockback.orElse(Vec3.ZERO);
		playerKnockback = Optional.of(new Vec3(velocity, kb.y, kb.z));
	}

	@Override
	public void void$setVelocityY(float velocity) {
		Vec3 kb = playerKnockback.orElse(Vec3.ZERO);
		playerKnockback = Optional.of(new Vec3(kb.x, velocity, kb.z));
	}

	@Override
	public void void$setVelocityZ(float velocity) {
		Vec3 kb = playerKnockback.orElse(Vec3.ZERO);
		playerKnockback = Optional.of(new Vec3(kb.x, kb.y, velocity));
	}
}
