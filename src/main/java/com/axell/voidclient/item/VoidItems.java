package com.axell.voidclient.item;

import com.axell.voidclient.VoidMod;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;

import java.util.function.Function;

public final class VoidItems {
	public static final ResourceKey<Item> WHEEL_OF_ADAPTATION_KEY = ResourceKey.create(
			Registries.ITEM,
			Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "wheel_of_adaptation")
	);

	public static final Item WHEEL_OF_ADAPTATION = register(
			WHEEL_OF_ADAPTATION_KEY,
			WheelOfAdaptationItem::new,
			new Item.Properties()
					.stacksTo(1)
					.rarity(Rarity.EPIC)
					.fireResistant()
	);

	public static final ResourceKey<Item> BUILDER_WAND_KEY = ResourceKey.create(
			Registries.ITEM,
			Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "builder_wand")
	);

	public static final Item BUILDER_WAND = register(
			BUILDER_WAND_KEY,
			BuilderWandItem::new,
			new Item.Properties()
					.stacksTo(1)
					.rarity(Rarity.RARE)
					.fireResistant()
	);

	public static final ResourceKey<Item> BLUEPRINT_SCANNER_KEY = ResourceKey.create(
			Registries.ITEM,
			Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "blueprint_scanner")
	);

	public static final Item BLUEPRINT_SCANNER = register(
			BLUEPRINT_SCANNER_KEY,
			BlueprintScannerItem::new,
			new Item.Properties()
					.stacksTo(1)
					.rarity(Rarity.RARE)
					.fireResistant()
	);

	private VoidItems() {
	}

	/** Same as vanilla's item registration helper (removed from {@code Items} in 26.1). */
	private static <T extends Item> T register(ResourceKey<Item> key, Function<Item.Properties, T> factory, Item.Properties properties) {
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}

	public static void register() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(entries -> {
			entries.accept(WHEEL_OF_ADAPTATION);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
			entries.accept(BUILDER_WAND);
			entries.accept(BLUEPRINT_SCANNER);
		});
	}
}
