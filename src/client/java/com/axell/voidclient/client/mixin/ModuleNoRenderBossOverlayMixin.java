/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/BossHealthOverlayMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.NoRender;
import net.minecraft.client.gui.components.BossHealthOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// NoRender: boss bars.
@Mixin(BossHealthOverlay.class)
public abstract class ModuleNoRenderBossOverlayMixin {
	//? if >=26.1 {
	/*@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	*///?} else {
	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	//?}
	private void void$noBossBar(CallbackInfo ci) {
		if (ModuleHooks.noRender(NoRender::noBossBar)) ci.cancel();
	}
}
