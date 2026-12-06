package com.axell.voidclient.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.voidclient.client.ReturnByDeathClientController;
import com.axell.voidclient.client.SystemQuestClientController;
import com.axell.voidclient.client.TimeStopCinematicController;
import com.axell.voidclient.client.TimeStopClientController;
import com.axell.voidclient.client.render.SystemHologramWorldRenderer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/**
 * Applies the Return by Death "soul leaving the body" framing AFTER vanilla has already
 * resolved the third-person camera. Doing it here (instead of teleporting the player entity
 * every frame) keeps the camera perfectly smooth — no more judder.
 * <p>
 * A re-entrancy guard is required because this callback re-invokes Camera#setRotation.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Unique
	private boolean void$applyingFraming = false;

	@Inject(method = "setRotation", at = @At("TAIL"))
	private void void$applyDeathFraming(float yaw, float pitch, CallbackInfo ci) {
		if (this.void$applyingFraming) {
			return;
		}
		this.void$applyingFraming = true;
		try {
			ReturnByDeathClientController.applyDeathCameraRotation((Camera) (Object) this);
		} finally {
			this.void$applyingFraming = false;
		}
	}

	//? if >=26.1 {
	/*// 26.1: Camera#setup became update(DeltaTracker) -> alignWithEntity(partialTicks).
	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void void$applySystemHologramOrbit(float tickProgress, CallbackInfo ci) {
		boolean thirdPerson = !Minecraft.getInstance().options.getCameraType().isFirstPerson();
	*///?} else {
	@Inject(
			method = "setup(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;ZZF)V",
			at = @At("TAIL")
	)
	private void void$applySystemHologramOrbit(
			Level area,
			Entity focusedEntity,
			boolean thirdPerson,
			boolean inverseView,
			float tickProgress,
			CallbackInfo ci
	) {
	//?}
		if (ReturnByDeathClientController.isActive()) {
			return;
		}
		this.void$applyingFraming = true;
		try {
			// Time Stop cinematic orbit owns the camera while it plays; otherwise System Quest orbit.
			if (!TimeStopCinematicController.applyCamera((Camera) (Object) this, tickProgress)) {
				SystemQuestClientController.applyCameraOrbit((Camera) (Object) this, thirdPerson, tickProgress);
			}
		} finally {
			this.void$applyingFraming = false;
		}
	}

	//? if >=26.1 {
	/*// 26.1: the world FOV is computed by Camera#calculateFov (GameRenderer#getFov is gone).
	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void void$applyTimeStopFovWarp(float tickDelta, CallbackInfoReturnable<Float> cir) {
		float fov = cir.getReturnValueF();
		float mult = TimeStopClientController.getFovMultiplier();
		if (Math.abs(mult - 1.0F) > 0.0005F) {
			fov = Mth.clamp(fov * mult, 15.0F, 155.0F);
			cir.setReturnValue(fov);
		}
		SystemHologramWorldRenderer.setLastRenderedFov(fov, tickDelta);
	}
	*///?}
}
