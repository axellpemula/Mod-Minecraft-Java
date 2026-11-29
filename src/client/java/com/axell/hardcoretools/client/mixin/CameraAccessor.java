package com.axell.hardcoretools.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;

/**
 * Camera#setRotation / setPos / moveBy / clipToSpace are protected on Camera.
 */
@Mixin(Camera.class)
public interface CameraAccessor {
	@Invoker("setRotation")
	void hardcoreTools$setRotation(float yaw, float pitch);

	@Invoker("setPos")
	void hardcoreTools$setPos(Vec3d pos);

	@Invoker("moveBy")
	void hardcoreTools$moveBy(float surge, float heave, float sway);

	@Invoker("clipToSpace")
	float hardcoreTools$clipToSpace(float distance);
}
