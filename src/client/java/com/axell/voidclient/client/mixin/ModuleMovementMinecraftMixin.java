/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/MinecraftMixin.java
 * Only the GUIMove setScreen hook: keep movement keys held when a screen opens.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.movement.GUIMove;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
public abstract class ModuleMovementMinecraftMixin {
	@WrapOperation(method = "setScreen", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;releaseAll()V"))
	private void void$onSetScreenKeyBindingUnpressAll(Operation<Void> op) {
		GUIMove guimove = ModuleHooks.get(GUIMove.class);
		if (guimove == null || !guimove.isActive() || guimove.skip()) {
			op.call();
			return;
		}

		Options options = ((Minecraft) (Object) this).options;
		for (KeyMapping kb : KeyBindingAccessor.void$getAll().values()) {
			if (kb == options.keyUp) continue;
			if (kb == options.keyLeft) continue;
			if (kb == options.keyRight) continue;
			if (kb == options.keyDown) continue;
			if (guimove.sneak.get() && kb == options.keyShift) continue;
			if (guimove.sprint.get() && kb == options.keySprint) continue;
			if (guimove.jump.get() && kb == options.keyJump) continue;
			((KeyBindingAccessor) kb).void$release();
		}
	}
}
