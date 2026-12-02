package com.axell.hardcoretools.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.hardcoretools.client.render.ShadowRenderStateAccess;
import com.axell.hardcoretools.client.render.ShadowSoldierVisuals;

import net.minecraft.client.model.Model;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

@Mixin(FeatureRenderer.class)
public class FeatureRendererMixin {
	@Inject(method = "renderModel", at = @At("HEAD"), cancellable = true)
	private static <S extends LivingEntityRenderState> void hardcoreTools$tintShadowOverlayLayer(
			Model<? super S> model,
			Identifier texture,
			MatrixStack matrices,
			OrderedRenderCommandQueue queue,
			int light,
			S state,
			int color,
			int queueOrder,
			CallbackInfo ci
	) {
		int grade = ((ShadowRenderStateAccess) state).hardcoreTools$getShadowGrade();
		if (grade > 0 && !state.invisible) {
			int shadowCol = ShadowSoldierVisuals.computeBodyMixColor(grade, state.age);
			queue.getBatchingQueue(queueOrder).submitModel(
					model,
					state,
					matrices,
					RenderLayers.entityTranslucent(texture),
					light,
					LivingEntityRenderer.getOverlay(state, 0.0F),
					shadowCol,
					null,
					state.outlineColor,
					null
			);
			ci.cancel();
		}
	}
}
