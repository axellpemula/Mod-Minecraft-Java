/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/ItemStackMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.game.ItemStackTooltipEvent;
import com.axell.voidclient.client.meteor.utils.Utils;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(ItemStack.class)
public abstract class ModuleItemStackMixin {
	@ModifyReturnValue(method = "getTooltipLines", at = @At("RETURN"))
	private List<Component> void$tooltipLines(List<Component> original) {
		if (VoidCore.mc != null && Utils.canUpdate()) {
			return VoidCore.EVENT_BUS.post(new ItemStackTooltipEvent((ItemStack) (Object) this, original)).list();
		}
		return original;
	}
}
