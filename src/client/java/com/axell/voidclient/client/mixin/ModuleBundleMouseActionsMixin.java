/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/BundleMouseActionsMixin.java
 * Inventory Tweaks: uncapped bundle scrolling.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.misc.InventoryTweaks;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.BundleMouseActions;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BundleMouseActions.class)
public abstract class ModuleBundleMouseActionsMixin {
	@ModifyExpressionValue(method = "toggleSelectedBundleItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/BundleItem;getNumberOfItemsToShow(Lnet/minecraft/world/item/ItemStack;)I"))
	private int void$uncapBundleScrolling1(int original, ItemStack bundleItem, int slotIndex, int selectedItem) {
		if (void$uncapped()) return bundleItem.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY).size();
		return original;
	}

	@ModifyExpressionValue(method = "onMouseScrolled", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/BundleItem;getNumberOfItemsToShow(Lnet/minecraft/world/item/ItemStack;)I"))
	private int void$uncapBundleScrolling2(int original, double scrollX, double scrollY, int slotIndex, ItemStack itemStack) {
		if (void$uncapped()) return itemStack.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY).size();
		return original;
	}

	private static boolean void$uncapped() {
		InventoryTweaks tweaks = ModuleHooks.get(InventoryTweaks.class);
		return tweaks != null && tweaks.uncapBundleScrolling();
	}
}
