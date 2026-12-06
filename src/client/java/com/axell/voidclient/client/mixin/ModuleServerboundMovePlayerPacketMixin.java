/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/ServerboundMovePlayerPacketMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.mixininterface.IServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Tags NoFall's own movement packets so it doesn't rewrite them twice. */
@Mixin(ServerboundMovePlayerPacket.class)
public abstract class ModuleServerboundMovePlayerPacketMixin implements IServerboundMovePlayerPacket {
	@Unique
	private int void$tag;

	@Override
	public void void$setTag(int tag) {
		this.void$tag = tag;
	}

	@Override
	public int void$getTag() {
		return this.void$tag;
	}
}
