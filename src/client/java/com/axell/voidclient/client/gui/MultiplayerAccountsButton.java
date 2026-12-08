/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 */

package com.axell.voidclient.client.gui;

import com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen;
import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.player.NameProtect;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * "Accounts" button and "Logged in as" line on the multiplayer screen (like Meteor's JoinMultiplayerScreenMixin),
 * through Fabric's screen events instead of a mixin. The button opens the dashboard's Accounts page.
 */
public final class MultiplayerAccountsButton {
	private static final int BUTTON_W = 75;
	private static final int MARGIN = 3;
	private static final Map<Screen, Button> BUTTONS = new WeakHashMap<>();

	private MultiplayerAccountsButton() {
	}

	public static void register() {
		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (!(screen instanceof JoinMultiplayerScreen)) return;

			// AFTER_INIT also runs when the screen is shown again or resized; drop the previous button first
			Button previous = BUTTONS.remove(screen);
			//? if >=26.1 {
			/*if (previous != null) Screens.getWidgets(screen).remove(previous);
			*///?} else {
			if (previous != null) Screens.getButtons(screen).remove(previous);
			//?}

			Button accounts = Button.builder(Component.literal("Accounts"), b -> client.setScreen(VoidDashboardScreen.forAccounts(screen)))
					.bounds(scaledWidth - MARGIN - BUTTON_W, MARGIN, BUTTON_W, 20)
					.build();
			//? if >=26.1 {
			/*Screens.getWidgets(screen).add(accounts);
			*///?} else {
			Screens.getButtons(screen).add(accounts);
			//?}
			BUTTONS.put(screen, accounts);

			ScreenEvents.afterRender(screen).register((scr, ctx, mouseX, mouseY, tickDelta) -> {
				// JoinMultiplayerScreen repositions its widgets on resize without a new init
				accounts.setX(scr.width - MARGIN - BUTTON_W);

				Minecraft mc = Minecraft.getInstance();
				String prefix = "Logged in as ";
				ctx.drawString(mc.font, prefix, MARGIN, MARGIN, 0xFFFFFFFF);
				ctx.drawString(mc.font, displayName(mc.getUser().getName()), MARGIN + mc.font.width(prefix), MARGIN, 0xFFAFAFAF);
			});
		});
	}

	private static String displayName(String name) {
		NameProtect nameProtect = ModuleHooks.get(NameProtect.class);
		return nameProtect != null ? nameProtect.getName(name) : name;
	}
}
