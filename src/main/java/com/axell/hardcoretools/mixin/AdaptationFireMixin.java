package com.axell.hardcoretools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.hardcoretools.feature.AdaptationFeature;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Prevents Fire, Soul Fire, Campfire, Lava, and Fire-Aspect attacks from ever igniting or keeping
 * {@code fireTicks > 0} on a player who has adapted to Fire/Lava (or enabled Immortal mode).
 */
@Mixin(Entity.class)
public abstract class AdaptationFireMixin {
	@Shadow
	public abstract int getFireTicks();

	@Shadow
	public abstract void setFireTicks(int fireTicks);

	@Inject(method = "setFireTicks(I)V", at = @At("HEAD"), cancellable = true)
	private void hardcoreTools$blockAdaptedIgnition(int fireTicks, CallbackInfo ci) {
		if (fireTicks <= 0) {
			return;
		}
		Entity self = (Entity) (Object) this;
		if (self instanceof ServerPlayerEntity player && AdaptationFeature.isPlayerFireAdapted(player)) {
			if (this.getFireTicks() > 0) {
				this.setFireTicks(0);
			}
			ci.cancel();
		}
	}

	@Inject(method = "setOnFireFromLava()V", at = @At("HEAD"), cancellable = true)
	private void hardcoreTools$blockLavaIgnition(CallbackInfo ci) {
		Entity self = (Entity) (Object) this;
		if (self instanceof ServerPlayerEntity player && AdaptationFeature.isPlayerFireAdapted(player)) {
			if (this.getFireTicks() > 0) {
				this.setFireTicks(0);
			}
			ci.cancel();
		}
	}

	@Inject(method = "isOnFire()Z", at = @At("HEAD"), cancellable = true)
	private void hardcoreTools$hideAdaptedServerFireFlag(CallbackInfoReturnable<Boolean> cir) {
		Entity self = (Entity) (Object) this;
		if (self instanceof ServerPlayerEntity player && AdaptationFeature.isPlayerFireAdapted(player)) {
			cir.setReturnValue(false);
		}
	}
}
