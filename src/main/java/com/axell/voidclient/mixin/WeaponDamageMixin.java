package com.axell.voidclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.voidclient.feature.AdaptationFeature;
import com.axell.voidclient.feature.SystemQuestFeature;
import com.axell.voidclient.feature.WeaponDamageFeature;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;

@Mixin(LivingEntity.class)
public abstract class WeaponDamageMixin {
	@Inject(
			method = "canAttack(Lnet/minecraft/world/entity/LivingEntity;)Z",
			at = @At("HEAD"),
			cancellable = true
	)
	private void void$preventShadowBrainTargetingAllies(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
		if (target == null) return;
		LivingEntity self = (LivingEntity) (Object) this;
		if (self.getTags().contains(SystemQuestFeature.SHADOW_SOLDIER_TAG)) {
			if (target instanceof Player
					|| target.getTags().contains(SystemQuestFeature.SHADOW_SOLDIER_TAG)
					|| (target instanceof TamableAnimal tame && tame.isTame())) {
				cir.setReturnValue(false);
			}
		}
	}

	@Inject(
			method = "hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z",
			at = @At("HEAD"),
			cancellable = true
	)
	private void void$guardShadowFriendlyFireAndDashFall(
			ServerLevel world,
			DamageSource source,
			float amount,
			CallbackInfoReturnable<Boolean> cir
	) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self instanceof ServerPlayer sp && SystemQuestFeature.shouldCancelQuicksilverFallDamage(sp, source)) {
			cir.setReturnValue(false);
			return;
		}
		if (source != null) {
			Entity attacker = source.getEntity();
			boolean selfIsShadow = self.getTags().contains(SystemQuestFeature.SHADOW_SOLDIER_TAG);
			boolean attackerIsShadow = attacker != null && attacker.getTags().contains(SystemQuestFeature.SHADOW_SOLDIER_TAG);
			boolean selfIsPet = self instanceof TamableAnimal tame && tame.isTame();
			if ((attackerIsShadow && (self instanceof Player || selfIsShadow || selfIsPet))
					|| (selfIsShadow && attacker instanceof Player)) {
				cir.setReturnValue(false);
			}
		}
	}

	@Inject(
			method = "dropAllDeathLoot(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;)V",
			at = @At("HEAD"),
			cancellable = true
	)
	private void void$preventSummonLootDrops(ServerLevel world, DamageSource damageSource, CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self.getTags().contains(SystemQuestFeature.SHADOW_SOLDIER_TAG)
				|| self.getTags().contains("hc_penalty_stalker")) {
			ci.cancel();
		}
	}

	@ModifyVariable(
			method = "hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z",
			at = @At("HEAD"),
			ordinal = 0,
			argsOnly = true
	)
	private float void$modifyWeaponDamage(float amount, ServerLevel world, DamageSource source) {
		LivingEntity self = (LivingEntity) (Object) this;
		float modified = amount;
		if (source != null && source.getEntity() instanceof ServerPlayer player) {
			modified = WeaponDamageFeature.modifyPlayerAttackDamage(player, self, source, modified);
			modified = AdaptationFeature.modifyOutgoingAttackDamage(player, self, source, modified);
			modified = SystemQuestFeature.modifyOutgoingDamage(player, self, source, modified);
		}
		if (self instanceof ServerPlayer victim && source != null) {
			modified = AdaptationFeature.modifyIncomingDamageAndSpin(victim, source, modified);
			modified = SystemQuestFeature.modifyIncomingDamageAndTriggerUrgent(victim, source, modified);
		}
		return modified;
	}
}
