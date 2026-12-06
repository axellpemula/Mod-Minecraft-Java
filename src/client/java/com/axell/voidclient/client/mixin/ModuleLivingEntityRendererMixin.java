/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/LivingEntityRendererMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.mixininterface.IEntityRenderState;
import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.render.Chams;
import com.axell.voidclient.client.meteor.systems.modules.render.Freecam;
import com.axell.voidclient.client.meteor.systems.modules.render.NoRender;
import com.axell.voidclient.client.meteor.utils.player.PlayerUtils;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

/** Freecam: show your own name tag, the player is no longer the camera. Chams: player color/texture, through walls. NoRender: dead entities. */
@Mixin(LivingEntityRenderer.class)
public abstract class ModuleLivingEntityRendererMixin {
	@ModifyExpressionValue(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;getCameraEntity()Lnet/minecraft/world/entity/Entity;"))
	private Entity void$freecamName(Entity cameraEntity) {
		return Modules.get() != null && Modules.get().isActive(Freecam.class) ? null : cameraEntity;
	}

	// Chams - player color

	@SuppressWarnings({"rawtypes", "unchecked"})
	@WrapWithCondition(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/TextureAtlasSprite;ILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"))
	private boolean void$chamsColor(SubmitNodeCollector instance, Model model, Object state, PoseStack poseStack, RenderType renderType, int lightCoords, int overlayCoords, int tintedColor, TextureAtlasSprite sprite, int outlineColor, ModelFeatureRenderer.CrumblingOverlay crumbling) {
		Chams chams = void$chams();
		if (chams == null || !chams.players.get() || !(state instanceof IEntityRenderState rs) || !(rs.void$getEntity() instanceof Player player)) return true;
		if (chams.ignoreSelf.get() && player == mc.player) return true;

		instance.submitModel(model, state, poseStack, renderType, lightCoords, overlayCoords, PlayerUtils.getPlayerColor(player, chams.playersColor.get()).getPacked(), sprite, outlineColor, crumbling);
		return false;
	}

	// Chams - player texture

	@ModifyReturnValue(method = "getRenderType", at = @At("RETURN"))
	private RenderType void$chamsTexture(RenderType original, @Local(argsOnly = true) LivingEntityRenderState state) {
		Chams chams = void$chams();
		if (original == null || chams == null || !(((IEntityRenderState) state).void$getEntity() instanceof Player player)) return original;
		if (!chams.players.get() || chams.playersTexture.get()) return original;
		if (chams.ignoreSelf.get() && player == mc.player) return original;

		return RenderTypes.entityTranslucent(Chams.BLANK);
	}

	// Chams - through walls (Meteor: polygon offset around the submit)

	@Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V", at = @At("HEAD"), cancellable = true)
	private void void$chamsHead(CallbackInfo ci, @Local(argsOnly = true) LivingEntityRenderState state) {
		Chams chams = void$chams();
		Entity entity = ((IEntityRenderState) state).void$getEntity();
		// NoRender dead entities (checked first so a cancelled submit never leaves the Chams polygon offset on)
		if (entity instanceof LivingEntity living && living.isDeadOrDying() && ModuleHooks.noRender(NoRender::noDeadEntities)) {
			ci.cancel();
			return;
		}
		if (chams != null && entity != null && chams.shouldRender(entity)) {
			GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
			GL11.glPolygonOffset(1.0f, -1100000.0f);
		}
	}

	@Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V", at = @At("TAIL"))
	private void void$chamsTail(CallbackInfo ci, @Local(argsOnly = true) LivingEntityRenderState state) {
		Chams chams = void$chams();
		Entity entity = ((IEntityRenderState) state).void$getEntity();
		if (chams != null && entity != null && chams.shouldRender(entity)) {
			GL11.glPolygonOffset(1.0f, 1100000.0f);
			GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
		}
	}

	private static Chams void$chams() {
		if (Modules.get() == null) return null;
		Chams chams = Modules.get().get(Chams.class);
		return chams != null && chams.isActive() ? chams : null;
	}
}
