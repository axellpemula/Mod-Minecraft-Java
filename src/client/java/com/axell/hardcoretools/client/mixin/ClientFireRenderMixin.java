package com.axell.hardcoretools.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.hardcoretools.client.ClientStateSnapshot;

import net.minecraft.entity.Entity;

/**
 * Suppresses client-side block-collision ignition, 3rd-person body flames, and 1st-person HUD fire overlay
 * whenever the local player has Adapted to Fire/Lava (or enabled Immortal Mode).
 */
@Mixin(Entity.class)
public abstract class ClientFireRenderMixin {
	@Inject(method = "doesRenderOnFire()Z", at = @At("HEAD"), cancellable = true)
	private void hardcoreTools$suppressAdaptedBodyFlames(CallbackInfoReturnable<Boolean> cir) {
		Entity self = (Entity) (Object) this;
		if (ClientStateSnapshot.INSTANCE.shouldSuppressFireOnClient(self)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "isOnFire()Z", at = @At("HEAD"), cancellable = true)
	private void hardcoreTools$suppressAdaptedFirstPersonFlames(CallbackInfoReturnable<Boolean> cir) {
		Entity self = (Entity) (Object) this;
		if (ClientStateSnapshot.INSTANCE.shouldSuppressFireOnClient(self)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "setFireTicks(I)V", at = @At("HEAD"), cancellable = true)
	private void hardcoreTools$suppressClientFirePrediction(int fireTicks, CallbackInfo ci) {
		if (fireTicks <= 0) {
			return;
		}
		Entity self = (Entity) (Object) this;
		if (ClientStateSnapshot.INSTANCE.shouldSuppressFireOnClient(self)) {
			ci.cancel();
		}
	}
}
