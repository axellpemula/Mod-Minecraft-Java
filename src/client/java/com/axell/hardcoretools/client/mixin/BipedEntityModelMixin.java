package com.axell.hardcoretools.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.hardcoretools.client.TimeStopCinematicController;

import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;

/**
 * Overlays the Time Stop "Finger Snap" / "Release" gesture on top of vanilla player animation
 * (runs after walking, item-holding and attack-swing angles have been computed).
 */
@Mixin(BipedEntityModel.class)
public abstract class BipedEntityModelMixin {
	@Inject(
			method = "setAngles(Lnet/minecraft/client/render/entity/state/BipedEntityRenderState;)V",
			at = @At("TAIL"),
			require = 0
	)
	private void hardcoreTools$applyTimeStopGesture(BipedEntityRenderState state, CallbackInfo ci) {
		if (state instanceof PlayerEntityRenderState playerState
				&& TimeStopCinematicController.hasPoseFor(playerState.id)) {
			TimeStopCinematicController.applyPose((BipedEntityModel<?>) (Object) this, playerState.id);
		}
	}
}
