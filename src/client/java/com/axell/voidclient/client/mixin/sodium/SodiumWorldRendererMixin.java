/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/sodium/SodiumWorldRendererMixin.java
 */

package com.axell.voidclient.client.mixin.sodium;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.NoRender;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

// NoRender fog with Sodium (terrain fog is computed by Sodium, not by the vanilla FogRenderer).
@Mixin(value = SodiumWorldRenderer.class, remap = false)
public abstract class SodiumWorldRendererMixin {
	//? if >=1.21.11 {
	@Unique
	private static final FogParameters VOID$DISABLED_FOG = new FogParameters(0, 0, 0, 0, Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE);
	//?} else {
	/*@Unique
	private static final FogParameters VOID$DISABLED_FOG = FogParameters.NONE;
	*///?}

	@ModifyVariable(method = "setupTerrain", at = @At("HEAD"), argsOnly = true)
	private FogParameters void$noFog(FogParameters fogParameters) {
		return ModuleHooks.noRender(NoRender::noFog) ? VOID$DISABLED_FOG : fogParameters;
	}
}
