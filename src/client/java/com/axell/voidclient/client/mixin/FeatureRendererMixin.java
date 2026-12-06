package com.axell.voidclient.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.voidclient.client.render.ShadowRenderStateAccess;
import com.axell.voidclient.client.render.ShadowSoldierVisuals;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

@Mixin(RenderLayer.class)
public class FeatureRendererMixin {
	@Inject(method = "renderColoredCutoutModel", at = @At("HEAD"), cancellable = true)
	private static <S extends LivingEntityRenderState> void void$tintShadowOverlayLayer(
			Model<? super S> model,
			Identifier texture,
			PoseStack matrices,
			SubmitNodeCollector queue,
			int light,
			S state,
			int color,
			int queueOrder,
			CallbackInfo ci
	) {
		int grade = ((ShadowRenderStateAccess) state).void$getShadowGrade();
		if (grade > 0 && !state.isInvisible) {
			int shadowCol = ShadowSoldierVisuals.computeBodyMixColor(grade, state.ageInTicks);
			queue.order(queueOrder).submitModel(
					model,
					state,
					matrices,
					RenderTypes.entityTranslucent(texture),
					light,
					LivingEntityRenderer.getOverlayCoords(state, 0.0F),
					shadowCol,
					null,
					state.outlineColor,
					null
			);
			ci.cancel();
		}
	}
}
