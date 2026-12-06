package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.render.BlockSelection;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Module system hooks in LevelRenderer (Render category). */
@Mixin(LevelRenderer.class)
public abstract class ModuleLevelRendererMixin {
	// Block Selection draws its own outline
	@Inject(method = "renderBlockOutline", at = @At("HEAD"), cancellable = true)
	private void void$blockSelection(CallbackInfo ci) {
		if (Modules.get() != null && Modules.get().isActive(BlockSelection.class)) ci.cancel();
	}
}
