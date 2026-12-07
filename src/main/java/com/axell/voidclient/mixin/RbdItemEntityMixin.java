/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 */

package com.axell.voidclient.mixin;

import com.axell.voidclient.feature.ReturnByDeathFeature;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Return by Death: items picked up during the rewind window go back to the ground when time rewinds. */
@Mixin(ItemEntity.class)
public abstract class RbdItemEntityMixin {
	@Unique
	private ItemStack void$rbdBefore;

	@Inject(method = "playerTouch(Lnet/minecraft/world/entity/player/Player;)V", at = @At("HEAD"))
	private void void$rbdBeforePickup(Player player, CallbackInfo ci) {
		ItemEntity self = (ItemEntity) (Object) this;
		void$rbdBefore = ReturnByDeathFeature.hasAnyActiveObserver() && !com.axell.voidclient.compat.McCompat.isClient(self.level()) && !self.hasPickUpDelay()
				? self.getItem().copy() : null;
	}

	@Inject(method = "playerTouch(Lnet/minecraft/world/entity/player/Player;)V", at = @At("RETURN"))
	private void void$rbdAfterPickup(Player player, CallbackInfo ci) {
		ItemStack before = void$rbdBefore;
		void$rbdBefore = null;
		if (before == null) return;
		ItemEntity self = (ItemEntity) (Object) this;
		if (self.isRemoved() || self.getItem().getCount() < before.getCount()) {
			ReturnByDeathFeature.recordItemPickup(self, before);
		}
	}
}
