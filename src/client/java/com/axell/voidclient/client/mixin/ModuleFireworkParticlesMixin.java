/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/FireworksSparkParticleSubMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.NoRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** NoRender: firework explosions (the particle classes are not public, so they are targeted by name). */
@Mixin(targets = {"net.minecraft.client.particle.FireworkParticles$SparkParticle", "net.minecraft.client.particle.FireworkParticles$OverlayParticle"})
public abstract class ModuleFireworkParticlesMixin {
	@Inject(method = "extract", at = @At("HEAD"), cancellable = true)
	private void void$noFireworkExplosions(CallbackInfo ci) {
		if (ModuleHooks.noRender(NoRender::noFireworkExplosions)) ci.cancel();
	}
}
