/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/systems/modules/Categories.java
 */

package com.axell.voidclient.client.meteor.systems.modules;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class Categories {
    public static final Category Combat = new Category("Combat", () -> new ItemStack(Items.GOLDEN_SWORD));
    public static final Category Player = new Category("Player", () -> new ItemStack(Items.ARMOR_STAND));
    public static final Category Movement = new Category("Movement", () -> new ItemStack(Items.DIAMOND_BOOTS));
    public static final Category Render = new Category("Render", () -> new ItemStack(Items.GLASS));
    public static final Category World = new Category("World", () -> new ItemStack(Items.GRASS_BLOCK));
    public static final Category Misc = new Category("Misc", () -> new ItemStack(Items.LAVA_BUCKET));

    public static boolean REGISTERING;

    public static void init() {
        REGISTERING = true;

        Modules.registerCategory(Combat);
        Modules.registerCategory(Player);
        Modules.registerCategory(Movement);
        Modules.registerCategory(Render);
        Modules.registerCategory(World);
        Modules.registerCategory(Misc);

        REGISTERING = false;
    }
}
