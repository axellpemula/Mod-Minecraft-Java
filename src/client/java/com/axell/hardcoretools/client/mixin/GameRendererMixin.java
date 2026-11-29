package com.axell.hardcoretools.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.hardcoretools.client.CombatAimClientController;
import com.axell.hardcoretools.client.ReturnByDeathClientController;
import com.axell.hardcoretools.client.TimeStopClientController;
import com.axell.hardcoretools.client.render.SystemHologramWorldRenderer;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Inject(method = "renderWorld", at = @At("HEAD"))
	private void hardcoreTools$beforeRenderWorld(RenderTickCounter tickCounter, CallbackInfo ci) {
		ReturnByDeathClientController.onBeforeWorldRender();
		CombatAimClientController.onBeforeWorldRender(tickCounter);
	}

	@Inject(method = "tiltViewWhenHurt", at = @At("HEAD"))
	private void hardcoreTools$applyDeathCollapseRoll(MatrixStack matrices, float tickDelta, CallbackInfo ci) {
		float rollDeg = ReturnByDeathClientController.getDeathCameraRollDegrees()
				+ TimeStopClientController.getTemporalCameraRollDegrees();
		if (Math.abs(rollDeg) > 0.01F) {
			matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rollDeg));
		}
	}

	@Inject(
			method = "getFov(Lnet/minecraft/client/render/Camera;FZ)F",
			at = @At("RETURN"),
			cancellable = true
	)
	private void hardcoreTools$applyTimeStopFovWarp(
			Camera camera,
			float tickDelta,
			boolean changingFov,
			CallbackInfoReturnable<Float> cir
	) {
		float fov = cir.getReturnValueF();
		float mult = TimeStopClientController.getFovMultiplier();
		if (Math.abs(mult - 1.0F) > 0.0005F) {
			fov = MathHelper.clamp(fov * mult, 15.0F, 155.0F);
			cir.setReturnValue(fov);
		}
		SystemHologramWorldRenderer.setLastRenderedFov(fov, tickDelta);
	}
}
