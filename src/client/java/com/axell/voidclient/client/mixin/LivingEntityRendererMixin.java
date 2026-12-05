package com.axell.voidclient.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.voidclient.client.render.ShadowRenderStateAccess;
import com.axell.voidclient.client.render.ShadowSoldierVisuals;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity, S extends LivingEntityRenderState, M extends EntityModel<? super S>> {
	@Shadow
	public abstract Identifier getTextureLocation(S state);

	@Inject(
			method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
			at = @At("TAIL")
	)
	private void void$captureShadowSoldierGrade(T entity, S state, float tickDelta, CallbackInfo ci) {
		((ShadowRenderStateAccess) state).void$setShadowGrade(ShadowSoldierVisuals.resolveShadowGrade(entity));
	}

	@Inject(method = "getRenderType", at = @At("HEAD"), cancellable = true)
	private void void$useTranslucentShadowBody(
			S state,
			boolean showBody,
			boolean translucent,
			boolean showOutline,
			CallbackInfoReturnable<RenderType> cir
	) {
		int grade = ((ShadowRenderStateAccess) state).void$getShadowGrade();
		if (grade > 0 && showBody) {
			cir.setReturnValue(RenderTypes.entityTranslucent(this.getTextureLocation(state)));
		}
	}

	@Inject(method = "getModelTint", at = @At("HEAD"), cancellable = true)
	private void void$tintShadowBodyMixColor(S state, CallbackInfoReturnable<Integer> cir) {
		int grade = ((ShadowRenderStateAccess) state).void$getShadowGrade();
		if (grade > 0) {
			cir.setReturnValue(ShadowSoldierVisuals.computeBodyMixColor(grade, state.ageInTicks));
		}
	}
}
