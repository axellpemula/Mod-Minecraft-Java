package com.axell.hardcoretools.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.hardcoretools.client.render.ShadowRenderStateAccess;

import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.EyesFeatureRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.util.math.MatrixStack;

@Mixin(EyesFeatureRenderer.class)
public class EyesFeatureRendererMixin {
	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void hardcoreTools$suppressVanillaEyesOnShadowSoldier(
			MatrixStack matrices,
			OrderedRenderCommandQueue queue,
			int light,
			EntityRenderState state,
			float limbAngle,
			float limbDistance,
			CallbackInfo ci
	) {
		if (state instanceof ShadowRenderStateAccess sa && sa.hardcoreTools$getShadowGrade() > 0) {
			ci.cancel();
		}
	}
}
