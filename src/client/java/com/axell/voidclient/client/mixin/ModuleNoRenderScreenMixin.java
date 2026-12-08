/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/ScreenMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.NoRender;
import com.axell.voidclient.client.meteor.utils.Utils;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// NoRender: the dark background behind screens while in a world.
@Mixin(value = Screen.class, priority = 500)
public abstract class ModuleNoRenderScreenMixin {
	//? if >=26.1 {
	/*@Inject(method = "extractTransparentBackground", at = @At("HEAD"), cancellable = true)
	*///?} else {
	@Inject(method = "renderTransparentBackground", at = @At("HEAD"), cancellable = true)
	//?}
	private void void$noGuiBackground(CallbackInfo ci) {
		if (Utils.canUpdate() && ModuleHooks.noRender(NoRender::noGuiBackground)) ci.cancel();
	}
}
