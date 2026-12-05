package com.axell.hardcoretools.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.hardcoretools.client.TimeStopCinematicController;

import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec2f;

/**
 * Locks WASD / jump / sneak / sprint while the local player performs the Time Stop cinematic gesture.
 */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin extends Input {
	@Inject(method = "tick", at = @At("TAIL"), require = 0)
	private void hardcoreTools$lockDuringTimeStopCinematic(CallbackInfo ci) {
		if (TimeStopCinematicController.isInputLocked()) {
			this.playerInput = PlayerInput.DEFAULT;
			this.movementVector = Vec2f.ZERO;
		}
	}
}
