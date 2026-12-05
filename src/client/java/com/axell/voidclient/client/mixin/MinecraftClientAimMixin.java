package com.axell.voidclient.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.voidclient.client.CombatAimClientController;
import net.minecraft.client.Minecraft;

@Mixin(Minecraft.class)
public abstract class MinecraftClientAimMixin {
	@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
	private void void$handleSilentAimAttack(CallbackInfoReturnable<Boolean> cir) {
		Minecraft self = (Minecraft) (Object) this;
		Boolean handled = CombatAimClientController.handleClientDoAttack(self);
		if (handled != null) {
			cir.setReturnValue(handled);
		}
	}
}
