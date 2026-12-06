/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Void: core part only - map, book, banner, bucket-entity and bundle previews and open-contents follow later.
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/systems/modules/render/BetterTooltips.java
 */

package com.axell.voidclient.client.meteor.systems.modules.render;

import com.axell.voidclient.client.meteor.events.game.ItemStackTooltipEvent;
import com.axell.voidclient.client.meteor.events.render.TooltipDataEvent;
import com.axell.voidclient.client.meteor.settings.*;
import com.axell.voidclient.client.meteor.systems.modules.Categories;
import com.axell.voidclient.client.meteor.systems.modules.Module;
import com.axell.voidclient.client.meteor.utils.Utils;
import com.axell.voidclient.client.meteor.utils.misc.ByteCountDataOutput;
import com.axell.voidclient.client.meteor.utils.misc.Keybind;
import com.axell.voidclient.client.meteor.utils.player.EChestMemory;
import com.axell.voidclient.client.meteor.utils.render.color.Color;
import com.axell.voidclient.client.meteor.utils.tooltip.ContainerTooltipComponent;
import com.axell.voidclient.client.meteor.utils.tooltip.TextTooltipComponent;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.SuspiciousStewEffects;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import static com.axell.voidclient.client.meteor.VoidCore.mc;
import static com.mojang.blaze3d.platform.InputConstants.KEY_LALT;

public class BetterTooltips extends Module {
    public static final Color ECHEST_COLOR = new Color(0, 50, 50);
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgPreviews = settings.createGroup("Previews");
    private final SettingGroup sgOther = settings.createGroup("Other");
    private final SettingGroup sgHideFlags = settings.createGroup("Hide Flags");

    // General

    private final Setting<DisplayWhen> displayWhen = sgGeneral.add(new EnumSetting.Builder<DisplayWhen>()
        .name("display-when")
        .description("When to display previews.")
        .defaultValue(DisplayWhen.Keybind)
        .build()
    );

    private final Setting<Keybind> keybind = sgGeneral.add(new KeybindSetting.Builder()
        .name("keybind")
        .description("The bind for keybind mode.")
        .defaultValue(Keybind.fromKey(KEY_LALT))
        .visible(() -> displayWhen.get() == DisplayWhen.Keybind)
        .build()
    );

    // Previews

    private final Setting<Boolean> shulkers = sgPreviews.add(new BoolSetting.Builder()
        .name("containers")
        .description("Shows a preview of a containers when hovering over it in an inventory.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> shulkerCompactTooltip = sgPreviews.add(new BoolSetting.Builder()
        .name("compact-shulker-tooltip")
        .description("Compacts the lines of the shulker tooltip.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> echest = sgPreviews.add(new BoolSetting.Builder()
        .name("echests")
        .description("Shows a preview of your echest when hovering over it in an inventory.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> foodInfo = sgPreviews.add(new BoolSetting.Builder()
        .name("food-info")
        .description("Shows hunger and saturation values for food items.")
        .defaultValue(true)
        .build()
    );

    // Extras

    public final Setting<Boolean> byteSize = sgOther.add(new BoolSetting.Builder()
        .name("byte-size")
        .description("Displays an item's size in bytes in the tooltip.")
        .defaultValue(true)
        .build()
    );

    private final Setting<SortSize> sizeType = sgOther.add(new EnumSetting.Builder<SortSize>()
        .name("byte-size-format")
        .description("The format by which to display the item's byte size.")
        .defaultValue(SortSize.Dynamic)
        .visible(byteSize::get)
        .build()
    );

    private final Setting<Boolean> statusEffects = sgOther.add(new BoolSetting.Builder()
        .name("status-effects")
        .description("Adds list of status effects to tooltips of food items.")
        .defaultValue(true)
        .build()
    );

    // Hide flags

    public final Setting<Boolean> tooltip = sgHideFlags.add(new BoolSetting.Builder()
        .name("tooltip")
        .description("Show the tooltip when it's hidden.")
        .defaultValue(false)
        .build()
    );

    public final Setting<Boolean> additional = sgHideFlags.add(new BoolSetting.Builder()
        .name("tooltip-components")
        .description("Shows tooltip components when they're hidden - e.g. enchantments, attributes, lore, etc.")
        .defaultValue(false)
        .build()
    );

    private static final ItemStack[] PREVIEW = new ItemStack[27];

    public BetterTooltips() {
        super(Categories.Render, "better-tooltips", "Displays more useful tooltips for certain items.");
    }

    @EventHandler
    private void appendTooltip(ItemStackTooltipEvent event) {
        // Hide hidden (empty) tooltips unless the tooltip hide flag setting is true.
        if (!tooltip.get() && event.list().isEmpty()) {
            // Hold-to-preview tooltip text is always added when needed.
            appendPreviewTooltipText(event, false);
            return;
        }

        // Status effects
        if (statusEffects.get()) {
            if (event.itemStack().getItem() == Items.SUSPICIOUS_STEW) {
                SuspiciousStewEffects stewEffectsComponent = event.itemStack().get(DataComponents.SUSPICIOUS_STEW_EFFECTS);
                if (stewEffectsComponent != null) {
                    for (SuspiciousStewEffects.Entry effectTag : stewEffectsComponent.effects()) {
                        MobEffectInstance effect = new MobEffectInstance(effectTag.effect(), effectTag.duration(), 0);
                        event.appendStart(getStatusText(effect));
                    }
                }
            } else {
                Consumable consumable = event.itemStack().get(DataComponents.CONSUMABLE);
                if (consumable != null) {
                    consumable.onConsumeEffects().stream()
                        .filter(ApplyStatusEffectsConsumeEffect.class::isInstance)
                        .map(ApplyStatusEffectsConsumeEffect.class::cast)
                        .flatMap(apply -> apply.effects().stream())
                        .forEach(effect -> event.appendStart(getStatusText(effect)));
                }
            }
        }

        // Food info
        if (foodInfo.get() && event.itemStack().has(DataComponents.FOOD)) {
            FoodProperties food = event.itemStack().get(DataComponents.FOOD);
            // Those emojis really look like in-game hunger bar
            event.appendStart(Component.literal(String.format("\uD83C\uDF56 %d (\uD83D\uDC9B %.1f)", food.nutrition(), food.saturation())).withStyle(ChatFormatting.GRAY));
        }

        // Item size tooltip
        if (byteSize.get()) {
            Optional<Tag> encoded = ItemStack.CODEC.encodeStart(mc.player.registryAccess().createSerializationContext(NbtOps.INSTANCE), event.itemStack()).result();
            if (encoded.isPresent()) {
                try {
                    encoded.get().write(ByteCountDataOutput.INSTANCE);

                    int byteCount = ByteCountDataOutput.INSTANCE.getCount();
                    String count = switch (sizeType.get()) {
                        case Bytes -> String.format("%d bytes", byteCount);
                        case Kilobytes -> String.format("%.2f kB", byteCount / 1024f);
                        case Megabytes -> String.format("%.4f MB", byteCount / 1048576f);
                        case Dynamic -> {
                            if (byteCount >= 1048576) yield String.format("%.2f MB", byteCount / 1048576f);
                            else if (byteCount >= 1024) yield String.format("%.2f kB", byteCount / 1024f);
                            else yield String.format("%d bytes", byteCount);
                        }
                    };

                    ByteCountDataOutput.INSTANCE.reset();

                    event.appendEnd(Component.literal(count).withStyle(ChatFormatting.DARK_GRAY));
                } catch (Exception e) {
                    ByteCountDataOutput.INSTANCE.reset();
                    event.appendEnd(Component.literal("Error getting bytes.").withStyle(ChatFormatting.RED));
                }
            } else {
                event.appendEnd(Component.literal("Error getting bytes.").withStyle(ChatFormatting.RED));
            }
        }

        // Hold to preview tooltip
        appendPreviewTooltipText(event, true);
    }

    @EventHandler
    private void getTooltipData(TooltipDataEvent event) {
        // Container preview
        if (previewShulkers() && Utils.hasItems(event.itemStack)) {
            Utils.getItemsInContainerItem(event.itemStack, PREVIEW);
            event.tooltipData = new ContainerTooltipComponent(PREVIEW, Utils.getShulkerColor(event.itemStack));
        }

        // EChest preview
        else if (event.itemStack.getItem() == Items.ENDER_CHEST && previewEChest()) {
            event.tooltipData = EChestMemory.isKnown()
                ? new ContainerTooltipComponent(EChestMemory.ITEMS.toArray(ItemStack[]::new), ECHEST_COLOR)
                : new TextTooltipComponent(Component.literal("Unknown inventory.").withStyle(ChatFormatting.DARK_RED));
        }
    }

    /** Void: takes the container's stacks (Meteor: optional item templates, a 26.x type). */
    public void applyCompactShulkerTooltip(List<ItemStack> stacks, Consumer<Component> textConsumer) {
        Object2IntMap<Item> counts = new Object2IntOpenHashMap<>();

        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) continue;

            int count = counts.getInt(stack.getItem());
            counts.put(stack.getItem(), count + stack.getCount());
        }

        counts.keySet().stream().sorted(Comparator.comparingInt(value -> -counts.getInt(value))).limit(5).forEach(item -> {
            MutableComponent mutableText = new ItemStack(item).getHoverName().plainCopy();
            mutableText.append(Component.literal(" x").append(String.valueOf(counts.getInt(item))).withStyle(ChatFormatting.GRAY));
            textConsumer.accept(mutableText);
        });

        if (counts.size() > 5) {
            textConsumer.accept((Component.translatable("item.container.more_items", counts.size() - 5)).withStyle(ChatFormatting.ITALIC));
        }
    }

    private void appendPreviewTooltipText(ItemStackTooltipEvent event, boolean spacer) {
        boolean showPreviewText = !isPressed() && (
            shulkers.get() && Utils.hasItems(event.itemStack())
                || (event.itemStack().getItem() == Items.ENDER_CHEST && echest.get())
        );

        if (showPreviewText) {
            // we don't want to add the spacer if the tooltip is hidden
            if (spacer) event.appendEnd(Component.literal(""));
            event.appendEnd(Component.literal("Hold " + ChatFormatting.YELLOW + keybind + ChatFormatting.RESET + " to preview"));
        }
    }

    private MutableComponent getStatusText(MobEffectInstance effect) {
        MutableComponent text = Component.translatable(effect.getDescriptionId());
        if (effect.getAmplifier() != 0) {
            text.append(String.format(" %d (%s)", effect.getAmplifier() + 1, MobEffectUtil.formatDuration(effect, 1, mc.level.tickRateManager().tickrate()).getString()));
        } else {
            text.append(String.format(" (%s)", MobEffectUtil.formatDuration(effect, 1, mc.level.tickRateManager().tickrate()).getString()));
        }

        if (effect.getEffect().value().isBeneficial()) return text.withStyle(ChatFormatting.BLUE);
        return text.withStyle(ChatFormatting.RED);
    }

    public boolean previewShulkers() {
        return isActive() && isPressed() && shulkers.get();
    }

    public boolean shulkerCompactTooltip() {
        return isActive() && shulkerCompactTooltip.get();
    }

    private boolean previewEChest() {
        return isPressed() && echest.get();
    }

    private boolean isPressed() {
        return (keybind.get().isPressed() && displayWhen.get() == DisplayWhen.Keybind) || displayWhen.get() == DisplayWhen.Always;
    }

    public enum DisplayWhen {
        Keybind,
        Always
    }

    public enum SortSize {
        Bytes,
        Kilobytes,
        Megabytes,
        Dynamic
    }
}
