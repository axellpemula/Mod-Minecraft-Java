/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 */

package com.axell.voidclient.mixin;

import com.axell.voidclient.feature.ReturnByDeathFeature;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.OptionalInt;

/** Return by Death: container contents around the player before a container menu can change them. */
@Mixin(ServerPlayer.class)
public abstract class RbdServerPlayerMixin {
	@Inject(method = "openMenu(Lnet/minecraft/world/MenuProvider;)Ljava/util/OptionalInt;", at = @At("HEAD"))
	private void void$rbdSnapshotContainers(MenuProvider provider, CallbackInfoReturnable<OptionalInt> cir) {
		if (provider != null && ReturnByDeathFeature.hasAnyActiveObserver()) {
			ReturnByDeathFeature.recordContainersNear((ServerPlayer) (Object) this);
		}
	}
}
