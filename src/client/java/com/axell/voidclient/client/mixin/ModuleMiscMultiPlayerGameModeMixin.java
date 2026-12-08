/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/MultiPlayerGameModeMixin.java
 * DropItemsEvent (Inventory Tweaks anti drop).
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.entity.DropItemsEvent;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
public abstract class ModuleMiscMultiPlayerGameModeMixin {
	//? if >=26.1 {
	/*@Inject(method = "handleContainerInput", at = @At("HEAD"), cancellable = true)
	*///?} else {
	@Inject(method = "handleInventoryMouseClick", at = @At("HEAD"), cancellable = true)
	//?}
	private void void$onContainerClick(int containerId, int slotNum, int buttonNum, ClickType clickType, Player player, CallbackInfo ci) {
		if (clickType == ClickType.THROW && slotNum >= 0 && slotNum < player.containerMenu.slots.size()) {
			if (VoidCore.EVENT_BUS.post(DropItemsEvent.get(player.containerMenu.slots.get(slotNum).getItem())).isCancelled()) ci.cancel();
		} else if (slotNum == -999) {
			// Clicking outside of inventory
			if (VoidCore.EVENT_BUS.post(DropItemsEvent.get(player.containerMenu.getCarried())).isCancelled()) ci.cancel();
		}
	}

	@Inject(method = "handleCreativeModeItemDrop", at = @At("HEAD"), cancellable = true)
	private void void$onCreativeDrop(ItemStack clicked, CallbackInfo ci) {
		if (VoidCore.EVENT_BUS.post(DropItemsEvent.get(clicked)).isCancelled()) ci.cancel();
	}
}
