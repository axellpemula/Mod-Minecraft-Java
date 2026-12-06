/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/ParticleEngineMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.world.ParticleEvent;
import com.axell.voidclient.client.meteor.systems.modules.Modules;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** ParticleEvent (NoRender particles / weather / firework explosions). */
@Mixin(ParticleEngine.class)
public abstract class ModuleParticleEngineMixin {
	@Inject(method = "createParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)Lnet/minecraft/client/particle/Particle;", at = @At("HEAD"), cancellable = true)
	private void void$onCreateParticle(ParticleOptions options, double x, double y, double z, double xa, double ya, double za, CallbackInfoReturnable<Particle> cir) {
		if (Modules.get() == null) return;
		if (VoidCore.EVENT_BUS.post(ParticleEvent.get(options)).isCancelled()) cir.setReturnValue(null);
	}
}
