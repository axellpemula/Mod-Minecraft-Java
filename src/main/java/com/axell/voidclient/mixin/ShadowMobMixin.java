package com.axell.voidclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.voidclient.feature.SystemQuestFeature;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;

@Mixin(Mob.class)
public abstract class ShadowMobMixin {
	@Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
	private void void$preventShadowFriendlyTarget(LivingEntity target, CallbackInfo ci) {
		if (target == null) {
			return;
		}
		Mob self = (Mob) (Object) this;
		if (self.getTags().contains(SystemQuestFeature.SHADOW_SOLDIER_TAG)) {
			if (target instanceof Player
					|| target.getTags().contains(SystemQuestFeature.SHADOW_SOLDIER_TAG)
					|| (target instanceof TamableAnimal tame && tame.isTame())) {
				ci.cancel();
			}
		}
	}

	@Inject(method = "isSunBurnTick", at = @At("HEAD"), cancellable = true)
	private void void$preventShadowDaylightBurn(CallbackInfoReturnable<Boolean> cir) {
		Mob self = (Mob) (Object) this;
		if (self.getTags().contains(SystemQuestFeature.SHADOW_SOLDIER_TAG)) {
			cir.setReturnValue(false);
		}
	}
}
