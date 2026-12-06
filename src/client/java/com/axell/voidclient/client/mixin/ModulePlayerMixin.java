/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/PlayerMixin.java
 * Only the Reach hooks.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.player.Reach;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
public abstract class ModulePlayerMixin {
	@ModifyReturnValue(method = "blockInteractionRange", at = @At("RETURN"))
	private double void$blockReach(double original) {
		Reach reach = ModuleHooks.get(Reach.class);
		return reach == null ? original : Math.max(0, original + reach.blockReach());
	}

	@ModifyReturnValue(method = "entityInteractionRange", at = @At("RETURN"))
	private double void$entityReach(double original) {
		Reach reach = ModuleHooks.get(Reach.class);
		return reach == null ? original : Math.max(0, original + reach.entityReach());
	}
}
