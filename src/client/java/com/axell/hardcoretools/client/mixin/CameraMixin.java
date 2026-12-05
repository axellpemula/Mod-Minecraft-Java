package com.axell.hardcoretools.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.hardcoretools.client.ReturnByDeathClientController;
import com.axell.hardcoretools.client.SystemQuestClientController;
import com.axell.hardcoretools.client.TimeStopCinematicController;

import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;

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
	private boolean hardcoreTools$applyingFraming = false;

	@Inject(method = "setRotation", at = @At("TAIL"))
	private void hardcoreTools$applyDeathFraming(float yaw, float pitch, CallbackInfo ci) {
		if (this.hardcoreTools$applyingFraming) {
			return;
		}
		this.hardcoreTools$applyingFraming = true;
		try {
			ReturnByDeathClientController.applyDeathCameraRotation((Camera) (Object) this);
		} finally {
			this.hardcoreTools$applyingFraming = false;
		}
	}

	@Inject(
			method = "update(Lnet/minecraft/world/World;Lnet/minecraft/entity/Entity;ZZF)V",
			at = @At("TAIL")
	)
	private void hardcoreTools$applySystemHologramOrbit(
			World area,
			Entity focusedEntity,
			boolean thirdPerson,
			boolean inverseView,
			float tickProgress,
			CallbackInfo ci
	) {
		if (ReturnByDeathClientController.isActive()) {
			return;
		}
		this.hardcoreTools$applyingFraming = true;
		try {
			// Time Stop cinematic orbit owns the camera while it plays; otherwise System Quest orbit.
			if (!TimeStopCinematicController.applyCamera((Camera) (Object) this, tickProgress)) {
				SystemQuestClientController.applyCameraOrbit((Camera) (Object) this, thirdPerson, tickProgress);
			}
		} finally {
			this.hardcoreTools$applyingFraming = false;
		}
	}
}
