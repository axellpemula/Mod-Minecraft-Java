package com.axell.hardcoretools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.hardcoretools.feature.AdaptationFeature;
import com.axell.hardcoretools.feature.ReturnByDeathFeature;
import com.axell.hardcoretools.state.HardcoreStateManager;
import com.axell.hardcoretools.state.PlayerProfile;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

/**
 * Runs at priority 900 (strictly BEFORE {@link WeaponDamageMixin} at default 1000) so fully Adapted hits
 * cancel {@code LivingEntity#damage} right at line 1 — preventing all knockback, hurt camera tilt,
 * red hurt flash, shield/armor wear, and fire ignition while triggering the authentic Wheel nullify reaction.
 */
@Mixin(value = LivingEntity.class, priority = 900)
public abstract class AdaptationCombatMixin {
	@Inject(
			method = "damage(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/entity/damage/DamageSource;F)Z",
			at = @At("HEAD"),
			cancellable = true
	)
	private void hardcoreTools$interceptAdaptedDamage(
			ServerWorld world,
			DamageSource source,
			float amount,
			CallbackInfoReturnable<Boolean> cir
	) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (!(self instanceof ServerPlayerEntity player) || source == null) {
			return;
		}
		PlayerProfile profile = HardcoreStateManager.getProfile(player);
		if (profile.immortal || ReturnByDeathFeature.isProtectedOrRewinding(player)) {
			player.extinguish();
			player.setFireTicks(0);
			player.fallDistance = 0.0;
			cir.setReturnValue(false);
			return;
		}
		if (AdaptationFeature.tryInterceptAdaptedDamage(player, world, source, amount)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "takeKnockback(DDD)V", at = @At("HEAD"), cancellable = true)
	private void hardcoreTools$suppressAdaptedKnockback(
			double strength,
			double x,
			double z,
			CallbackInfo ci
	) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self instanceof ServerPlayerEntity player && AdaptationFeature.shouldSuppressKnockback(player)) {
			ci.cancel();
		}
	}

	@ModifyVariable(method = "heal(F)V", at = @At("HEAD"), ordinal = 0, argsOnly = true)
	private float hardcoreTools$applyAdaptationWoundHealCut(float amount) {
		LivingEntity self = (LivingEntity) (Object) this;
		return AdaptationFeature.modifyEntityHealing(self, amount);
	}
}
