package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.world.HighwayBuilder;
import com.axell.voidclient.client.meteor.systems.modules.world.WorldHooks;
import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.render.CameraTweaks;
import com.axell.voidclient.client.meteor.systems.modules.render.FreeLook;
import com.axell.voidclient.client.meteor.systems.modules.render.Freecam;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//? if >=26.1 {
/*import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.render.GetFovEvent;
*///?}

/** Module system hooks in Camera. 26.1 renamed setup to alignWithEntity and moved the FOV here. */
@Mixin(Camera.class)
public abstract class ModuleCameraMixin {
	@Shadow
	private boolean detached;

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Shadow
	protected abstract void setPosition(double x, double y, double z);

	// Freecam: the camera sits at the freecam position (Meteor: alignWithEntity setPosition / setRotation args + detached)
	//? if >=26.1 {
	/*@Inject(method = "alignWithEntity", at = @At("TAIL"))
	*///?} else {
	@Inject(method = "setup", at = @At("TAIL"))
	//?}
	private void void$freecam(CallbackInfo ci, @Local(argsOnly = true) float partialTicks) {
		if (Modules.get() == null) return;
		Freecam freecam = Modules.get().get(Freecam.class);
		if (!freecam.isActive()) return;

		setRotation((float) freecam.getYaw(partialTicks), (float) freecam.getPitch(partialTicks));
		setPosition(freecam.getX(partialTicks), freecam.getY(partialTicks), freecam.getZ(partialTicks));
		detached = true;
	}

	// Camera Tweaks: third person distance and clipping
	@ModifyVariable(method = "getMaxZoom", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private float void$cameraDistance(float cameraDist) {
		if (Modules.get() == null) return cameraDist;
		CameraTweaks cameraTweaks = Modules.get().get(CameraTweaks.class);
		return cameraTweaks.isActive() ? (float) cameraTweaks.distance : cameraDist;
	}

	@Inject(method = "getMaxZoom", at = @At("HEAD"), cancellable = true)
	private void void$cameraClip(float cameraDist, CallbackInfoReturnable<Float> cir) {
		if (Modules.get() != null && Modules.get().get(CameraTweaks.class).clip()) cir.setReturnValue(cameraDist);
	}

	// Free Look: the camera keeps its own rotation
	//? if >=26.1 {
	/*@ModifyArg(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V"), index = 0)
	*///?} else {
	@ModifyArg(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V"), index = 0)
	//?}
	private float void$freeLookYaw(float yaw) {
		if (Modules.get() == null) return yaw;
		HighwayBuilder highwayBuilder = WorldHooks.highwayBuilder();
		if (highwayBuilder != null) return highwayBuilder.cameraYaw; // Highway Builder: the camera keeps its own rotation
		FreeLook freeLook = Modules.get().get(FreeLook.class);
		return freeLook.isActive() ? freeLook.cameraYaw : yaw;
	}

	//? if >=26.1 {
	/*@ModifyArg(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V"), index = 1)
	*///?} else {
	@ModifyArg(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V"), index = 1)
	//?}
	private float void$freeLookPitch(float pitch) {
		if (Modules.get() == null) return pitch;
		HighwayBuilder highwayBuilder = WorldHooks.highwayBuilder();
		if (highwayBuilder != null) return highwayBuilder.cameraPitch; // Highway Builder: the camera keeps its own rotation
		FreeLook freeLook = Modules.get().get(FreeLook.class);
		return freeLook.isActive() ? freeLook.cameraPitch : pitch;
	}

	//? if >=26.1 {
	/*@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void void$getFov(CallbackInfoReturnable<Float> cir) {
		if (VoidCore.mc == null || Modules.get() == null) return;
		cir.setReturnValue(VoidCore.EVENT_BUS.post(GetFovEvent.get(cir.getReturnValueF())).fov);
	}
	*///?}
}
