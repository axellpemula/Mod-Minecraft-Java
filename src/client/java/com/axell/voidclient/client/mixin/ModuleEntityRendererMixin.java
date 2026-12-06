/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/EntityRendererMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.mixininterface.IEntityRenderState;
import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.render.ESP;
import com.axell.voidclient.client.meteor.systems.modules.render.Nametags;
import com.axell.voidclient.client.meteor.utils.entity.EntityUtils;
import com.axell.voidclient.client.meteor.utils.render.color.Color;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.network.chat.Component;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** ESP hooks in EntityRenderer: no frustum culling while glowing, and the glow outline takes the ESP color. */
@Mixin(EntityRenderer.class)
public abstract class ModuleEntityRendererMixin {
	@Inject(method = "affectedByCulling", at = @At("HEAD"), cancellable = true)
	private void void$espCulling(CallbackInfoReturnable<Boolean> cir) {
		if (Modules.get() == null) return;
		ESP esp = Modules.get().get(ESP.class);
		if (esp != null && esp.forceRender()) cir.setReturnValue(false);
	}

	@Inject(method = "getNameTag", at = @At("HEAD"), cancellable = true)
	private void void$nametags(CallbackInfoReturnable<Component> cir, @Local(argsOnly = true) Entity entity) {
		if (Modules.get() == null || !(entity instanceof Player player)) return;
		Nametags nametags = Modules.get().get(Nametags.class);
		if (nametags != null && nametags.playerNametags() && !(EntityUtils.getGameMode(player) == null && nametags.excludeBots()))
			cir.setReturnValue(null);
	}

	// Meteor injects right after the outlineColor PUTFIELD; nothing later in extractRenderState writes it
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void void$espOutlineColor(CallbackInfo ci, @Local(argsOnly = true) Entity entity, @Local(argsOnly = true) EntityRenderState state) {
		((IEntityRenderState) state).void$setEntity(entity);
		if (Modules.get() == null) return;
		ESP esp = Modules.get().get(ESP.class);
		if (esp == null || !esp.isGlow() || esp.shouldSkip(entity)) return;

		Color color = esp.getColor(entity);
		if (color != null) state.outlineColor = color.getPacked();
	}
}
