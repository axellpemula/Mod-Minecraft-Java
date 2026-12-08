/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/BeaconScreenMixin.java
 * Better Beacons: every effect selectable regardless of the beacon level (buttons are rebuilt in MiscHooks).
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.misc.BetterBeacons;
import com.axell.voidclient.client.meteor.systems.modules.misc.MiscHooks;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.BeaconScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.BeaconMenu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(BeaconScreen.class)
public abstract class ModuleBeaconScreenMixin extends AbstractContainerScreen<BeaconMenu> {
	@Shadow
	@Final
	private List<?> beaconButtons;

	@Shadow
	protected abstract <T extends AbstractWidget> void addBeaconButton(T beaconButton);

	@Shadow
	abstract void updateButtons();

	public ModuleBeaconScreenMixin(BeaconMenu handler, Inventory inventory, Component title) {
		super(handler, inventory, title);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void void$changeButtons(CallbackInfo ci) {
		if (!ModuleHooks.isActive(BetterBeacons.class)) return;
		if (MiscHooks.rebuildBeaconButtons((BeaconScreen) (Object) this, beaconButtons, leftPos, topPos, getMenu().getLevels(), this::removeWidget, this::addBeaconButton)) {
			updateButtons();
		}
	}

	//? if >=26.1 {
	/*@Inject(method = "extractBackground", at = @At("TAIL"))
	private void void$onBackground(GuiGraphics graphics, int mouseX, int mouseY, float a, CallbackInfo ci) {
	*///?} else {
	@Inject(method = "renderBg", at = @At("TAIL"))
	private void void$onBackground(GuiGraphics graphics, float a, int mouseX, int mouseY, CallbackInfo ci) {
	//?}
		if (!ModuleHooks.isActive(BetterBeacons.class)) return;
		// this will clear the background from useless pyramid graphics
		graphics.fill(leftPos + 10, topPos + 7, leftPos + 220, topPos + 98, 0xFF212121);
	}
}
