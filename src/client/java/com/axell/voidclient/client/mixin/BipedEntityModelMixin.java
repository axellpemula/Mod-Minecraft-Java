package com.axell.voidclient.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.voidclient.client.TimeStopCinematicController;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

/**
 * Overlays the Time Stop "Finger Snap" / "Release" gesture on top of vanilla player animation
 * (runs after walking, item-holding and attack-swing angles have been computed).
 */
@Mixin(HumanoidModel.class)
public abstract class BipedEntityModelMixin {
	@Inject(
			method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V",
			at = @At("TAIL"),
			require = 0
	)
	private void void$applyTimeStopGesture(HumanoidRenderState state, CallbackInfo ci) {
		if (state instanceof AvatarRenderState playerState
				&& TimeStopCinematicController.hasPoseFor(playerState.id)) {
			TimeStopCinematicController.applyPose((HumanoidModel<?>) (Object) this, playerState.id);
		}
	}
}
