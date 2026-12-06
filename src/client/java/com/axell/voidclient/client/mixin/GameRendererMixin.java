package com.axell.voidclient.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
//? if >=26.1
/*import net.minecraft.client.renderer.state.level.CameraRenderState;*/
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.voidclient.client.CombatAimClientController;
import com.axell.voidclient.client.ReturnByDeathClientController;
import com.axell.voidclient.client.TimeStopClientController;
import com.axell.voidclient.client.render.SystemHologramWorldRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Inject(method = "renderLevel", at = @At("HEAD"))
	private void void$beforeRenderWorld(DeltaTracker tickCounter, CallbackInfo ci) {
		ReturnByDeathClientController.onBeforeWorldRender();
		CombatAimClientController.onBeforeWorldRender(tickCounter);
	}

	@Inject(method = "bobHurt", at = @At("HEAD"))
	//? if >=26.1 {
	/*private void void$applyDeathCollapseRoll(CameraRenderState cameraState, PoseStack matrices, CallbackInfo ci) {
	*///?} else {
	private void void$applyDeathCollapseRoll(PoseStack matrices, float tickDelta, CallbackInfo ci) {
	//?}
		float rollDeg = ReturnByDeathClientController.getDeathCameraRollDegrees()
				+ TimeStopClientController.getTemporalCameraRollDegrees();
		if (Math.abs(rollDeg) > 0.01F) {
			matrices.mulPose(Axis.ZP.rotationDegrees(rollDeg));
		}
	}

	//? if <26.1 {
	@Inject(
			method = "getFov(Lnet/minecraft/client/Camera;FZ)F",
			at = @At("RETURN"),
			cancellable = true
	)
	private void void$applyTimeStopFovWarp(
			Camera camera,
			float tickDelta,
			boolean changingFov,
			CallbackInfoReturnable<Float> cir
	) {
		float fov = cir.getReturnValueF();
		float mult = TimeStopClientController.getFovMultiplier();
		if (Math.abs(mult - 1.0F) > 0.0005F) {
			fov = Mth.clamp(fov * mult, 15.0F, 155.0F);
			cir.setReturnValue(fov);
		}
		SystemHologramWorldRenderer.setLastRenderedFov(fov, tickDelta);
	}
	//?}
}
