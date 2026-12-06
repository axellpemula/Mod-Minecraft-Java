package com.axell.voidclient.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.voidclient.client.render.ShadowRenderStateAccess;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;

@Mixin(EyesLayer.class)
public class EyesFeatureRendererMixin {
	@Inject(method = "submit", at = @At("HEAD"), cancellable = true)
	private void void$suppressVanillaEyesOnShadowSoldier(
			PoseStack matrices,
			SubmitNodeCollector queue,
			int light,
			EntityRenderState state,
			float limbAngle,
			float limbDistance,
			CallbackInfo ci
	) {
		if (state instanceof ShadowRenderStateAccess sa && sa.void$getShadowGrade() > 0) {
			ci.cancel();
		}
	}
}
