package com.axell.hardcoretools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.hardcoretools.feature.AdaptationFeature;
import com.axell.hardcoretools.feature.SystemQuestFeature;
import com.axell.hardcoretools.feature.WeaponDamageFeature;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

@Mixin(LivingEntity.class)
public abstract class WeaponDamageMixin {
	@Inject(
			method = "canTarget(Lnet/minecraft/entity/LivingEntity;)Z",
			at = @At("HEAD"),
			cancellable = true
	)
	private void hardcoreTools$preventShadowBrainTargetingAllies(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
		if (target == null) return;
		LivingEntity self = (LivingEntity) (Object) this;
		if (self.getCommandTags().contains(SystemQuestFeature.SHADOW_SOLDIER_TAG)) {
			if (target instanceof PlayerEntity
					|| target.getCommandTags().contains(SystemQuestFeature.SHADOW_SOLDIER_TAG)
					|| (target instanceof TameableEntity tame && tame.isTamed())) {
				cir.setReturnValue(false);
			}
		}
	}

	@Inject(
			method = "damage(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/entity/damage/DamageSource;F)Z",
			at = @At("HEAD"),
			cancellable = true
	)
	private void hardcoreTools$guardShadowFriendlyFireAndDashFall(
			ServerWorld world,
			DamageSource source,
			float amount,
			CallbackInfoReturnable<Boolean> cir
	) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self instanceof ServerPlayerEntity sp && SystemQuestFeature.shouldCancelQuicksilverFallDamage(sp, source)) {
			cir.setReturnValue(false);
			return;
		}
		if (source != null) {
			Entity attacker = source.getAttacker();
			boolean selfIsShadow = self.getCommandTags().contains(SystemQuestFeature.SHADOW_SOLDIER_TAG);
			boolean attackerIsShadow = attacker != null && attacker.getCommandTags().contains(SystemQuestFeature.SHADOW_SOLDIER_TAG);
			boolean selfIsPet = self instanceof TameableEntity tame && tame.isTamed();
			if ((attackerIsShadow && (self instanceof PlayerEntity || selfIsShadow || selfIsPet))
					|| (selfIsShadow && attacker instanceof PlayerEntity)) {
				cir.setReturnValue(false);
			}
		}
	}

	@Inject(
			method = "drop(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/entity/damage/DamageSource;)V",
			at = @At("HEAD"),
			cancellable = true
	)
	private void hardcoreTools$preventSummonLootDrops(ServerWorld world, DamageSource damageSource, CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self.getCommandTags().contains(SystemQuestFeature.SHADOW_SOLDIER_TAG)
				|| self.getCommandTags().contains("hc_penalty_stalker")) {
			ci.cancel();
		}
	}

	@ModifyVariable(
			method = "damage(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/entity/damage/DamageSource;F)Z",
			at = @At("HEAD"),
			ordinal = 0,
			argsOnly = true
	)
	private float hardcoreTools$modifyWeaponDamage(float amount, ServerWorld world, DamageSource source) {
		LivingEntity self = (LivingEntity) (Object) this;
		float modified = amount;
		if (source != null && source.getAttacker() instanceof ServerPlayerEntity player) {
			modified = WeaponDamageFeature.modifyPlayerAttackDamage(player, self, source, modified);
			modified = AdaptationFeature.modifyOutgoingAttackDamage(player, self, source, modified);
			modified = SystemQuestFeature.modifyOutgoingDamage(player, self, source, modified);
		}
		if (self instanceof ServerPlayerEntity victim && source != null) {
			modified = AdaptationFeature.modifyIncomingDamageAndSpin(victim, source, modified);
			modified = SystemQuestFeature.modifyIncomingDamageAndTriggerUrgent(victim, source, modified);
		}
		return modified;
	}
}
