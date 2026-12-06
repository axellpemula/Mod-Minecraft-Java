package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.render.Zoom;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Module system hooks in the in-game HUD. */
@Mixin(Gui.class)
public abstract class ModuleGuiMixin {
	//? if >=26.1 {
	/*@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	*///?} else {
	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	//?}
	private void void$hideHud(CallbackInfo ci) {
		if (Modules.get() != null && Modules.get().get(Zoom.class).shouldHideHud()) ci.cancel();
	}
}
