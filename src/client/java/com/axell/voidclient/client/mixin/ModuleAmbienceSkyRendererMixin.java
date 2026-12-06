/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/SkyRendererMixin.java
 * Ambience (end sky, custom sky color). 1.21.10 sets the sky type (Meteor 1.21.10: ClientWorld#getDimensionEffects / getSkyColor).
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.world.WorldHooks;
import com.axell.voidclient.client.meteor.utils.render.color.SettingColor;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.SkyRenderer;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if >=26.1 {
/*import net.minecraft.client.renderer.state.level.SkyRenderState;
*///?} else {
import net.minecraft.client.renderer.state.SkyRenderState;
//?}
//? if >=1.21.11 {
import net.minecraft.world.level.dimension.DimensionType;
//?} else {
/*import net.minecraft.client.renderer.DimensionSpecialEffects;
*///?}

@Mixin(SkyRenderer.class)
public abstract class ModuleAmbienceSkyRendererMixin {
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void void$ambienceSky(CallbackInfo ci, @Local(argsOnly = true) SkyRenderState state) {
		//? if >=1.21.11 {
		if (WorldHooks.endSky()) state.skybox = DimensionType.Skybox.END;
		//?} else {
		/*if (WorldHooks.endSky()) state.skyType = DimensionSpecialEffects.SkyType.END;
		*///?}

		SettingColor color = WorldHooks.skyColor();
		if (color != null) state.skyColor = color.getPacked();
	}

	// full owner + descriptor: the release jar remaps the target by it (a bare "writeTransform" stays unmapped and
	// SkyRenderer fails to load: crash on 1.21.10, black screen after the loading overlay on 1.21.11)
	//? if >=1.21.11 {
	@ModifyArg(method = "renderEndSky", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/DynamicUniforms;writeTransform(Lorg/joml/Matrix4fc;Lorg/joml/Vector4fc;Lorg/joml/Vector3fc;Lorg/joml/Matrix4fc;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"), index = 1)
	//?} else {
	/*@ModifyArg(method = "renderEndSky", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/DynamicUniforms;writeTransform(Lorg/joml/Matrix4fc;Lorg/joml/Vector4fc;Lorg/joml/Vector3fc;Lorg/joml/Matrix4fc;F)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"), index = 1)
	*///?}
	private Vector4fc void$endSkyColor(Vector4fc original) {
		SettingColor color = WorldHooks.skyColor();
		return color != null && WorldHooks.endSky() ? color.getVec4f() : original;
	}
}
