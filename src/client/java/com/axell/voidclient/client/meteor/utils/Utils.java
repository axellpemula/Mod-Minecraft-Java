/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/utils/Utils.java
 */

package com.axell.voidclient.client.meteor.utils;

import com.axell.voidclient.client.meteor.mixininterface.IMinecraft;
import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.world.TickEvent;
import com.axell.voidclient.client.meteor.systems.modules.render.BetterTooltips;
import com.axell.voidclient.client.meteor.utils.player.EChestMemory;
import com.axell.voidclient.client.meteor.utils.render.color.Color;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntMaps;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import java.util.Set;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.gui.screens.Screen;
import com.axell.voidclient.client.meteor.utils.render.PeekScreen;
import net.minecraft.client.multiplayer.ClientChunkCache;
import com.axell.voidclient.client.meteor.utils.misc.Names;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.StringUtils;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.stream.Collectors;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

/** Trimmed: only the helpers the module system uses so far; more are copied over per phase. */
public class Utils {
    public static final Color WHITE = new Color(255, 255, 255);

    private static final Random random = new Random();
    public static boolean isReleasingTrident;
    public static boolean rendering3D = true;
    public static double frameTime;
    public static Screen screenToOpen;

    private Utils() {
    }

    public static void init() {
        VoidCore.EVENT_BUS.subscribe(Utils.class);
    }

    private static final java.util.regex.Pattern FILE_NAME_INVALID_CHARS_PATTERN = java.util.regex.Pattern.compile("[\\s\\\\/:*?\"<>|]");

    public static String getFileWorldName() {
        return FILE_NAME_INVALID_CHARS_PATTERN.matcher(getWorldName()).replaceAll("_");
    }

    /**
     * Use {@link Utils#getFileWorldName()} if you are using the world name as a file/directory name
     */
    public static String getWorldName() {
        // Singleplayer (Void: the save folder name via getWorldPath instead of Meteor's MinecraftServer accessor)
        if (mc.isLocalServer()) {
            if (mc.level == null) return "";
            if (mc.getSingleplayerServer() == null) return "FAILED_BECAUSE_LEFT_WORLD";

            java.nio.file.Path root = mc.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize();
            return root.getFileName() == null ? "" : root.getFileName().toString();
        }

        // Multiplayer
        if (mc.getCurrentServer() != null) {
            return mc.getCurrentServer().isRealm() ? "realms" : mc.getCurrentServer().ip;
        }

        return "";
    }

    @EventHandler
    private static void onTick(TickEvent.Post event) {
        if (screenToOpen != null && mc.screen == null) {
            mc.setScreen(screenToOpen);
            screenToOpen = null;
        }
    }

    public static Vec3 getPlayerSpeed() {
        if (mc.player == null) return Vec3.ZERO;

        double tX = mc.player.getX() - mc.player.xo;
        double tY = mc.player.getY() - mc.player.yo;
        double tZ = mc.player.getZ() - mc.player.zo;

        tX *= 20;
        tY *= 20;
        tZ *= 20;

        return new Vec3(tX, tY, tZ);
    }

    public static Vec3 vec3(BlockPos pos) {
        return new Vec3(pos.getX(), pos.getY(), pos.getZ());
    }

    public static boolean isFood(ItemStack stack) {
        return isFood(stack.getItem());
    }

    public static boolean isFood(Item item) {
        return item.components().has(DataComponents.FOOD) && item.components().has(DataComponents.CONSUMABLE);
    }

    public static int getRenderDistance() {
        return mc.options.renderDistance().get();
    }

    // Void: Meteor walks the client chunk map through mixin accessors; here the loaded chunks around the player are
    // looked up through the public ClientChunkCache API instead.
    public static Iterable<ChunkAccess> chunks(boolean onlyWithLoadedNeighbours) {
        List<ChunkAccess> list = new ArrayList<>();
        if (mc.level == null || mc.player == null) return list;

        ClientChunkCache cache = mc.level.getChunkSource();
        int r = getRenderDistance() + 1;
        int pcx = SectionPos.blockToSectionCoord(mc.player.getBlockX());
        int pcz = SectionPos.blockToSectionCoord(mc.player.getBlockZ());

        for (int cx = pcx - r; cx <= pcx + r; cx++) {
            for (int cz = pcz - r; cz <= pcz + r; cz++) {
                LevelChunk chunk = cache.getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null || chunk.isEmpty()) continue;
                if (onlyWithLoadedNeighbours && !(cache.hasChunk(cx + 1, cz) && cache.hasChunk(cx - 1, cz) && cache.hasChunk(cx, cz + 1) && cache.hasChunk(cx, cz - 1))) continue;
                list.add(chunk);
            }
        }

        return list;
    }

    public static Iterable<ChunkAccess> chunks() {
        return chunks(false);
    }

    /** Level of an enchantment on a stack (0 when absent). Void: reads the stack's enchantment component directly. */
    public static void getEnchantments(ItemStack itemStack, Object2IntMap<Holder<Enchantment>> enchantments) {
        enchantments.clear();

        if (!itemStack.isEmpty()) {
            Set<Object2IntMap.Entry<Holder<Enchantment>>> itemEnchantments = itemStack.getItem() == Items.ENCHANTED_BOOK
                ? itemStack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).entrySet()
                : itemStack.getEnchantments().entrySet();

            for (Object2IntMap.Entry<Holder<Enchantment>> entry : itemEnchantments) {
                enchantments.put(entry.getKey(), entry.getIntValue());
            }
        }
    }

    public static int getEnchantmentLevel(Object2IntMap<Holder<Enchantment>> itemEnchantments, ResourceKey<Enchantment> enchantment) {
        for (Object2IntMap.Entry<Holder<Enchantment>> entry : Object2IntMaps.fastIterable(itemEnchantments)) {
            if (entry.getKey().is(enchantment)) return entry.getIntValue();
        }
        return 0;
    }

    public static int getEnchantmentLevel(ItemStack itemStack, ResourceKey<Enchantment> enchantment) {
        if (itemStack.isEmpty()) return 0;
        for (Object2IntMap.Entry<Holder<Enchantment>> entry : itemStack.getEnchantments().entrySet()) {
            if (entry.getKey().is(enchantment)) return entry.getIntValue();
        }
        return 0;
    }

    @SafeVarargs
    public static boolean hasEnchantments(ItemStack itemStack, ResourceKey<Enchantment>... enchantments) {
        if (itemStack.isEmpty()) return false;
        for (ResourceKey<Enchantment> enchantment : enchantments) {
            if (getEnchantmentLevel(itemStack, enchantment) <= 0) return false;
        }
        return true;
    }

    public static boolean hasEnchantment(ItemStack itemStack, ResourceKey<Enchantment> enchantmentKey) {
        return getEnchantmentLevel(itemStack, enchantmentKey) > 0;
    }

    public static void leftClick() {
        // check if a screen is open
        // see net.minecraft.client.Mouse.lockCursor
        // see net.minecraft.client.MinecraftClient.tick
        IMinecraft im = (IMinecraft) mc;
        int attackCooldown = im.void$getMissTime();
        if (attackCooldown == 10000) {
            im.void$setMissTime(0);
        }

        mc.options.keyAttack.setDown(true);
        im.void$startAttack();
        mc.options.keyAttack.setDown(false);
    }

    public static void rightClick() {
        ((IMinecraft) mc).void$rightClick();
    }

    public static boolean openContainer(ItemStack itemStack, ItemStack[] contents, boolean pause) {
        if (hasItems(itemStack) || itemStack.getItem() == Items.ENDER_CHEST) {
            Utils.getItemsInContainerItem(itemStack, contents);
            if (pause) screenToOpen = new PeekScreen(itemStack, contents);
            else mc.setScreen(new PeekScreen(itemStack, contents));
            return true;
        }

        return false;
    }

    /** Void: reads only the container component (Meteor also reads raw block-entity NBT). */
    public static void getItemsInContainerItem(ItemStack itemStack, ItemStack[] items) {
        if (itemStack.getItem() == Items.ENDER_CHEST) {
            for (int i = 0; i < EChestMemory.ITEMS.size(); i++) {
                items[i] = EChestMemory.ITEMS.get(i);
            }

            return;
        }

        Arrays.fill(items, ItemStack.EMPTY);
        ItemContainerContents container = itemStack.get(DataComponents.CONTAINER);
        if (container == null) return;

        NonNullList<ItemStack> stacks = NonNullList.withSize(items.length, ItemStack.EMPTY);
        container.copyInto(stacks);
        for (int i = 0; i < items.length; i++) items[i] = stacks.get(i);
    }

    public static Color getShulkerColor(ItemStack shulkerItem) {
        if (shulkerItem.getItem() instanceof BlockItem blockItem) {
            Block block = blockItem.getBlock();
            if (block == Blocks.ENDER_CHEST) return BetterTooltips.ECHEST_COLOR;

            if (block instanceof ShulkerBoxBlock shulkerBlock) {
                DyeColor dye = shulkerBlock.getColor();
                if (dye == null) return WHITE;

                final int color = dye.getTextureDiffuseColor();
                return new Color((color >> 16) & 0xFF, (color >> 8) & 0xFF, color & 0xFF, 255);
            }
        }

        return WHITE;
    }

    public static boolean hasItems(ItemStack itemStack) {
        ItemContainerContents container = itemStack.get(DataComponents.CONTAINER);
        return container != null && container.nonEmptyItems().iterator().hasNext();
    }

    public static void addEnchantment(ItemStack itemStack, Holder<Enchantment> enchantment, int level) {
        ItemEnchantments.Mutable b = new ItemEnchantments.Mutable(EnchantmentHelper.getEnchantmentsForCrafting(itemStack));
        b.set(enchantment, level);

        EnchantmentHelper.setEnchantments(itemStack, b.toImmutable());
    }

    public static void clearEnchantments(ItemStack itemStack) {
        EnchantmentHelper.updateEnchantments(itemStack, components -> components.removeIf(a -> true));
    }

    public static void removeEnchantment(ItemStack itemStack, Enchantment enchantment) {
        EnchantmentHelper.updateEnchantments(itemStack, components -> components.removeIf(enchantment1 -> enchantment1.value().equals(enchantment)));
    }

    public static String getEnchantSimpleName(Holder<Enchantment> enchantment, int length) {
        String name = Names.get(enchantment);
        return name.length() > length ? name.substring(0, length) : name;
    }

    public static Iterable<BlockEntity> blockEntities() {
        List<BlockEntity> list = new ArrayList<>();
        for (ChunkAccess chunk : chunks(false)) {
            if (chunk instanceof LevelChunk levelChunk) list.addAll(levelChunk.getBlockEntities().values());
        }
        return list;
    }

    // Void: 0 before the window exists (systems load during client init; the HUD loads element positions then
    // and recomputes them every frame)
    public static int getWindowWidth() {
        return mc.getWindow() == null ? 0 : mc.getWindow().getWidth();
    }

    public static int getWindowHeight() {
        return mc.getWindow() == null ? 0 : mc.getWindow().getHeight();
    }

    public static boolean searchTextDefault(String text, String filter, boolean caseSensitive) {
        return searchInWords(text, filter) > 0 || searchLevenshteinDefault(text, filter, caseSensitive) < text.length() / 2;
    }

    public static int searchLevenshteinDefault(String text, String filter, boolean caseSensitive) {
        return levenshteinDistance(caseSensitive ? filter : filter.toLowerCase(Locale.ROOT), caseSensitive ? text : text.toLowerCase(Locale.ROOT), 1, 8, 8);
    }

    public static int searchInWords(String text, String filter) {
        if (filter.isEmpty()) return 1;

        int wordsFound = 0;
        text = text.toLowerCase(Locale.ROOT);
        String[] words = filter.toLowerCase(Locale.ROOT).split(" ");

        for (String word : words) {
            if (!text.contains(word)) return 0;
            wordsFound += StringUtils.countMatches(text, word);
        }

        return wordsFound;
    }

    public static int levenshteinDistance(String from, String to, int insCost, int subCost, int delCost) {
        int textLength = from.length();
        int filterLength = to.length();

        if (textLength == 0) return filterLength * insCost;
        if (filterLength == 0) return textLength * delCost;

        // Populate matrix
        int[][] d = new int[textLength + 1][filterLength + 1];

        for (int i = 0; i <= textLength; i++) {
            d[i][0] = i * delCost;
        }

        for (int j = 0; j <= filterLength; j++) {
            d[0][j] = j * insCost;
        }

        // Find best route
        for (int i = 1; i <= textLength; i++) {
            for (int j = 1; j <= filterLength; j++) {
                int sCost = d[i - 1][j - 1] + (from.charAt(i - 1) == to.charAt(j - 1) ? 0 : subCost);
                int dCost = d[i - 1][j] + delCost;
                int iCost = d[i][j - 1] + insCost;
                d[i][j] = Math.min(Math.min(dCost, iCost), sCost);
            }
        }

        return d[textLength][filterLength];
    }

    public static double squaredDistance(double x1, double y1, double z1, double x2, double y2, double z2) {
        double dX = x2 - x1;
        double dY = y2 - y1;
        double dZ = z2 - z1;
        return dX * dX + dY * dY + dZ * dZ;
    }

    public static double distance(double x1, double y1, double z1, double x2, double y2, double z2) {
        double dX = x2 - x1;
        double dY = y2 - y1;
        double dZ = z2 - z1;
        return Math.sqrt(dX * dX + dY * dY + dZ * dZ);
    }

    public static String nameToTitle(String name) {
        return Arrays.stream(name.split("-")).map(StringUtils::capitalize).collect(Collectors.joining(" "));
    }

    public static String titleToName(String title) {
        return title.replace(" ", "-").toLowerCase(Locale.ROOT);
    }

    public static String getWorldTime() {
        if (mc.level == null) return "00:00";

        int ticks = (int) (mc.level.getGameTime() % 24000);
        ticks += 6000;
        if (ticks > 24000) ticks -= 24000;

        return String.format("%02d:%02d", ticks / 1000, (int) (ticks % 1000 / 1000.0 * 60));
    }

    /** Void: resources are (re)loading while the loading overlay is shown (Meteor reads the reload state tracker). */
    public static boolean isLoading() {
        return mc == null || mc.getOverlay() instanceof net.minecraft.client.gui.screens.LoadingOverlay;
    }

    public static boolean canUpdate() {
        return mc != null && mc.level != null && mc.player != null;
    }

    public static int random(int min, int max) {
        return random.nextInt(max - min) + min;
    }

    public static double random(double min, double max) {
        return min + (max - min) * random.nextDouble();
    }

    public static boolean isShulker(Item item) {
        return Block.byItem(item) instanceof ShulkerBoxBlock;
    }

    public static boolean isThrowable(Item item) {
        return item instanceof ExperienceBottleItem || item instanceof BowItem || item instanceof CrossbowItem || item instanceof SnowballItem || item instanceof EggItem || item instanceof EnderpearlItem || item instanceof SplashPotionItem || item instanceof LingeringPotionItem || item instanceof FishingRodItem || item instanceof TridentItem;
    }

    public static Color lerp(Color first, Color second, float v) {
        return new Color(
            (int) (first.r * (1 - v) + second.r * v),
            (int) (first.g * (1 - v) + second.g * v),
            (int) (first.b * (1 - v) + second.b * v)
        );
    }

    public static Vector3d set(Vector3d vec, Vec3 v) {
        vec.x = v.x;
        vec.y = v.y;
        vec.z = v.z;

        return vec;
    }

    public static Vector3d set(Vector3d vec, Entity entity, double tickDelta) {
        vec.x = Mth.lerp(tickDelta, entity.xOld, entity.getX());
        vec.y = Mth.lerp(tickDelta, entity.yOld, entity.getY());
        vec.z = Mth.lerp(tickDelta, entity.zOld, entity.getZ());

        return vec;
    }

    public static boolean nameFilter(String text, char character) {
        return (character >= 'a' && character <= 'z') || (character >= 'A' && character <= 'Z') || (character >= '0' && character <= '9') || character == '_' || character == '-' || character == '.' || character == ' ';
    }

    public static boolean fileNameFilter(String text, char character) {
        return (character >= 'a' && character <= 'z') || (character >= 'A' && character <= 'Z') || (character >= '0' && character <= '9') || character == '_' || character == '-' || character == ' ';
    }

    public static boolean ipFilter(String text, char character) {
        if (text.contains(":") && character == ':') return false;
        return (character >= 'a' && character <= 'z') || (character >= 'A' && character <= 'Z') || (character >= '0' && character <= '9') || character == '.' || character == '-' || character == ':';
    }
}
