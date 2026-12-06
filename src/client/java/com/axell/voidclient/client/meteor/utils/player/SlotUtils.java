/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/utils/player/SlotUtils.java
 */

package com.axell.voidclient.client.meteor.utils.player;

import com.axell.voidclient.compat.McCompat;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

public class SlotUtils {
    /**
     * These constants refer to the slot index of relevant player slots. They are used when dealing directly with the
     * player inventory - e.g. {@code McCompat.selectedSlot(mc.player.getInventory())} returns the slot index of your
     * selected slot (i.e. main hand).
     *
     * @see net.minecraft.world.entity.player.Inventory
     * @see Slot#index
     */
    public static final int HOTBAR_START = 0;
    public static final int HOTBAR_END = 8;
    public static final int MAIN_START = 9;
    public static final int MAIN_END = 35;
    public static final int ARMOR_START = 36;
    public static final int ARMOR_END = 39;
    public static final int OFFHAND = 40;

    private SlotUtils() {
    }

    /**
     * Slot ids are used when inventory interactions have to be communicated to the server - you'll only find references
     * to slot ids when dealing with screen handlers or slot/inventory packets. All the methods in this class are used
     * to translate slot indices to the ids for each handled screen.
     *
     * @see <a href="https://minecraft.wiki/w/Java_Edition_protocol/Inventory">the minecraft.wiki page</a> for every slot id
     * @see MultiPlayerGameMode#handleContainerInput(int, int, int, ClickType, Player)
     * @see AbstractContainerMenu#doClick(int, int, ClickType, Player)
     * @see Slot#index
     */
    public static int indexToId(int i) {
        if (mc.player == null) return -1;
        AbstractContainerMenu handler = mc.player.containerMenu;

        return switch (handler) {
            case InventoryMenu unused4 -> survivalInventory(i);
            case CreativeModeInventoryScreen.ItemPickerMenu unused5 -> creativeInventory(i);
            case ChestMenu chestMenu -> genericContainer(i, chestMenu.getRowCount());
            case CraftingMenu unused6 -> craftingTable(i);
            case FurnaceMenu unused -> furnace(i);
            case BlastFurnaceMenu unused2 -> furnace(i);
            case SmokerMenu unused3 -> furnace(i);
            case DispenserMenu unused7 -> generic3x3(i);
            case EnchantmentMenu unused8 -> enchantmentTable(i);
            case BrewingStandMenu unused9 -> brewingStand(i);
            case MerchantMenu unused10 -> villager(i);
            case BeaconMenu unused11 -> beacon(i);
            case AnvilMenu unused12 -> anvil(i);
            case HopperMenu unused13 -> hopper(i);
            case ShulkerBoxMenu unused14 -> genericContainer(i, 3);
            case HorseInventoryMenu unused15 -> horse(handler, i);
            case CartographyTableMenu unused16 -> cartographyTable(i);
            case GrindstoneMenu unused17 -> grindstone(i);
            case LecternMenu unused18 -> lectern();
            case LoomMenu unused19 -> loom(i);
            case StonecutterMenu unused20 -> stonecutter(i);
            case CrafterMenu unused21 -> crafter(i);
            case SmithingMenu unused22 -> smithingTable(i);
            default -> -1;
        };

    }

    private static int survivalInventory(int i) {
        if (isHotbar(i)) return 36 + i;
        if (isArmor(i)) return 5 + (i - 36);
        if (i == OFFHAND) return 45;
        return i;
    }

    private static int creativeInventory(int i) {
        // Meteor reads the private selected tab; isInventoryOpen() is the same check and public on every version
        if (!(mc.screen instanceof CreativeModeInventoryScreen screen) || !screen.isInventoryOpen())
            return -1;
        return survivalInventory(i);
    }

    private static int genericContainer(int i, int rows) {
        if (isHotbar(i)) return (rows + 3) * 9 + i;
        if (isMain(i)) return rows * 9 + (i - 9);
        return -1;
    }

    private static int craftingTable(int i) {
        if (isHotbar(i)) return 37 + i;
        if (isMain(i)) return i + 1;
        return -1;
    }

    private static int furnace(int i) {
        if (isHotbar(i)) return 30 + i;
        if (isMain(i)) return 3 + (i - 9);
        return -1;
    }

    private static int generic3x3(int i) {
        if (isHotbar(i)) return 36 + i;
        if (isMain(i)) return i;
        return -1;
    }

    private static int enchantmentTable(int i) {
        if (isHotbar(i)) return 29 + i;
        if (isMain(i)) return 2 + (i - 9);
        return -1;
    }

    private static int brewingStand(int i) {
        if (isHotbar(i)) return 32 + i;
        if (isMain(i)) return 5 + (i - 9);
        return -1;
    }

    private static int villager(int i) {
        if (isHotbar(i)) return 30 + i;
        if (isMain(i)) return 3 + (i - 9);
        return -1;
    }

    private static int beacon(int i) {
        if (isHotbar(i)) return 28 + i;
        if (isMain(i)) return 1 + (i - 9);
        return -1;
    }

    private static int anvil(int i) {
        if (isHotbar(i)) return 30 + i;
        if (isMain(i)) return 3 + (i - 9);
        return -1;
    }

    private static int hopper(int i) {
        if (isHotbar(i)) return 32 + i;
        if (isMain(i)) return 5 + (i - 9);
        return -1;
    }

    private static int horse(AbstractContainerMenu handler, int i) {
        // Meteor works out the mount's own slot count from the entity (llama strength, chest, ...).
        // Every mount menu appends the player inventory last, so counting from the end gives the same ids
        // without touching the mount classes that moved packages between 1.21.10 and 26.1.
        int size = handler.slots.size();
        if (isHotbar(i)) return size - 9 + i;
        if (isMain(i)) return size - 36 + (i - 9);
        return -1;
    }

    private static int cartographyTable(int i) {
        if (isHotbar(i)) return 30 + i;
        if (isMain(i)) return 3 + (i - 9);
        return -1;
    }

    private static int grindstone(int i) {
        if (isHotbar(i)) return 30 + i;
        if (isMain(i)) return 3 + (i - 9);
        return -1;
    }

    private static int lectern() {
        return -1;
    }

    private static int loom(int i) {
        if (isHotbar(i)) return 31 + i;
        if (isMain(i)) return 4 + (i - 9);
        return -1;
    }

    private static int stonecutter(int i) {
        if (isHotbar(i)) return 29 + i;
        if (isMain(i)) return 2 + (i - 9);
        return -1;
    }

    private static int crafter(int i) {
        if (isHotbar(i)) return 36 + i;
        if (isMain(i)) return i;
        return -1;
    }

    private static int smithingTable(int i) {
        if (isHotbar(i)) return 31 + i;
        if (isMain(i)) return 4 + (i - 9);
        return -1;
    }

    // Utils

    public static boolean isHotbar(int slotIndex) {
        return slotIndex >= HOTBAR_START && slotIndex <= HOTBAR_END;
    }

    public static boolean isMain(int slotIndex) {
        return slotIndex >= MAIN_START && slotIndex <= MAIN_END;
    }

    public static boolean isArmor(int slotIndex) {
        return slotIndex >= ARMOR_START && slotIndex <= ARMOR_END;
    }
}
