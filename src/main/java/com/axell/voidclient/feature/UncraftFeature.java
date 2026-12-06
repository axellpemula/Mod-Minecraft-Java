package com.axell.voidclient.feature;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.mixin.ShapedRecipeAccessor;
import com.axell.voidclient.mixin.ShapelessRecipeAccessor;

public final class UncraftFeature {
	// Raw base materials that should NOT reverse-craft into storage blocks or nuggets
	private static final Set<Item> RAW_BASE_ITEMS = Set.of(
			Items.COAL,
			Items.CHARCOAL,
			Items.RAW_COPPER,
			Items.COPPER_INGOT,
			Items.COPPER_NUGGET,
			Items.RAW_IRON,
			Items.IRON_INGOT,
			Items.IRON_NUGGET,
			Items.RAW_GOLD,
			Items.GOLD_INGOT,
			Items.GOLD_NUGGET,
			Items.REDSTONE,
			Items.LAPIS_LAZULI,
			Items.DIAMOND,
			Items.EMERALD,
			Items.QUARTZ,
			Items.AMETHYST_SHARD,
			Items.ANCIENT_DEBRIS,
			Items.NETHERITE_SCRAP,
			Items.NETHERITE_INGOT,
			Items.WHEAT,
			Items.SLIME_BALL,
			Items.HONEYCOMB,
			Items.DRIED_KELP,
			Items.BONE_MEAL
	);

	// Client-side synced recipe breakdowns so Uncraft UI works on dedicated multiplayer servers too
	private static final Map<Item, RecipeBreakdown> CLIENT_RECIPE_CACHE = new ConcurrentHashMap<>();
	// Server-side recipe lookup cache tied to the active ServerRecipeManager identity (auto-invalidates on /reload)
	private static volatile RecipeManager cachedServerRecipeManager = null;
	private static final Map<Item, java.util.Optional<RecipeBreakdown>> SERVER_RECIPE_CACHE = new ConcurrentHashMap<>();

	private UncraftFeature() {
	}

	public record UncraftCandidate(
			int slot,
			String slotTag,
			ItemStack sample,
			int availableCount,
			int requiredPerBatch,
			int maxBatches,
			int enchantCount
	) {
	}

	public record UncraftPlan(
			boolean canUncraft,
			String reason,
			int requiredInputCount,
			int maxBatches,
			List<ItemStack> rawMaterials,
			List<ItemStack> enchantBooks,
			boolean disenchantOnlyKeepBase
	) {
		public List<ItemStack> allOutputs() {
			List<ItemStack> all = new ArrayList<>(rawMaterials.size() + enchantBooks.size());
			all.addAll(rawMaterials);
			all.addAll(enchantBooks);
			return all;
		}
	}

	public record RecipeBreakdown(int outputCountPerBatch, List<ItemStack> ingredientsPerBatch) {
	}

	public static void updateClientRecipeCache(Map<Item, RecipeBreakdown> synced) {
		CLIENT_RECIPE_CACHE.clear();
		if (synced != null) {
			CLIENT_RECIPE_CACHE.putAll(synced);
		}
	}

	public static List<UncraftCandidate> collectUncraftableSlots(Level world, Inventory inv) {
		List<UncraftCandidate> result = new ArrayList<>();
		if (world == null || inv == null) {
			return result;
		}

		List<ItemStack> seenStackables = new ArrayList<>();
		// Scan Equipped Armor (39..36), Offhand (40), Hotbar (0..8), Bag (9..35)
		int[] order = new int[41];
		int idx = 0;
		for (int a = 39; a >= 36; a--) order[idx++] = a;
		order[idx++] = Inventory.SLOT_OFFHAND;
		for (int m = 0; m < 36; m++) order[idx++] = m;

		for (int slot : order) {
			ItemStack stack = getSlotStack(inv, slot);
			if (stack.isEmpty()) continue;

			ItemEnchantments ench = getEnchantComponent(stack);
			int enchCount = ench.size();

			// Multi-enchanted book can be split into separate Enchanted Books; single-enchant book is already extracted
			if (stack.is(Items.ENCHANTED_BOOK)) {
				if (enchCount >= 2) {
					result.add(new UncraftCandidate(slot, slotTag(slot), stack.copyWithCount(1), 1, 1, 1, enchCount));
				}
				continue;
			}

			RecipeBreakdown recipe = resolveRecipe(world, stack.getItem());
			if (recipe == null && enchCount == 0) {
				continue;
			}

			boolean uniqueGear = stack.getMaxStackSize() == 1 || enchCount > 0 || stack.isDamaged() || slot >= 36;
			int reqPerBatch = recipe != null ? recipe.outputCountPerBatch() : 1;

			if (uniqueGear) {
				if (1 >= reqPerBatch) {
					result.add(new UncraftCandidate(slot, slotTag(slot), stack.copyWithCount(1), 1, reqPerBatch, 1, enchCount));
				}
			} else {
				boolean alreadySeen = false;
				for (ItemStack prev : seenStackables) {
					if (ItemStack.isSameItemSameComponents(prev, stack)) {
						alreadySeen = true;
						break;
					}
				}
				if (alreadySeen) continue;
				seenStackables.add(stack.copyWithCount(1));

				int totalOwned = countMatchingMainAndOffhand(inv, slot);
				int maxBatches = totalOwned / Math.max(1, reqPerBatch);
				if (maxBatches >= 1) {
					result.add(new UncraftCandidate(slot, slotTag(slot), stack.copyWithCount(1), totalOwned, reqPerBatch, maxBatches, 0));
				}
			}
		}
		return result;
	}

	public static UncraftPlan buildPlan(Level world, Inventory inv, int slot, int requestedBatches, boolean splitBooks) {
		if (world == null || inv == null) {
			return new UncraftPlan(false, "Unavailable.", 0, 0, List.of(), List.of(), false);
		}
		ItemStack ref = getSlotStack(inv, slot);
		if (ref.isEmpty()) {
			return new UncraftPlan(false, "Select an item to uncraft below.", 0, 0, List.of(), List.of(), false);
		}

		ItemEnchantments ench = getEnchantComponent(ref);
		int enchCount = ench.size();

		// Case 1: Multi-Enchanted Book -> Split into individual Enchanted Books
		if (ref.is(Items.ENCHANTED_BOOK)) {
			if (enchCount < 2) {
				return new UncraftPlan(false, "This Enchanted Book already has a single enchantment.", 1, 0, List.of(), List.of(), false);
			}
			List<ItemStack> books = buildExtractedBooks(ench, true);
			return new UncraftPlan(true, "", 1, 1, List.of(), books, false);
		}

		RecipeBreakdown recipe = resolveRecipe(world, ref.getItem());
		boolean uniqueGear = ref.getMaxStackSize() == 1 || enchCount > 0 || ref.isDamaged() || slot >= 36;

		// Case 2: Non-craftable Enchanted Gear (e.g. Trident, Elytra, Chainmail) -> Extract Enchanted Books & return clean item!
		if (recipe == null) {
			if (enchCount == 0) {
				return new UncraftPlan(false, "No crafting recipe or enchantments on this item.", 1, 0, List.of(), List.of(), false);
			}
			ItemStack cleanBase = ref.copyWithCount(1);
			cleanBase.set(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
			List<ItemStack> books = buildExtractedBooks(ench, splitBooks);
			return new UncraftPlan(true, "", 1, 1, List.of(cleanBase), books, true);
		}

		// Case 3: Craftable / Netherite Item (with or without Enchantments)
		int reqPerBatch = Math.max(1, recipe.outputCountPerBatch());
		int available = uniqueGear ? 1 : countMatchingMainAndOffhand(inv, slot);
		int maxBatches = available / reqPerBatch;
		if (maxBatches <= 0) {
			return new UncraftPlan(false, "Need at least " + reqPerBatch + "x " + ref.getHoverName().getString() + " to uncraft 1 batch!", reqPerBatch, 0, List.of(), List.of(), false);
		}

		int batches = uniqueGear ? 1 : Math.max(1, Math.min(maxBatches, requestedBatches));
		int totalConsume = batches * reqPerBatch;

		List<ItemStack> rawOutputs = multiplyAndSplitStacks(recipe.ingredientsPerBatch(), batches);
		List<ItemStack> books = enchCount > 0 ? buildExtractedBooks(ench, splitBooks) : List.of();
		return new UncraftPlan(true, "", totalConsume, maxBatches, rawOutputs, books, false);
	}

	public static String executeUncraft(ServerPlayer player, int slot, int requestedBatches, boolean splitBooks) {
		ServerLevel world = McCompat.world(player);
		Inventory inv = player.getInventory();
		ItemStack ref = getSlotStack(inv, slot);
		if (ref.isEmpty()) {
			return null;
		}
		String sourceName = ref.getHoverName().getString();
		ItemStack matchTemplate = ref.copyWithCount(1);
		boolean uniqueSlotOnly = ref.getMaxStackSize() == 1 || getEnchantComponent(ref).size() > 0 || ref.isDamaged() || slot >= 36;

		UncraftPlan plan = buildPlan(world, inv, slot, requestedBatches, splitBooks);
		if (!plan.canUncraft()) {
			return null;
		}

		// Consume source item(s)
		if (uniqueSlotOnly) {
			ref.shrink(plan.requiredInputCount());
		} else {
			consumeStackableFromBag(inv, slot, matchTemplate, plan.requiredInputCount());
		}

		// Deliver all raw materials + extracted Enchanted Books
		for (ItemStack out : plan.allOutputs()) {
			if (out.isEmpty()) continue;
			ItemStack copy = out.copy();
			if (!inv.add(copy)) {
				player.drop(copy, false);
			}
		}
		player.inventoryMenu.broadcastChanges();

		world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.9F, 1.15F);
		if (!plan.enchantBooks().isEmpty()) {
			world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.95F, 1.15F);
		}
		world.sendParticles(ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getY() + 1.0, player.getZ(), 10, 0.35, 0.35, 0.35, 0.04);

		int bookCount = plan.enchantBooks().size();
		if (bookCount > 0 && plan.disenchantOnlyKeepBase()) {
			return "Extracted " + bookCount + (bookCount == 1 ? " Book" : " Books") + " from " + sourceName;
		}
		if (bookCount > 0) {
			return "Uncrafted " + sourceName + " + " + bookCount + (bookCount == 1 ? " Book" : " Books");
		}
		return "Uncrafted " + plan.requiredInputCount() + "x " + sourceName;
	}

	public static RecipeBreakdown resolveRecipe(Level world, Item targetItem) {
		if (targetItem == null || targetItem == Items.AIR || RAW_BASE_ITEMS.contains(targetItem)) {
			return null;
		}

		// 1. Explicit full raw-material deconstruction for Netherite Gear
		RecipeBreakdown netherite = resolveNetheriteGearBreakdown(targetItem);
		if (netherite != null) {
			return netherite;
		}

		if (world instanceof ServerLevel serverWorld) {
			return resolveRecipeFromManager(serverWorld.getServer().getRecipeManager(), targetItem);
		}

		return CLIENT_RECIPE_CACHE.get(targetItem);
	}

	public static RecipeBreakdown resolveRecipeFromManager(RecipeManager recipeManager, Item targetItem) {
		if (recipeManager == null || targetItem == null || targetItem == Items.AIR || RAW_BASE_ITEMS.contains(targetItem)) {
			return null;
		}

		if (cachedServerRecipeManager != recipeManager) {
			synchronized (SERVER_RECIPE_CACHE) {
				if (cachedServerRecipeManager != recipeManager) {
					SERVER_RECIPE_CACHE.clear();
					cachedServerRecipeManager = recipeManager;
				}
			}
		}

		java.util.Optional<RecipeBreakdown> cached = SERVER_RECIPE_CACHE.get(targetItem);
		if (cached != null) {
			return cached.orElse(null);
		}

		RecipeBreakdown computed = computeRecipeFromManager(recipeManager, targetItem);
		SERVER_RECIPE_CACHE.put(targetItem, java.util.Optional.ofNullable(computed));
		return computed;
	}

	private static RecipeBreakdown computeRecipeFromManager(RecipeManager recipeManager, Item targetItem) {
		RecipeBreakdown netherite = resolveNetheriteGearBreakdown(targetItem);
		if (netherite != null) {
			return netherite;
		}

		RecipeHolder<?> bestEntry = null;
		CraftingRecipe bestRecipe = null;
		ItemStack bestOut = ItemStack.EMPTY;
		int bestScore = Integer.MIN_VALUE;

		for (RecipeHolder<?> entry : recipeManager.getRecipes()) {
			if (!(entry.value() instanceof CraftingRecipe recipe)) {
				continue;
			}
			ItemStack out = getCraftingResult(recipe);
			if (out == null || out.isEmpty() || out.getItem() != targetItem) {
				continue;
			}
			List<Ingredient> ingredients = recipe.placementInfo().ingredients();
			if (ingredients == null || ingredients.isEmpty()) {
				continue;
			}

			String path = entry.id().identifier().getPath();
			String ns = entry.id().identifier().getNamespace();
			int score = 100;
			if ("minecraft".equals(ns)) score += 20;
			if (path.contains("_from_")) score -= 250;
			if (path.startsWith("dye_") || path.contains("recolor")) score -= 300;
			if (path.contains("repair")) score -= 400;

			int nonEmptyCount = 0;
			boolean selfLoop = false;
			for (Ingredient ing : ingredients) {
				if (ing == null || ing.isEmpty()) continue;
				Item firstMatch = firstMatchingItem(ing);
				if (firstMatch == null || firstMatch == Items.AIR) continue;
				nonEmptyCount++;
				if (firstMatch == targetItem) {
					selfLoop = true;
				}
			}
			if (nonEmptyCount == 0 || selfLoop) {
				continue;
			}
			score += nonEmptyCount * 12;
			if (out.getCount() == 1) score += 15;

			if (score > bestScore) {
				bestScore = score;
				bestEntry = entry;
				bestRecipe = recipe;
				bestOut = out;
			}
		}

		if (bestEntry == null || bestRecipe == null || bestOut.isEmpty()) {
			return null;
		}

		int outCount = Math.max(1, bestOut.getCount());

		Map<Item, Integer> tally = new LinkedHashMap<>();
		for (Ingredient ing : bestRecipe.placementInfo().ingredients()) {
			if (ing == null || ing.isEmpty()) continue;
			Item ingItem = firstMatchingItem(ing);
			if (ingItem == null || ingItem == Items.AIR || !ingItem.getCraftingRemainder().isEmpty()) {
				continue;
			}
			tally.merge(ingItem, 1, Integer::sum);
		}
		if (tally.isEmpty()) {
			return null;
		}

		List<ItemStack> merged = new ArrayList<>();
		for (Map.Entry<Item, Integer> e : tally.entrySet()) {
			merged.add(new ItemStack(e.getKey(), e.getValue()));
		}
		return new RecipeBreakdown(outCount, merged);
	}

	private static ItemStack getCraftingResult(CraftingRecipe recipe) {
		if (recipe instanceof ShapedRecipe shaped) {
			return ((ShapedRecipeAccessor) shaped).void$getResult();
		}
		if (recipe instanceof ShapelessRecipe shapeless) {
			return ((ShapelessRecipeAccessor) shapeless).void$getResult();
		}
		return ItemStack.EMPTY;
	}

	private static Item firstMatchingItem(Ingredient ingredient) {
		return ingredient.items()
				.map(Holder::value)
				.findFirst()
				.orElse(null);
	}

	private static RecipeBreakdown resolveNetheriteGearBreakdown(Item item) {
		if (item == Items.NETHERITE_SWORD) return netheriteWithDiamondsAndSticks(2, 1);
		//? if >=1.21.11
		if (item == Items.NETHERITE_SPEAR) return netheriteWithDiamondsAndSticks(1, 2);
		if (item == Items.NETHERITE_PICKAXE) return netheriteWithDiamondsAndSticks(3, 2);
		if (item == Items.NETHERITE_AXE) return netheriteWithDiamondsAndSticks(3, 2);
		if (item == Items.NETHERITE_SHOVEL) return netheriteWithDiamondsAndSticks(1, 2);
		if (item == Items.NETHERITE_HOE) return netheriteWithDiamondsAndSticks(2, 2);
		if (item == Items.NETHERITE_HELMET) return netheriteWithDiamondsAndSticks(5, 0);
		if (item == Items.NETHERITE_CHESTPLATE) return netheriteWithDiamondsAndSticks(8, 0);
		if (item == Items.NETHERITE_LEGGINGS) return netheriteWithDiamondsAndSticks(7, 0);
		if (item == Items.NETHERITE_BOOTS) return netheriteWithDiamondsAndSticks(4, 0);
		return null;
	}

	private static RecipeBreakdown netheriteWithDiamondsAndSticks(int diamonds, int sticks) {
		List<ItemStack> list = new ArrayList<>();
		list.add(new ItemStack(Items.NETHERITE_INGOT, 1));
		list.add(new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE, 1));
		if (diamonds > 0) list.add(new ItemStack(Items.DIAMOND, diamonds));
		if (sticks > 0) list.add(new ItemStack(Items.STICK, sticks));
		return new RecipeBreakdown(1, list);
	}

	private static List<ItemStack> buildExtractedBooks(ItemEnchantments ench, boolean splitBooks) {
		List<ItemStack> books = new ArrayList<>();
		if (ench == null || ench.size() == 0) {
			return books;
		}

		List<Holder<Enchantment>> sortedEntries = new ArrayList<>(ench.keySet());
		sortedEntries.sort(Comparator.comparing(Holder::getRegisteredName));

		if (splitBooks) {
			for (Holder<Enchantment> entry : sortedEntries) {
				int lv = ench.getLevel(entry);
				if (lv <= 0) continue;
				ItemStack book = new ItemStack(Items.ENCHANTED_BOOK, 1);
				ItemEnchantments.Mutable b = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
				b.set(entry, lv);
				book.set(DataComponents.STORED_ENCHANTMENTS, b.toImmutable());
				books.add(book);
			}
		} else {
			ItemStack combinedBook = new ItemStack(Items.ENCHANTED_BOOK, 1);
			ItemEnchantments.Mutable b = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
			for (Holder<Enchantment> entry : sortedEntries) {
				int lv = ench.getLevel(entry);
				if (lv > 0) {
					b.set(entry, lv);
				}
			}
			combinedBook.set(DataComponents.STORED_ENCHANTMENTS, b.toImmutable());
			books.add(combinedBook);
		}
		return books;
	}

	private static List<ItemStack> multiplyAndSplitStacks(List<ItemStack> perBatch, int batches) {
		List<ItemStack> out = new ArrayList<>();
		for (ItemStack base : perBatch) {
			int total = base.getCount() * batches;
			int maxStack = Math.max(1, base.getMaxStackSize());
			while (total > 0) {
				int chunk = Math.min(maxStack, total);
				out.add(new ItemStack(base.getItem(), chunk));
				total -= chunk;
			}
		}
		return out;
	}

	public static ItemStack getSlotStack(Inventory inv, int slot) {
		if (inv == null || slot < 0 || slot > Inventory.SLOT_OFFHAND) {
			return ItemStack.EMPTY;
		}
		return inv.getItem(slot);
	}

	private static int countMatchingMainAndOffhand(Inventory inv, int slot) {
		ItemStack ref = getSlotStack(inv, slot);
		if (ref.isEmpty()) return 0;
		int sum = 0;
		NonNullList<ItemStack> main = inv.getNonEquipmentItems();
		for (int i = 0; i < main.size(); i++) {
			ItemStack s = main.get(i);
			if (!s.isEmpty() && ItemStack.isSameItemSameComponents(s, ref)) {
				sum += s.getCount();
			}
		}
		ItemStack off = inv.getItem(Inventory.SLOT_OFFHAND);
		if (!off.isEmpty() && ItemStack.isSameItemSameComponents(off, ref)) {
			sum += off.getCount();
		}
		return sum;
	}

	private static void consumeStackableFromBag(Inventory inv, int selectedSlot, ItemStack template, int amount) {
		int rem = amount;
		ItemStack first = getSlotStack(inv, selectedSlot);
		if (!first.isEmpty() && ItemStack.isSameItemSameComponents(first, template)) {
			int take = Math.min(rem, first.getCount());
			first.shrink(take);
			rem -= take;
		}
		NonNullList<ItemStack> main = inv.getNonEquipmentItems();
		for (int i = 0; i < main.size() && rem > 0; i++) {
			ItemStack s = main.get(i);
			if (!s.isEmpty() && ItemStack.isSameItemSameComponents(s, template)) {
				int take = Math.min(rem, s.getCount());
				s.shrink(take);
				rem -= take;
			}
		}
		if (rem > 0) {
			ItemStack off = inv.getItem(Inventory.SLOT_OFFHAND);
			if (!off.isEmpty() && ItemStack.isSameItemSameComponents(off, template)) {
				int take = Math.min(rem, off.getCount());
				off.shrink(take);
			}
		}
	}

	private static String slotTag(int slot) {
		if (slot == 39) return "H";
		if (slot == 38) return "C";
		if (slot == 37) return "L";
		if (slot == 36) return "B";
		if (slot == Inventory.SLOT_OFFHAND) return "OH";
		if (slot >= 0 && slot <= 8) return String.valueOf(slot + 1);
		return "";
	}

	public static ItemEnchantments getEnchantComponent(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return ItemEnchantments.EMPTY;
		}
		if (stack.is(Items.ENCHANTED_BOOK)) {
			return stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
		}
		return EnchantmentHelper.getEnchantmentsForCrafting(stack);
	}
}
