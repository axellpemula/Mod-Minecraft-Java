package com.axell.voidclient.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.voidclient.client.autopilot.AutoPilotController;

import net.minecraft.client.MinecraftClient;

/**
 * Lets the Auto Pilot own block breaking while it plays, and ignores the user's own
 * left/right clicks so they can't fight the AI (except the bot's own "hold right click" to eat).
 */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientAutoPilotMixin {
	@Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
	private void void$autoPilotBreaking(boolean breaking, CallbackInfo ci) {
		if (AutoPilotController.onHandleBlockBreaking((MinecraftClient) (Object) this)) {
			ci.cancel();
		}
	}

	@Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
	private void void$autoPilotBlockAttack(CallbackInfoReturnable<Boolean> cir) {
		if (AutoPilotController.isControlling()) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
	private void void$autoPilotBlockUse(CallbackInfo ci) {
		if (AutoPilotController.isControlling() && !AutoPilotController.isEating()) {
			ci.cancel();
		}
	}
}
