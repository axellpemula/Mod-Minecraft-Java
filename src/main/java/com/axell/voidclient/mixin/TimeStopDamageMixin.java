package com.axell.voidclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.feature.TimeStopFeature;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.world.ServerWorld;

/**
 * Priority 1100 ensures WeaponDamageMixin (priority 1000) has already scaled custom weapon damage
 * before TimeStopFeature stacks the hit into its deferred time-stop damage buffer.
 */
@Mixin(value = LivingEntity.class, priority = 1100)
public abstract class TimeStopDamageMixin {
	@Inject(
			method = "damage(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/entity/damage/DamageSource;F)Z",
			at = @At("HEAD"),
			cancellable = true
	)
	private void void$handleTimeStopDamage(ServerWorld world, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (TimeStopFeature.isFlushingDeferredDamage()
				|| TimeStopFeature.isInPostResumeGraceWindow(world.getServer(), source)) {
			self.timeUntilRegen = 0;
			self.hurtTime = 0;
			return;
		}
		if (TimeStopFeature.deferDamage(world, self, source, amount)) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "takeKnockback", at = @At("HEAD"), cancellable = true)
	private void void$deferTimeStopKnockback(double strength, double x, double z, CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (!McCompat.isClient(McCompat.world(self)) && TimeStopFeature.deferKnockback(self, strength, x, z)) {
			ci.cancel();
		}
	}
}
