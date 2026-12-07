/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 */

package com.axell.voidclient.mixin;

import com.axell.voidclient.feature.ReturnByDeathFeature;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Return by Death: entities added to the world (not loaded from disk) during the rewind window. */
@Mixin(ServerLevel.class)
public abstract class RbdServerLevelMixin {
	@Inject(method = "addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z", at = @At("RETURN"))
	private void void$rbdRecordSpawn(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ() && ReturnByDeathFeature.hasAnyActiveObserver()) {
			ReturnByDeathFeature.recordEntitySpawn((ServerLevel) (Object) this, entity);
		}
	}
}
