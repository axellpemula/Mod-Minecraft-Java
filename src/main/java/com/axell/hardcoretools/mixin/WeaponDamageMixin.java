package com.axell.hardcoretools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.axell.hardcoretools.feature.AdaptationFeature;
import com.axell.hardcoretools.feature.SystemQuestFeature;
import com.axell.hardcoretools.feature.WeaponDamageFeature;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

@Mixin(LivingEntity.class)
public abstract class WeaponDamageMixin {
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
