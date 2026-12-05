package com.axell.voidclient.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.voidclient.client.autopilot.AutoPilotController;
import com.axell.voidclient.client.autopilot.Hands;

import net.minecraft.client.MinecraftClient;

/**
 * While the Auto Pilot plays, vanilla input handling stays in charge: the bot holds / taps the
 * real attack & use keys and vanilla does the breaking, hitting and placing. This mixin only
 * makes sure the <i>user's</i> mouse can't fight the bot:
 * <ul>
 *   <li>block breaking follows the bot's held attack key (and not the cursor-lock state, so it
 *       keeps mining while the window is unfocused);</li>
 *   <li>left / right clicks that the bot didn't make are ignored.</li>
 * </ul>
 */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientAutoPilotMixin {
	@ModifyVariable(method = "handleBlockBreaking", at = @At("HEAD"), argsOnly = true)
	private boolean void$autoPilotBreaking(boolean breaking) {
		if (AutoPilotController.isControlling()) {
			MinecraftClient client = (MinecraftClient) (Object) this;
			return Hands.isMining() && client.currentScreen == null;
		}
		return breaking;
	}

	@Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
	private void void$autoPilotAttackGate(CallbackInfoReturnable<Boolean> cir) {
		if (AutoPilotController.isControlling() && !Hands.consumeBotAttack()) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
	private void void$autoPilotUseGate(CallbackInfo ci) {
		if (AutoPilotController.isControlling() && !Hands.consumeBotUse()) {
			ci.cancel();
		}
	}
}
