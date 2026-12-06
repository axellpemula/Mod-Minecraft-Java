/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/MapRendererMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.NoRender;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.MapRenderer;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

// NoRender: map contents and markers (item frames / held maps).
@Mixin(MapRenderer.class)
public abstract class ModuleNoRenderMapRendererMixin {
	@ModifyExpressionValue(method = "render", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/state/MapRenderState;decorations:Ljava/util/List;", opcode = Opcodes.GETFIELD))
	private List<MapDecoration> void$noMapMarkers(List<MapDecoration> original) {
		return ModuleHooks.noRender(NoRender::noMapMarkers) ? List.of() : original;
	}

	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void void$noMapContents(CallbackInfo ci) {
		if (ModuleHooks.noRender(NoRender::noMapContents)) ci.cancel();
	}
}
