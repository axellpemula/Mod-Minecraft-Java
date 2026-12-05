package com.axell.voidclient.client.mixin;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Camera#setRotation / setPos / moveBy / clipToSpace are protected on Camera.
 */
@Mixin(Camera.class)
public interface CameraAccessor {
	@Invoker("setRotation")
	void void$setRotation(float yaw, float pitch);

	@Invoker("setPosition")
	void void$setPos(Vec3 pos);

	@Invoker("move")
	void void$moveBy(float surge, float heave, float sway);

	@Invoker("getMaxZoom")
	float void$clipToSpace(float distance);
}
