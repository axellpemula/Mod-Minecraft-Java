package com.axell.hardcoretools.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.hardcoretools.client.TimeStopCinematicController;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;

/**
 * Freezes mouse look for the local player during the Time Stop cinematic so the camera can
 * hand back to first person exactly where it started (no snap/jump at the end).
 */
@Mixin(Entity.class)
public abstract class EntityLookLockMixin {
	@Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true, require = 0)
	private void hardcoreTools$freezeLookDuringCinematic(double cursorDeltaX, double cursorDeltaY, CallbackInfo ci) {
		if (TimeStopCinematicController.isInputLocked() && (Object) this == MinecraftClient.getInstance().player) {
			ci.cancel();
		}
	}
}
