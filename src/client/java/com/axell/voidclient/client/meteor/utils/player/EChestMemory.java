/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Void: an ender chest is recognised by its screen title (Meteor tracks the clicked block through BlockActivateEvent).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/utils/player/EChestMemory.java
 */

package com.axell.voidclient.client.meteor.utils.player;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.game.GameLeftEvent;
import com.axell.voidclient.client.meteor.events.game.OpenScreenEvent;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

public class EChestMemory {
    public static final NonNullList<ItemStack> ITEMS = NonNullList.withSize(27, ItemStack.EMPTY);
    private static boolean isKnown = false;

    private EChestMemory() {
    }

    /** Void: called from VoidCore#init (Meteor: @PreInit). */
    public static void init() {
        VoidCore.EVENT_BUS.subscribe(EChestMemory.class);
    }

    // The menu is filled by the server after it opens, so the contents are read when the screen is left.
    @EventHandler
    private static void onOpenScreenEvent(OpenScreenEvent event) {
        if (!(mc.screen instanceof ContainerScreen screen) || event.screen == screen) return;
        if (!(screen.getTitle().getContents() instanceof TranslatableContents title) || !title.getKey().equals("container.enderchest")) return;

        ChestMenu container = screen.getMenu();
        if (container == null) return;
        Container inv = container.getContainer();
        if (inv.getContainerSize() < 27) return;

        for (int i = 0; i < 27; i++) {
            ITEMS.set(i, inv.getItem(i).copy());
        }
        isKnown = true;
    }

    @EventHandler
    private static void onLeaveEvent(GameLeftEvent event) {
        for (int i = 0; i < ITEMS.size(); i++) ITEMS.set(i, ItemStack.EMPTY);
        isKnown = false;
    }

    public static boolean isKnown() {
        return isKnown;
    }
}
