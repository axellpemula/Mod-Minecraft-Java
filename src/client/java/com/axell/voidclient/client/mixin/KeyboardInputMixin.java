package com.axell.voidclient.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.voidclient.client.TimeStopCinematicController;
import com.axell.voidclient.client.autopilot.AutoPilotController;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;

/**
 * Locks WASD / jump / sneak / sprint while the local player performs the Time Stop cinematic gesture.
 *
 * <p>While the Auto Pilot plays it presses the real movement keys itself ({@code Hands}); this hook
 * only keeps the final input identical to what the bot pressed, so stray physical key presses from
 * the user can't leak in, and applies sneak / sprint (those can be "toggle" keys in the player's
 * settings, so they aren't pressed programmatically).
 */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin extends ClientInput {
	@Inject(method = "tick", at = @At("TAIL"), require = 0)
	private void void$lockDuringTimeStopCinematic(CallbackInfo ci) {
		if (TimeStopCinematicController.isInputLocked()) {
			this.keyPresses = Input.EMPTY;
			this.moveVector = Vec2.ZERO;
			return;
		}
		if (AutoPilotController.isControlling()) {
			this.keyPresses = AutoPilotController.playerInput();
			this.moveVector = AutoPilotController.movementVector();
		}
	}
}
