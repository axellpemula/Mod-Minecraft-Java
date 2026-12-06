/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/commands/commands/SaveMapCommand.java
 * Void: the image is built from MapItemSavedData#colors instead of the map texture.
 */

package com.axell.voidclient.client.meteor.commands.commands;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.commands.Command;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.lwjgl.BufferUtils;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;

public class SaveMapCommand extends Command {
    private static final SimpleCommandExceptionType MAP_NOT_FOUND = new SimpleCommandExceptionType(Component.literal("You must be holding a filled map."));
    private static final SimpleCommandExceptionType OOPS = new SimpleCommandExceptionType(Component.literal("Something went wrong."));

    private final PointerBuffer filters;

    public SaveMapCommand() {
        super("save-map", "Saves a map to an image.", "sm");

        filters = BufferUtils.createPointerBuffer(1);

        ByteBuffer pngFilter = MemoryUtil.memASCII("*.png");

        filters.put(pngFilter);
        filters.rewind();
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.executes(unused -> {
            saveMap(128);

            return SINGLE_SUCCESS;
        }).then(argument("scale", IntegerArgumentType.integer(1)).executes(context -> {
            saveMap(IntegerArgumentType.getInteger(context, "scale"));

            return SINGLE_SUCCESS;
        }));
    }

    private void saveMap(int scale) throws CommandSyntaxException {
        ItemStack map = getMap();
        MapItemSavedData state = getMapState();
        if (map == null || state == null) throw MAP_NOT_FOUND.create();

        File path = getPath();
        if (path == null) throw OOPS.create();

        // Void: built from the map colours (Meteor reads MapTextureManager internals through an access widener)
        BufferedImage image = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 128; y++) {
            for (int x = 0; x < 128; x++) {
                image.setRGB(x, y, MapColor.getColorFromPackedId(state.colors[x + y * 128]));
            }
        }

        try {
            BufferedImage out = image;
            if (scale != 128) {
                out = new BufferedImage(scale, scale, BufferedImage.TYPE_INT_ARGB);
                out.createGraphics().drawImage(image, 0, 0, scale, scale, null);
            }

            ImageIO.write(out, "png", path);
            info("Saved map to (highlight)%s(default).", path.getName());
        } catch (IOException e) {
            error("Error writing map texture");
            VoidCore.LOG.error(e.toString());
        }
    }

    private MapItemSavedData getMapState() {
        ItemStack map = getMap();
        if (map == null) return null;

        return MapItem.getSavedData(map.get(DataComponents.MAP_ID), mc.level);
    }

    private File getPath() {
        String path = TinyFileDialogs.tinyfd_saveFileDialog("Save image", null, filters, null);
        if (path == null) return null;
        if (!path.endsWith(".png")) path += ".png";

        return new File(path);
    }

    private ItemStack getMap() {
        ItemStack itemStack = mc.player.getMainHandItem();
        if (itemStack.getItem() == Items.FILLED_MAP) return itemStack;

        itemStack = mc.player.getOffhandItem();
        if (itemStack.getItem() == Items.FILLED_MAP) return itemStack;

        return null;
    }
}
