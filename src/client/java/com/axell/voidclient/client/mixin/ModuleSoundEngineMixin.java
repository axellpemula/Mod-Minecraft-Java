/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/SoundEngineMixin.java
 * PlaySoundEvent and Sound Blocker for ticking sounds.
 * Void: a cancelled play returns PlayResult.NOT_STARTED instead of null (Meteor's cir.cancel()), callers switch on it.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.world.PlaySoundEvent;
import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.misc.SoundBlocker;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundEngine.class)
public abstract class ModuleSoundEngineMixin {
	@Shadow
	public abstract void stop(SoundInstance soundInstance);

	@Inject(method = "play(Lnet/minecraft/client/resources/sounds/SoundInstance;)Lnet/minecraft/client/sounds/SoundEngine$PlayResult;", at = @At("HEAD"), cancellable = true)
	private void void$onPlay(SoundInstance instance, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
		if (VoidCore.EVENT_BUS.post(PlaySoundEvent.get(instance)).isCancelled()) cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
	}

	// Void: Meteor injects before the call and reads the loop local by name (26.1 only); wrapping the call gets the instance on every version
	@WrapOperation(method = "tickInGameSound()V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/sounds/TickableSoundInstance;tick()V", ordinal = 0))
	private void void$onTick(TickableSoundInstance instance, Operation<Void> original) {
		SoundBlocker soundBlocker = ModuleHooks.get(SoundBlocker.class);
		if (soundBlocker != null && soundBlocker.shouldBlock(instance)) stop(instance);
		original.call(instance);
	}
}
