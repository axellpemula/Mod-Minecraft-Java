package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.render.FreeLook;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Module system hooks in Entity (client side). */
@Mixin(Entity.class)
public abstract class ModuleEntityMixin {
	// Free Look (camera mode): the mouse turns the camera instead of the player
	@Inject(method = "turn", at = @At("HEAD"), cancellable = true)
	private void void$turn(double xo, double yo, CallbackInfo ci) {
		if (VoidCore.mc == null || (Object) this != VoidCore.mc.player || Modules.get() == null) return;

		FreeLook freeLook = Modules.get().get(FreeLook.class);
		if (freeLook.cameraMode()) {
			freeLook.cameraYaw += (float) (xo / freeLook.sensitivity.get().floatValue());
			freeLook.cameraPitch += (float) (yo / freeLook.sensitivity.get().floatValue());

			if (Math.abs(freeLook.cameraPitch) > 90.0F)
				freeLook.cameraPitch = freeLook.cameraPitch > 0.0F ? 90.0F : -90.0F;
			ci.cancel();
		}
	}
}
