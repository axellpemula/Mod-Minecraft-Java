package com.axell.hardcoretools.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.hardcoretools.client.render.ShadowRenderStateAccess;
import com.axell.hardcoretools.client.render.ShadowSoldierVisuals;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity, S extends LivingEntityRenderState, M extends EntityModel<? super S>> {
	@Shadow
	public abstract Identifier getTexture(S state);

	@Inject(
			method = "updateRenderState(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;F)V",
			at = @At("TAIL")
	)
	private void hardcoreTools$captureShadowSoldierGrade(T entity, S state, float tickDelta, CallbackInfo ci) {
		((ShadowRenderStateAccess) state).hardcoreTools$setShadowGrade(ShadowSoldierVisuals.resolveShadowGrade(entity));
	}

	@Inject(method = "getRenderLayer", at = @At("HEAD"), cancellable = true)
	private void hardcoreTools$useTranslucentShadowBody(
			S state,
			boolean showBody,
			boolean translucent,
			boolean showOutline,
			CallbackInfoReturnable<RenderLayer> cir
	) {
		int grade = ((ShadowRenderStateAccess) state).hardcoreTools$getShadowGrade();
		if (grade > 0 && showBody) {
			cir.setReturnValue(RenderLayers.entityTranslucent(this.getTexture(state)));
		}
	}

	@Inject(method = "getMixColor", at = @At("HEAD"), cancellable = true)
	private void hardcoreTools$tintShadowBodyMixColor(S state, CallbackInfoReturnable<Integer> cir) {
		int grade = ((ShadowRenderStateAccess) state).hardcoreTools$getShadowGrade();
		if (grade > 0) {
			cir.setReturnValue(ShadowSoldierVisuals.computeBodyMixColor(grade, state.age));
		}
	}
}
