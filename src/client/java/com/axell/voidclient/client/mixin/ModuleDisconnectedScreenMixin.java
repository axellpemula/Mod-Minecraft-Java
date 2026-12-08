/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/DisconnectedScreenMixin.java
 * Auto Reconnect: reconnect / toggle buttons and the countdown.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.misc.MiscHooks;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DisconnectedScreen.class)
public abstract class ModuleDisconnectedScreenMixin extends Screen {
	@Shadow
	@Final
	private LinearLayout layout;
	@Unique
	private Button void$reconnectBtn;
	@Unique
	private double void$time = MiscHooks.reconnectDelayTicks();

	protected ModuleDisconnectedScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "init", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/layouts/LinearLayout;arrangeElements()V", shift = At.Shift.BEFORE))
	private void void$addButtons(CallbackInfo ci) {
		if (!MiscHooks.showReconnectButtons()) return;
		void$reconnectBtn = new Button.Builder(Component.literal(void$getText()), button -> MiscHooks.reconnect()).build();
		layout.addChild(void$reconnectBtn);
		layout.addChild(new Button.Builder(Component.literal("Toggle Auto Reconnect"), button -> {
			MiscHooks.toggleAutoReconnect();
			void$reconnectBtn.setMessage(Component.literal(void$getText()));
			void$time = MiscHooks.reconnectDelayTicks();
		}).build());
	}

	@Override
	public void tick() {
		if (!MiscHooks.autoReconnectReady()) return;
		if (void$time <= 0) {
			MiscHooks.reconnect();
		} else {
			void$time -= 1;
			if (void$reconnectBtn != null) void$reconnectBtn.setMessage(Component.literal(void$getText()));
		}
	}

	@Unique
	private String void$getText() {
		String reconnectText = "Reconnect";
		if (MiscHooks.autoReconnectActive()) reconnectText += " " + String.format("(%.1f)", void$time / 20);
		return reconnectText;
	}
}
