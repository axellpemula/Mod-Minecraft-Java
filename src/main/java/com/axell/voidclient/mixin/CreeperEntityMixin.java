package com.axell.voidclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.voidclient.feature.ReturnByDeathFeature;

import net.minecraft.entity.mob.CreeperEntity;

@Mixin(CreeperEntity.class)
public abstract class CreeperEntityMixin {
	@Inject(method = "explode", at = @At("HEAD"))
	private void void$captureCreeperBeforeExplosion(CallbackInfo ci) {
		ReturnByDeathFeature.recordCreeperPreExplosion((CreeperEntity) (Object) this);
	}
}
