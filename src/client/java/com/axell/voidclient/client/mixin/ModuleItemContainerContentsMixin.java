/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/ItemContainerContentsMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.render.BetterTooltips;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

@Mixin(ItemContainerContents.class)
public abstract class ModuleItemContainerContentsMixin {
	@Inject(method = "addToTooltip", at = @At("HEAD"), cancellable = true)
	private void void$compactTooltip(CallbackInfo ci, @Local(argsOnly = true) Consumer<Component> consumer) {
		if (Modules.get() == null) return;
		BetterTooltips tooltips = Modules.get().get(BetterTooltips.class);
		if (tooltips == null || !tooltips.isActive()) return;

		if (tooltips.previewShulkers()) ci.cancel();
		else if (tooltips.shulkerCompactTooltip()) {
			ci.cancel();
			// Void: copyInto works on every version (Meteor reads the 26.x item templates)
			NonNullList<ItemStack> stacks = NonNullList.withSize(27, ItemStack.EMPTY);
			((ItemContainerContents) (Object) this).copyInto(stacks);
			tooltips.applyCompactShulkerTooltip(stacks, consumer);
		}
	}
}
