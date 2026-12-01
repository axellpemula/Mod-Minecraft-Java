package com.axell.hardcoretools.item;

import com.axell.hardcoretools.HardcoreToolsMod;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

public final class HardcoreItems {
	public static final RegistryKey<Item> WHEEL_OF_ADAPTATION_KEY = RegistryKey.of(
			RegistryKeys.ITEM,
			Identifier.of(HardcoreToolsMod.MOD_ID, "wheel_of_adaptation")
	);

	public static final Item WHEEL_OF_ADAPTATION = Items.register(
			WHEEL_OF_ADAPTATION_KEY,
			WheelOfAdaptationItem::new,
			new Item.Settings()
					.maxCount(1)
					.rarity(Rarity.EPIC)
					.fireproof()
	);

	public static final RegistryKey<Item> BUILDER_WAND_KEY = RegistryKey.of(
			RegistryKeys.ITEM,
			Identifier.of(HardcoreToolsMod.MOD_ID, "builder_wand")
	);

	public static final Item BUILDER_WAND = Items.register(
			BUILDER_WAND_KEY,
			BuilderWandItem::new,
			new Item.Settings()
					.maxCount(1)
					.rarity(Rarity.RARE)
					.fireproof()
	);

	public static final RegistryKey<Item> BLUEPRINT_SCANNER_KEY = RegistryKey.of(
			RegistryKeys.ITEM,
			Identifier.of(HardcoreToolsMod.MOD_ID, "blueprint_scanner")
	);

	public static final Item BLUEPRINT_SCANNER = Items.register(
			BLUEPRINT_SCANNER_KEY,
			BlueprintScannerItem::new,
			new Item.Settings()
					.maxCount(1)
					.rarity(Rarity.RARE)
					.fireproof()
	);

	private HardcoreItems() {
	}

	public static void register() {
		ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT).register(entries -> {
			entries.add(WHEEL_OF_ADAPTATION);
		});
		ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries -> {
			entries.add(BUILDER_WAND);
			entries.add(BLUEPRINT_SCANNER);
		});
	}
}
