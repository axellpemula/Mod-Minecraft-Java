/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/EndCrystalModelMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.render.Chams;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.model.object.crystal.EndCrystalModel;
import net.minecraft.client.renderer.entity.state.EndCrystalRenderState;
import net.minecraft.util.Mth;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EndCrystalModel.class)
public abstract class ModuleEndCrystalModelMixin {
	// Chams - bounce

	@ModifyExpressionValue(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/EndCrystalRenderState;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EndCrystalRenderer;getY(F)F"))
	private float void$bounce(float original, @Local(argsOnly = true) EndCrystalRenderState state) {
		Chams module = void$crystals();
		if (module == null) return original;

		float g = Mth.sin(state.ageInTicks * 0.2F) / 2.0F + 0.5F;
		g = (g * g + g) * 0.4F * module.crystalsBounce.get().floatValue();
		return g - 1.4F;
	}

	// Chams - rotation speed

	@ModifyExpressionValue(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/EndCrystalRenderState;)V", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/entity/state/EndCrystalRenderState;ageInTicks:F", ordinal = 0, opcode = Opcodes.GETFIELD))
	private float void$speed(float original) {
		Chams module = void$crystals();
		if (module == null) return original;

		return original * module.crystalsRotationSpeed.get().floatValue();
	}

	private static Chams void$crystals() {
		if (Modules.get() == null) return null;
		Chams chams = Modules.get().get(Chams.class);
		return chams != null && chams.isActive() && chams.crystals.get() ? chams : null;
	}
}
