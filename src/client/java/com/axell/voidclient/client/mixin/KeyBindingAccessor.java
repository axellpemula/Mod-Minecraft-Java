package com.axell.voidclient.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.option.KeyBinding;

/** Lets the Auto Pilot "tap" a key exactly like a real key press (vanilla counts presses here). */
@Mixin(KeyBinding.class)
public interface KeyBindingAccessor {
	@Accessor("timesPressed")
	int void$getTimesPressed();

	@Accessor("timesPressed")
	void void$setTimesPressed(int value);
}
