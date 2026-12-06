package com.axell.voidclient.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.voidclient.client.ReturnByDeathClientController;
import com.axell.voidclient.client.SystemQuestClientController;
import com.axell.voidclient.client.TimeStopCinematicController;
import net.minecraft.client.Camera;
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
}
