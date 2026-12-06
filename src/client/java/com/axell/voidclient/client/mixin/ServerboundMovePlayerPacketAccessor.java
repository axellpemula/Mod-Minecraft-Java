/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/ServerboundMovePlayerPacketAccessor.java
 * Only the onGround setter (AntiHunger).
 */

package com.axell.voidclient.client.mixin;

import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ServerboundMovePlayerPacket.class)
public interface ServerboundMovePlayerPacketAccessor {
	@Mutable
	@Accessor("onGround")
	void void$setOnGround(boolean onGround);

	/** Flight / Jesus anti-kick (Meteor's ServerboundMovePlayerPacketAccessor). */
	@Mutable
	@Accessor("y")
	void void$setY(double y);
}
