package com.axell.voidclient.client.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the Auto Pilot "tap" a key exactly like a real key press (vanilla counts presses here). */
@Mixin(KeyMapping.class)
public interface KeyBindingAccessor {
	@Accessor("clickCount")
	int void$getTimesPressed();

	@Accessor("clickCount")
	void void$setTimesPressed(int value);

	/** The key the player bound (module system: Input.getKey, Meteor's KeyMappingAccessor). */
	@Accessor("key")
	InputConstants.Key void$getKey();
}
