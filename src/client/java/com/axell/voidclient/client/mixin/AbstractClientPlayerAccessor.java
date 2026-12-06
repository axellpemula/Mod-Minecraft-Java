/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/AbstractClientPlayerAccessor.java
 */

package com.axell.voidclient.client.mixin;

import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** FakePlayerEntity (PopChams ghosts): borrows the local player's tab entry for the skin. */
@Mixin(AbstractClientPlayer.class)
public interface AbstractClientPlayerAccessor {
	@Accessor("playerInfo")
	void void$setPlayerInfo(PlayerInfo entry);
}
