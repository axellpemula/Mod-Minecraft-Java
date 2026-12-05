package com.axell.voidclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.voidclient.feature.AdaptationFeature;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * Prevents Fire, Soul Fire, Campfire, Lava, and Fire-Aspect attacks from ever igniting or keeping
 * {@code fireTicks > 0} on a player who has adapted to Fire/Lava (or enabled Immortal mode).
 */
@Mixin(Entity.class)
public abstract class AdaptationFireMixin {
	@Shadow
	public abstract int getRemainingFireTicks();

	@Shadow
	public abstract void setRemainingFireTicks(int fireTicks);

	@Inject(method = "setRemainingFireTicks(I)V", at = @At("HEAD"), cancellable = true)
	private void void$blockAdaptedIgnition(int fireTicks, CallbackInfo ci) {
		if (fireTicks <= 0) {
			return;
		}
		Entity self = (Entity) (Object) this;
		if (self instanceof ServerPlayer player && AdaptationFeature.isPlayerFireAdapted(player)) {
			if (this.getRemainingFireTicks() > 0) {
				this.setRemainingFireTicks(0);
			}
			ci.cancel();
		}
	}

	@Inject(method = "lavaHurt()V", at = @At("HEAD"), cancellable = true)
	private void void$blockLavaIgnition(CallbackInfo ci) {
		Entity self = (Entity) (Object) this;
		if (self instanceof ServerPlayer player && AdaptationFeature.isPlayerFireAdapted(player)) {
			if (this.getRemainingFireTicks() > 0) {
				this.setRemainingFireTicks(0);
			}
			ci.cancel();
		}
	}

	@Inject(method = "isOnFire()Z", at = @At("HEAD"), cancellable = true)
	private void void$hideAdaptedServerFireFlag(CallbackInfoReturnable<Boolean> cir) {
		Entity self = (Entity) (Object) this;
		if (self instanceof ServerPlayer player && AdaptationFeature.isPlayerFireAdapted(player)) {
			cir.setReturnValue(false);
		}
	}
}
