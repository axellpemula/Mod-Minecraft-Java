package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.game.ChangePerspectiveEvent;
import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.render.Blur;
import com.axell.voidclient.client.meteor.systems.modules.render.Freecam;
import net.minecraft.client.CameraType;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Module system hooks in Options. */
@Mixin(Options.class)
public abstract class ModuleOptionsMixin {
	@Inject(method = "setCameraType", at = @At("HEAD"), cancellable = true)
	private void void$changePerspective(CameraType cameraType, CallbackInfo ci) {
		if (VoidCore.mc == null || Modules.get() == null) return; // module system not loaded yet
		if (VoidCore.EVENT_BUS.post(ChangePerspectiveEvent.get(cameraType)).isCancelled()) ci.cancel();
		if (Modules.get().isActive(Freecam.class)) ci.cancel();
	}

	// Blur: vanilla's menu blur radius while the module blurs a screen
	@Inject(method = "getMenuBackgroundBlurriness", at = @At("RETURN"), cancellable = true)
	private void void$blurRadius(CallbackInfoReturnable<Integer> cir) {
		int radius = Blur.radiusOverride();
		if (radius >= 0) cir.setReturnValue(radius);
	}
}
