/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/AbstractContainerScreenMixin.java
 * Inventory Tweaks: steal/dump buttons and shift-drag item moving.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.misc.InventoryTweaks;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;

@Mixin(AbstractContainerScreen.class)
public abstract class ModuleMiscContainerScreenMixin<T extends AbstractContainerMenu> extends Screen implements MenuAccess<T> {
	@Shadow
	protected int leftPos;
	@Shadow
	protected int topPos;
	@Shadow
	private boolean doubleclick;

	@Shadow
	@Nullable
	protected abstract Slot getHoveredSlot(double x, double y);

	@Shadow
	public abstract T getMenu();

	@Shadow
	protected abstract void slotClicked(Slot slot, int slotId, int buttonNum, ClickType clickType);

	public ModuleMiscContainerScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void void$invTweaksInit(CallbackInfo ci) {
		InventoryTweaks invTweaks = ModuleHooks.get(InventoryTweaks.class);
		if (invTweaks == null || !invTweaks.isActive() || !invTweaks.showButtons() || !invTweaks.canSteal(getMenu())) return;

		addRenderableWidget(new Button.Builder(Component.literal("Steal"), button -> invTweaks.steal(getMenu()))
			.pos(leftPos, topPos - 22)
			.size(40, 20)
			.build());
		addRenderableWidget(new Button.Builder(Component.literal("Dump"), button -> invTweaks.dump(getMenu()))
			.pos(leftPos + 42, topPos - 22)
			.size(40, 20)
			.build());
	}

	@Inject(method = "mouseDragged", at = @At("TAIL"))
	private void void$invTweaksDrag(MouseButtonEvent event, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
		InventoryTweaks invTweaks = ModuleHooks.get(InventoryTweaks.class);
		if (event.button() != GLFW_MOUSE_BUTTON_LEFT || doubleclick || invTweaks == null || !invTweaks.mouseDragItemMove()) return;

		Slot slot = getHoveredSlot(event.x(), event.y());
		if (slot != null && slot.hasItem() && minecraft.hasShiftDown()) slotClicked(slot, slot.index, event.button(), ClickType.QUICK_MOVE);
	}
}
