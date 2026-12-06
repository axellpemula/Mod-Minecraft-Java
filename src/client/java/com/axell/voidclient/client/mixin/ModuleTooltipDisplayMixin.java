/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/TooltipDisplayMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.render.BetterTooltips;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.item.component.TooltipDisplay;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TooltipDisplay.class)
public abstract class ModuleTooltipDisplayMixin {
	@ModifyExpressionValue(method = "shows", at = @At(value = "FIELD", target = "Lnet/minecraft/world/item/component/TooltipDisplay;hideTooltip:Z", opcode = Opcodes.GETFIELD))
	private boolean void$hideTooltip(boolean original) {
		BetterTooltips tooltips = void$tooltips();
		return original && (tooltips == null || !tooltips.tooltip.get());
	}

	@ModifyExpressionValue(method = "shows", at = @At(value = "INVOKE", target = "Ljava/util/SequencedSet;contains(Ljava/lang/Object;)Z"))
	private boolean void$hiddenComponents(boolean original) {
		BetterTooltips tooltips = void$tooltips();
		return original && (tooltips == null || !tooltips.additional.get());
	}

	private static BetterTooltips void$tooltips() {
		if (Modules.get() == null) return null;
		BetterTooltips tooltips = Modules.get().get(BetterTooltips.class);
		return tooltips != null && tooltips.isActive() ? tooltips : null;
	}
}
