/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/BrewingStandScreenMixin.java
 * Shared bodies of the World module mixin hooks (mixins can't call each other, so the logic lives outside the mixin package).
 */

package com.axell.voidclient.client.meteor.systems.modules.world;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractFurnaceScreen;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.BrewingStandMenu;

public final class WorldHooks {
	private WorldHooks() {
	}

	/** Meteor overrides containerTick in BrewingStandScreen / AbstractFurnaceScreen; Void hooks AbstractContainerScreen#tick. */
	public static void containerTick(AbstractContainerScreen<?> screen) {
		if (screen instanceof BrewingStandScreen && screen.getMenu() instanceof BrewingStandMenu menu) {
			AutoBrewer autoBrewer = ModuleHooks.get(AutoBrewer.class);
			if (autoBrewer != null && autoBrewer.isActive()) autoBrewer.tick(menu);
		} else if (screen instanceof AbstractFurnaceScreen<?> && screen.getMenu() instanceof AbstractFurnaceMenu menu) {
			AutoSmelter autoSmelter = ModuleHooks.get(AutoSmelter.class);
			if (autoSmelter != null && autoSmelter.isActive()) autoSmelter.tick(menu);
		}
	}

	public static void containerClose(AbstractContainerScreen<?> screen) {
		if (!(screen instanceof BrewingStandScreen)) return;
		AutoBrewer autoBrewer = ModuleHooks.get(AutoBrewer.class);
		if (autoBrewer != null && autoBrewer.isActive()) autoBrewer.onBrewingStandClose();
	}

	public static boolean ignoreBorder() {
		Collisions collisions = ModuleHooks.get(Collisions.class);
		return collisions != null && collisions.ignoreBorder();
	}

	public static boolean noGhostPlacing() {
		NoGhostBlocks noGhostBlocks = ModuleHooks.get(NoGhostBlocks.class);
		return noGhostBlocks != null && noGhostBlocks.isActive() && noGhostBlocks.placing.get();
	}
}
