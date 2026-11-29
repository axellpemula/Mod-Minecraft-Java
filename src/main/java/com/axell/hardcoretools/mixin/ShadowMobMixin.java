package com.axell.hardcoretools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.hardcoretools.feature.SystemQuestFeature;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;

@Mixin(MobEntity.class)
public abstract class ShadowMobMixin {
	@Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
	private void hardcoreTools$preventShadowFriendlyTarget(LivingEntity target, CallbackInfo ci) {
		if (target == null) {
			return;
		}
		MobEntity self = (MobEntity) (Object) this;
		if (self.getCommandTags().contains(SystemQuestFeature.SHADOW_SOLDIER_TAG)) {
			if (target instanceof PlayerEntity
					|| target.getCommandTags().contains(SystemQuestFeature.SHADOW_SOLDIER_TAG)
					|| (target instanceof TameableEntity tame && tame.isTamed())) {
				ci.cancel();
			}
		}
	}

	@Inject(method = "isAffectedByDaylight", at = @At("HEAD"), cancellable = true)
	private void hardcoreTools$preventShadowDaylightBurn(CallbackInfoReturnable<Boolean> cir) {
		MobEntity self = (MobEntity) (Object) this;
		if (self.getCommandTags().contains(SystemQuestFeature.SHADOW_SOLDIER_TAG)) {
			cir.setReturnValue(false);
		}
	}
}
