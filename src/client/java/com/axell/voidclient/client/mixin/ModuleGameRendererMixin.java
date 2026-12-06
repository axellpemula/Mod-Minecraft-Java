package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.render.Zoom;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if <26.1 {
import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.render.GetFovEvent;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//?}

/** Module system hooks in GameRenderer. 26.1 moved the FOV calculation to Camera (ModuleCameraMixin). */
@Mixin(GameRenderer.class)
public abstract class ModuleGameRendererMixin {
	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void void$renderHands(CallbackInfo ci) {
		if (Modules.get() != null && !Modules.get().get(Zoom.class).renderHands()) ci.cancel();
	}

	//? if <26.1 {
	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void void$getFov(CallbackInfoReturnable<Float> cir) {
		if (VoidCore.mc == null || Modules.get() == null) return;
		cir.setReturnValue(VoidCore.EVENT_BUS.post(GetFovEvent.get(cir.getReturnValueF())).fov);
	}
	//?}
}
