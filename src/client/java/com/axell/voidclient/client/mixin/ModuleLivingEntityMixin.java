/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/LivingEntityMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.render.HandView;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Hand View: swing hand and swing duration of the local player. */
@Mixin(LivingEntity.class)
public abstract class ModuleLivingEntityMixin {
	@ModifyVariable(method = "swing(Lnet/minecraft/world/InteractionHand;Z)V", at = @At("HEAD"), argsOnly = true)
	private InteractionHand void$swingHand(InteractionHand hand) {
		if ((Object) this != Minecraft.getInstance().player || Modules.get() == null) return hand;

		HandView handView = Modules.get().get(HandView.class);
		if (handView.isActive()) {
			if (handView.swingMode.get() == HandView.SwingMode.None) return hand;
			return handView.swingMode.get() == HandView.SwingMode.Offhand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
		}
		return hand;
	}

	// Meteor 26.3: LivingEntitySwingStateMixin; 1.21.x - 26.1.x keep the duration in getCurrentSwingDuration
	@ModifyReturnValue(method = "getCurrentSwingDuration", at = @At("RETURN"))
	private int void$swingDuration(int original) {
		Minecraft mc = Minecraft.getInstance();
		if ((Object) this != mc.player || Modules.get() == null) return original;
		HandView handView = Modules.get().get(HandView.class);
		return handView.isActive() && mc.options.getCameraType().isFirstPerson() ? handView.swingSpeed.get() : original;
	}
}
