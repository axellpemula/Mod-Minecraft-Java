package com.axell.voidclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.voidclient.feature.ReturnByDeathFeature;
import net.minecraft.world.entity.monster.Creeper;

@Mixin(Creeper.class)
public abstract class CreeperEntityMixin {
	@Inject(method = "explodeCreeper", at = @At("HEAD"))
	private void void$captureCreeperBeforeExplosion(CallbackInfo ci) {
		ReturnByDeathFeature.recordCreeperPreExplosion((Creeper) (Object) this);
	}
}
