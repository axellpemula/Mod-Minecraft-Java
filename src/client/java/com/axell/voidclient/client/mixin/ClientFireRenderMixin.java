package com.axell.voidclient.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.voidclient.client.ClientStateSnapshot;
import net.minecraft.world.entity.Entity;

/**
 * Suppresses client-side block-collision ignition, 3rd-person body flames, and 1st-person HUD fire overlay
 * whenever the local player has Adapted to Fire/Lava (or enabled Immortal Mode).
 */
@Mixin(Entity.class)
public abstract class ClientFireRenderMixin {
	@Inject(method = "displayFireAnimation()Z", at = @At("HEAD"), cancellable = true)
	private void void$suppressAdaptedBodyFlames(CallbackInfoReturnable<Boolean> cir) {
		Entity self = (Entity) (Object) this;
		if (ClientStateSnapshot.INSTANCE.shouldSuppressFireOnClient(self)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "isOnFire()Z", at = @At("HEAD"), cancellable = true)
	private void void$suppressAdaptedFirstPersonFlames(CallbackInfoReturnable<Boolean> cir) {
		Entity self = (Entity) (Object) this;
		if (ClientStateSnapshot.INSTANCE.shouldSuppressFireOnClient(self)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "setRemainingFireTicks(I)V", at = @At("HEAD"), cancellable = true)
	private void void$suppressClientFirePrediction(int fireTicks, CallbackInfo ci) {
		if (fireTicks <= 0) {
			return;
		}
		Entity self = (Entity) (Object) this;
		if (ClientStateSnapshot.INSTANCE.shouldSuppressFireOnClient(self)) {
			ci.cancel();
		}
	}
}
