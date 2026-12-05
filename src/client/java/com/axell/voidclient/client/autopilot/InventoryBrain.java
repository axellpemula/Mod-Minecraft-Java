package com.axell.voidclient.client.autopilot;

import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import com.axell.voidclient.autopilot.AutoPilotOre;
import com.axell.voidclient.compat.McCompat;

/**
 * Inventory knowledge for the Auto Pilot: best tool / weapon / food lookup, junk & loot
 * classification and the low-level "click a slot like a player would" helpers.
 */
final class InventoryBrain {
	private InventoryBrain() {
	}

	static final Set<Item> JUNK = Set.of(
			Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, Items.DIRT, Items.GRAVEL, Items.ANDESITE,
			Items.DIORITE, Items.GRANITE, Items.TUFF, Items.NETHERRACK, Items.CALCITE, Items.BASALT,
			Items.SMOOTH_BASALT, Items.DRIPSTONE_BLOCK, Items.POINTED_DRIPSTONE, Items.SAND, Items.RED_SAND,
			Items.SANDSTONE, Items.MOSSY_COBBLESTONE, Items.ROTTEN_FLESH, Items.SPIDER_EYE, Items.POISONOUS_POTATO,
			Items.DEEPSLATE, Items.STONE, Items.BLACKSTONE, Items.SOUL_SAND, Items.SOUL_SOIL, Items.CLAY_BALL,
			Items.FLINT, Items.MOSS_BLOCK, Items.ROOTED_DIRT, Items.AMETHYST_SHARD
	);

	static final Set<Item> LOOT = Set.of(
			Items.COAL, Items.RAW_COPPER, Items.RAW_IRON, Items.RAW_GOLD, Items.REDSTONE, Items.LAPIS_LAZULI,
			Items.DIAMOND, Items.EMERALD, Items.QUARTZ, Items.ANCIENT_DEBRIS, Items.GOLD_NUGGET,
			Items.IRON_INGOT, Items.GOLD_INGOT, Items.COPPER_INGOT, Items.NETHERITE_SCRAP
	);

	private static final Set<Item> BAD_FOOD = Set.of(
			Items.ROTTEN_FLESH, Items.SPIDER_EYE, Items.POISONOUS_POTATO, Items.PUFFERFISH,
			Items.CHICKEN, Items.SUSPICIOUS_STEW, Items.CHORUS_FRUIT
	);

	/** Approximate nutrition + saturation, used only to rank foods. Unknown foods score 4. */
	private static final Map<Item, Float> FOOD_SCORE = Map.ofEntries(
			Map.entry(Items.COOKED_BEEF, 20.8F), Map.entry(Items.COOKED_PORKCHOP, 20.8F),
			Map.entry(Items.GOLDEN_CARROT, 20.4F), Map.entry(Items.COOKED_MUTTON, 15.6F),
			Map.entry(Items.COOKED_SALMON, 15.6F), Map.entry(Items.COOKED_CHICKEN, 13.2F),
			Map.entry(Items.RABBIT_STEW, 22.0F), Map.entry(Items.MUSHROOM_STEW, 13.2F),
			Map.entry(Items.BEETROOT_SOUP, 13.2F), Map.entry(Items.BAKED_POTATO, 11.0F),
			Map.entry(Items.BREAD, 11.0F), Map.entry(Items.COOKED_COD, 11.0F),
			Map.entry(Items.COOKED_RABBIT, 11.0F), Map.entry(Items.PUMPKIN_PIE, 12.8F),
			Map.entry(Items.APPLE, 6.4F), Map.entry(Items.CARROT, 6.6F), Map.entry(Items.BEEF, 4.8F),
			Map.entry(Items.PORKCHOP, 4.8F), Map.entry(Items.MUTTON, 3.2F), Map.entry(Items.SWEET_BERRIES, 2.4F),
			Map.entry(Items.GLOW_BERRIES, 2.4F), Map.entry(Items.MELON_SLICE, 3.2F), Map.entry(Items.COOKIE, 2.4F),
			Map.entry(Items.DRIED_KELP, 1.6F), Map.entry(Items.POTATO, 1.6F), Map.entry(Items.BEETROOT, 2.2F),
			Map.entry(Items.GOLDEN_APPLE, 13.6F), Map.entry(Items.ENCHANTED_GOLDEN_APPLE, 13.6F)
	);

	// ------------------------------------------------------------------ classification

	static boolean isNearlyBroken(ItemStack st) {
		return st.isDamageableItem() && st.getMaxDamage() - st.getDamageValue() <= 6;
	}

	static boolean isJunk(ItemStack st) {
		return !st.isEmpty() && JUNK.contains(st.getItem()) && !st.has(DataComponents.CUSTOM_NAME);
	}

	static boolean isLoot(ItemStack st) {
		if (st.isEmpty()) return false;
		if (LOOT.contains(st.getItem())) return true;
		return st.getItem() instanceof BlockItem bi && AutoPilotOre.byBlock(bi.getBlock()) != null;
	}

	static boolean isGoldenApple(ItemStack st) {
		return st.is(Items.GOLDEN_APPLE) || st.is(Items.ENCHANTED_GOLDEN_APPLE);
	}

	static boolean isEdible(ItemStack st, boolean allowGolden) {
		if (st.isEmpty() || !st.has(DataComponents.FOOD) || BAD_FOOD.contains(st.getItem())) return false;
		return allowGolden || !isGoldenApple(st);
	}

	static boolean isTorch(ItemStack st) {
		return st.is(Items.TORCH) || st.is(Items.SOUL_TORCH);
	}

	static boolean isWeapon(ItemStack st) {
		return st.is(ItemTags.SWORDS) || st.is(ItemTags.AXES);
	}

	// ------------------------------------------------------------------ armour & shield

	/** Armour slot index for an armour piece: 0 head, 1 chest, 2 legs, 3 feet; -1 = not armour. */
	static int armorSlot(ItemStack st) {
		if (st.isEmpty()) return -1;
		if (st.is(ItemTags.HEAD_ARMOR)) return 0;
		if (st.is(ItemTags.CHEST_ARMOR)) return 1;
		if (st.is(ItemTags.LEG_ARMOR)) return 2;
		if (st.is(ItemTags.FOOT_ARMOR)) return 3;
		return -1;
	}

	static EquipmentSlot equipmentSlot(int armorSlot) {
		return switch (armorSlot) {
			case 0 -> EquipmentSlot.HEAD;
			case 1 -> EquipmentSlot.CHEST;
			case 2 -> EquipmentSlot.LEGS;
			default -> EquipmentSlot.FEET;
		};
	}

	/** Protection tier of an armour piece (0 = none / about to break). Elytra & pumpkins are not armour. */
	static int armorRank(ItemStack st) {
		if (armorSlot(st) < 0 || isNearlyBroken(st)) return 0;
		String path = BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
		if (path.startsWith("netherite_")) return 6;
		if (path.startsWith("diamond_")) return 5;
		if (path.startsWith("iron_")) return 4;
		if (path.startsWith("chainmail_") || path.startsWith("turtle_") || path.startsWith("copper_")) return 3;
		if (path.startsWith("golden_")) return 2;
		return 1;
	}

	/** Inventory index of an armour piece that beats what is worn in its slot, or -1. */
	static int armorUpgrade(Inventory inv) {
		int best = -1, bestGain = 0;
		for (int i = 0; i < 36; i++) {
			ItemStack st = inv.getItem(i);
			int slot = armorSlot(st);
			if (slot < 0 || st.has(DataComponents.CUSTOM_NAME)) continue;
			int worn = armorRank(inv.player.getItemBySlot(equipmentSlot(slot)));
			int gain = armorRank(st) - worn;
			if (gain > bestGain) {
				bestGain = gain;
				best = i;
			}
		}
		return best;
	}

	static int findShield(Inventory inv) {
		for (int i = 0; i < 36; i++) {
			ItemStack st = inv.getItem(i);
			if (st.is(Items.SHIELD) && !isNearlyBroken(st)) return i;
		}
		return -1;
	}

	/** A shield waits in the inventory while the off hand is free (a totem of undying is never replaced). */
	static boolean wantsShieldEquipped(Inventory inv) {
		ItemStack off = inv.player.getOffhandItem();
		if (off.is(Items.SHIELD) && !isNearlyBroken(off)) return false;
		if (off.is(Items.TOTEM_OF_UNDYING)) return false;
		return findShield(inv) >= 0;
	}

	// ------------------------------------------------------------------ queries

	static int emptyMainSlots(Inventory inv) {
		int n = 0;
		for (int i = 0; i < 36; i++) {
			if (inv.getItem(i).isEmpty()) n++;
		}
		return n;
	}

	static int lootStacks(Inventory inv) {
		int n = 0;
		for (int i = 0; i < 36; i++) {
			if (isLoot(inv.getItem(i))) n++;
		}
		return n;
	}

	static int junkStacks(Inventory inv) {
		int n = 0;
		for (int i = 0; i < 36; i++) {
			if (isJunk(inv.getItem(i))) n++;
		}
		return n;
	}

	/** Inventory index (0..35) of the fastest usable tool for this block, or -1 to use the bare hand. */
	static int bestToolFor(Inventory inv, BlockState state) {
		int bestIdx = -1;
		float bestSpeed = 1.0F;
		boolean bestSuitable = !state.requiresCorrectToolForDrops();
		for (int i = 0; i < 36; i++) {
			ItemStack st = inv.getItem(i);
			if (st.isEmpty() || isNearlyBroken(st)) continue;
			float speed = st.getDestroySpeed(state);
			boolean suitable = st.isCorrectToolForDrops(state);
			if (state.requiresCorrectToolForDrops() && !suitable) continue;
			boolean better = (suitable && !bestSuitable) || speed > bestSpeed + 0.01F
					|| (Math.abs(speed - bestSpeed) <= 0.01F && bestIdx >= 0 && i < 9 && bestIdx >= 9);
			if (better) {
				bestIdx = i;
				bestSpeed = speed;
				bestSuitable = bestSuitable || suitable;
			}
		}
		return bestIdx;
	}

	/** Whether anything in the inventory can harvest this block (e.g. diamond ore needs an iron pickaxe). */
	static boolean canHarvest(Inventory inv, BlockState state) {
		if (!state.requiresCorrectToolForDrops()) return true;
		for (int i = 0; i < 36; i++) {
			ItemStack st = inv.getItem(i);
			if (!st.isEmpty() && !isNearlyBroken(st) && st.isCorrectToolForDrops(state)) return true;
		}
		return false;
	}

	static boolean hasPickaxe(Inventory inv) {
		for (int i = 0; i < 36; i++) {
			ItemStack st = inv.getItem(i);
			if (st.is(ItemTags.PICKAXES) && !isNearlyBroken(st)) return true;
		}
		return false;
	}

	/** Best melee weapon: swords before axes, then by material tier (max durability as a proxy). */
	static int bestWeapon(Inventory inv) {
		int bestIdx = -1;
		int bestScore = 0;
		for (int i = 0; i < 36; i++) {
			ItemStack st = inv.getItem(i);
			if (st.isEmpty() || isNearlyBroken(st)) continue;
			int score;
			if (st.is(ItemTags.SWORDS)) score = 10000 + st.getMaxDamage();
			else if (st.is(ItemTags.AXES)) score = 5000 + st.getMaxDamage();
			else continue;
			if (i < 9) score += 1; // tie-break: already on the hotbar
			if (score > bestScore) {
				bestScore = score;
				bestIdx = i;
			}
		}
		return bestIdx;
	}

	/** Best food for the current situation (golden apples are saved for emergencies). */
	static int bestFood(Inventory inv, boolean emergency) {
		int bestIdx = -1;
		float bestScore = 0;
		for (int i = 0; i < 36; i++) {
			ItemStack st = inv.getItem(i);
			if (!isEdible(st, emergency)) continue;
			float score = FOOD_SCORE.getOrDefault(st.getItem(), 4.0F);
			if (emergency && isGoldenApple(st)) score += 100.0F;
			if (i < 9) score += 0.5F;
			if (score > bestScore) {
				bestScore = score;
				bestIdx = i;
			}
		}
		return bestIdx;
	}

	static int findTorch(Inventory inv) {
		for (int i = 0; i < 36; i++) {
			if (isTorch(inv.getItem(i))) return i;
		}
		return -1;
	}

	// ------------------------------------------------------------------ actions

	/** PlayerScreenHandler slot id for an inventory index (hotbar 0..8 → 36..44, main 9..35 → 9..35). */
	static int handlerSlot(int invIndex) {
		return invIndex < 9 ? 36 + invIndex : invIndex;
	}

	/**
	 * Ensures the item at {@code invIndex} is on the hotbar and selected. Items in the main
	 * inventory are swapped into {@code preferredHotbar} using the same packet a number-key
	 * swap in the inventory screen sends; the hotbar slot is then chosen by pressing the real
	 * hotbar key, so the selection becomes active on the next tick.
	 */
	static void selectSlot(Minecraft client, int invIndex, int preferredHotbar) {
		LocalPlayer p = client.player;
		if (p == null || client.gameMode == null || invIndex < 0) return;
		Inventory inv = p.getInventory();
		int hotbar = invIndex;
		if (invIndex >= 9) {
			hotbar = Math.max(0, Math.min(8, preferredHotbar));
			client.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, handlerSlot(invIndex), hotbar,
					ClickType.SWAP, p);
		}
		if (McCompat.selectedSlot(inv) != hotbar) {
			if (client.screen == null) {
				Hands.tapHotbar(client, hotbar); // press the real 1-9 key (applied next tick)
			} else {
				McCompat.setSelectedSlot(inv, hotbar); // keys aren't processed while a menu is open
			}
		}
	}

	static void throwStack(Minecraft client, int invIndex) {
		LocalPlayer p = client.player;
		if (p == null || client.gameMode == null) return;
		client.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, handlerSlot(invIndex), 1,
				ClickType.THROW, p);
	}

	/** Hotbar slot that is safest to overwrite (empty, junk, or least important). */
	static int spareHotbarSlot(Inventory inv, int avoid) {
		for (int i = 8; i >= 0; i--) {
			if (i != avoid && inv.getItem(i).isEmpty()) return i;
		}
		for (int i = 8; i >= 0; i--) {
			ItemStack st = inv.getItem(i);
			if (i != avoid && (isJunk(st) || isLoot(st))) return i;
		}
		for (int i = 8; i >= 0; i--) {
			ItemStack st = inv.getItem(i);
			if (i != avoid && !st.is(ItemTags.PICKAXES) && !isWeapon(st) && !isEdible(st, true) && !isTorch(st)
					&& !st.is(Items.SHIELD) && armorSlot(st) < 0) return i;
		}
		return avoid == 8 ? 7 : 8;
	}
}
