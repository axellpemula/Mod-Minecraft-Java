/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/AvatarRendererMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.render.Chams;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

@Mixin(AvatarRenderer.class)
public abstract class ModuleAvatarRendererMixin {
	// Chams - player scale

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("RETURN"))
	private void void$chamsScale(Avatar entity, AvatarRenderState state, float partialTicks, CallbackInfo ci) {
		Chams chams = void$chams();
		if (chams == null || !chams.players.get()) return;
		if (chams.ignoreSelf.get() && entity == mc.player) return;

		float v = chams.playersScale.get().floatValue();
		state.scale *= v;

		// Void: Vec3 is immutable here (Meteor writes y through IVec3)
		if (state.nameTagAttachment != null)
			state.nameTagAttachment = state.nameTagAttachment.add(0, entity.getBbHeight() * v - entity.getBbHeight(), 0);
	}

	// Chams - hand texture

	//? if >=1.21.11 {
	@ModifyExpressionValue(method = "renderHand", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;entityTranslucent(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/rendertype/RenderType;"))
	//?} else {
	/*@ModifyExpressionValue(method = "renderHand", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/RenderType;entityTranslucent(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/RenderType;"))
	*///?}
	private RenderType void$handTexture(RenderType original, @Local(argsOnly = true) Identifier skinTexture) {
		Chams chams = void$chams();
		if (chams != null && chams.hand.get()) {
			return RenderTypes.entityTranslucent(chams.handTexture.get() ? skinTexture : Chams.BLANK);
		}

		return original;
	}

	// Chams - hand color (Void: the tinted submitModelPart overload replaces Meteor's UvMapping one)

	@WrapWithCondition(method = "renderHand", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModelPart(Lnet/minecraft/client/model/geom/ModelPart;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IILnet/minecraft/client/renderer/texture/TextureAtlasSprite;)V"))
	private boolean void$handColor(SubmitNodeCollector instance, ModelPart modelPart, PoseStack poseStack, RenderType renderType, int light, int overlay, TextureAtlasSprite sprite) {
		Chams chams = void$chams();
		if (chams != null && chams.hand.get()) {
			instance.submitModelPart(modelPart, poseStack, renderType, light, OverlayTexture.NO_OVERLAY, sprite, false, false, chams.handColor.get().getPacked(), null, 0);
			return false;
		}

		return true;
	}

	private static Chams void$chams() {
		if (Modules.get() == null) return null;
		Chams chams = Modules.get().get(Chams.class);
		return chams != null && chams.isActive() ? chams : null;
	}
}
