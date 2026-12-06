package com.axell.voidclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.voidclient.feature.AdaptationFeature;
import com.axell.voidclient.feature.ReturnByDeathFeature;
import com.axell.voidclient.state.VoidStateManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import com.axell.voidclient.state.PlayerProfile;

/**
 * Runs at priority 900 (strictly BEFORE {@link WeaponDamageMixin} at default 1000) so fully Adapted hits
 * cancel {@code LivingEntity#damage} right at line 1 — preventing all knockback, hurt camera tilt,
 * red hurt flash, shield/armor wear, and fire ignition while triggering the authentic Wheel nullify reaction.
 */
@Mixin(value = LivingEntity.class, priority = 900)
public abstract class AdaptationCombatMixin {
	@Inject(
			method = "hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z",
			at = @At("HEAD"),
			cancellable = true
	)
	private void void$interceptAdaptedDamage(
			ServerLevel world,
			DamageSource source,
			float amount,
			CallbackInfoReturnable<Boolean> cir
	) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (!(self instanceof ServerPlayer player) || source == null) {
			return;
		}
		PlayerProfile profile = VoidStateManager.getProfile(player);
		if (profile.immortal || ReturnByDeathFeature.isProtectedOrRewinding(player)) {
			player.clearFire();
			player.setRemainingFireTicks(0);
			player.fallDistance = 0.0;
			cir.setReturnValue(false);
			return;
		}
		if (AdaptationFeature.tryInterceptAdaptedDamage(player, world, source, amount)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "knockback(DDD)V", at = @At("HEAD"), cancellable = true)
	private void void$suppressAdaptedKnockback(
			double strength,
			double x,
			double z,
			CallbackInfo ci
	) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self instanceof ServerPlayer player && AdaptationFeature.shouldSuppressKnockback(player)) {
			ci.cancel();
		}
	}

	@ModifyVariable(method = "heal(F)V", at = @At("HEAD"), ordinal = 0, argsOnly = true)
	private float void$applyAdaptationWoundHealCut(float amount) {
		LivingEntity self = (LivingEntity) (Object) this;
		return AdaptationFeature.modifyEntityHealing(self, amount);
	}
}
