package com.axell.voidclient.feature;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import com.axell.voidclient.compat.McCompat;

public final class EnchantFeature {
	public static final int OVER_ENCHANT_MAX = 25;
	private static final TagKey<Enchantment> CURSE_TAG = TagKey.create(Registries.ENCHANTMENT, Identifier.withDefaultNamespace("curse"));

	// Preferred winners during Auto Max when conflicts are respected
	private static final Set<String> PREFERRED_ENCHANTS = Set.of(
			"minecraft:sharpness",
			"minecraft:protection",
			"minecraft:fortune",
			"minecraft:mending",
			"minecraft:loyalty",
			"minecraft:multishot",
			"minecraft:density"
	);

	public record GearSlotEntry(int slot, String tag, ItemStack stack, int enchantCount) {
	}

	private EnchantFeature() {
	}

	/**
	 * Unified slot indexing:
	 *  0..35  -> inv.getMainStacks() (0..8 hotbar, 9..35 backpack)
	 *  36..39 -> armor equipment slots (36=boots, 37=leggings, 38=chestplate, 39=helmet)
	 *  40     -> PlayerInventory.OFF_HAND_SLOT
	 */
	public static ItemStack getStackAtSlot(ServerPlayer player, int slot) {
		if (slot < 0 || slot > Inventory.SLOT_OFFHAND) {
			return ItemStack.EMPTY;
		}
		return player.getInventory().getItem(slot);
	}

	public static String describeSlot(ServerPlayer player, int slot) {
		if (slot < 0) return "None";
		Inventory inv = player.getInventory();
		if (slot == McCompat.selectedSlot(inv)) return "Mainhand (Hotbar " + (slot + 1) + ")";
		if (slot < 9) return "Hotbar " + (slot + 1);
		if (slot < 36) return "Backpack #" + (slot - 8);
		return switch (slot) {
			case 39 -> "Helmet (Equipped)";
			case 38 -> "Chestplate (Equipped)";
			case 37 -> "Leggings (Equipped)";
			case 36 -> "Boots (Equipped)";
			case 40 -> "Offhand";
			default -> "Inventory";
		};
	}

	public static String shortSlotTag(Inventory inv, int slot) {
		if (slot == McCompat.selectedSlot(inv)) return "Hand";
		if (slot < 9) return "HB" + (slot + 1);
		if (slot < 36) return "Bag";
		return switch (slot) {
			case 39 -> "Helm";
			case 38 -> "Chest";
			case 37 -> "Legs";
			case 36 -> "Boots";
			case 40 -> "Off";
			default -> "Inv";
		};
	}

	private static Registry<Enchantment> getEnchantmentRegistry(ServerPlayer player) {
		return McCompat.server(player).registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
	}

	public static boolean isTargetCandidate(Registry<Enchantment> registry, ItemStack stack) {
		if (stack.isEmpty() || stack.is(Items.TOTEM_OF_UNDYING)) {
			return false;
		}
		if (stack.is(Items.ENCHANTED_BOOK) || EnchantmentHelper.hasAnyEnchantments(stack) || stack.isDamageableItem()) {
			return true;
		}
		return registry.listElements().anyMatch(e -> !e.is(CURSE_TAG) && e.value().canEnchant(stack));
	}

	public static List<GearSlotEntry> collectEnchantableSlots(ServerPlayer player) {
		Registry<Enchantment> registry = getEnchantmentRegistry(player);
		Inventory inv = player.getInventory();
		List<GearSlotEntry> result = new ArrayList<>();

		int selected = McCompat.selectedSlot(inv);
		// Order: Mainhand -> Equipped Armor (Helm..Boots) -> Offhand -> Remaining Hotbar -> Backpack
		int[] orderedSlots = new int[41];
		int idx = 0;
		orderedSlots[idx++] = selected;
		orderedSlots[idx++] = 39;
		orderedSlots[idx++] = 38;
		orderedSlots[idx++] = 37;
		orderedSlots[idx++] = 36;
		orderedSlots[idx++] = Inventory.SLOT_OFFHAND;
		for (int i = 0; i < 9; i++) {
			if (i != selected) orderedSlots[idx++] = i;
		}
		for (int i = 9; i < 36; i++) {
			orderedSlots[idx++] = i;
		}

		for (int slot : orderedSlots) {
			ItemStack s = getStackAtSlot(player, slot);
			if (!isTargetCandidate(registry, s)) continue;
			ItemEnchantments comp = s.is(Items.ENCHANTED_BOOK)
					? s.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY)
					: EnchantmentHelper.getEnchantmentsForCrafting(s);
			result.add(new GearSlotEntry(slot, shortSlotTag(inv, slot), s, comp.size()));
		}
		return result;
	}

	public static int resolveEffectiveSlotIndex(ServerPlayer player, int preferredSlot) {
		Registry<Enchantment> registry = getEnchantmentRegistry(player);
		if (preferredSlot >= 0 && preferredSlot <= Inventory.SLOT_OFFHAND) {
			ItemStack s = getStackAtSlot(player, preferredSlot);
			if (!s.isEmpty()) {
				return preferredSlot;
			}
		}
		int mainSlot = McCompat.selectedSlot(player.getInventory());
		ItemStack mainStack = player.getMainHandItem();
		if (isTargetCandidate(registry, mainStack)) {
			return mainSlot;
		}
		List<GearSlotEntry> candidates = collectEnchantableSlots(player);
		if (!candidates.isEmpty()) {
			return candidates.get(0).slot();
		}
		return mainStack.isEmpty() ? -1 : mainSlot;
	}

	public static int autoMaxSlotItem(ServerPlayer player, int preferredSlot, boolean overEnchant25, boolean bypassConflicts) {
		int resolved = resolveEffectiveSlotIndex(player, preferredSlot);
		ItemStack target = getStackAtSlot(player, resolved);
		if (target.isEmpty()) {
			return -1;
		}
		Registry<Enchantment> registry = getEnchantmentRegistry(player);
		int applied = applyAutoMaxToStack(registry, target, overEnchant25, bypassConflicts);
		if (applied > 0) {
			playEnchantSound(player);
		}
		return applied;
	}

	public static int autoMaxAllGear(ServerPlayer player, boolean overEnchant25, boolean bypassConflicts) {
		Registry<Enchantment> registry = getEnchantmentRegistry(player);
		int itemsMaxed = 0;
		for (int slot = 0; slot <= Inventory.SLOT_OFFHAND; slot++) {
			ItemStack stack = getStackAtSlot(player, slot);
			if (stack.isEmpty() || stack.is(Items.ENCHANTED_BOOK) || stack.is(Items.BOOK) || stack.is(Items.TOTEM_OF_UNDYING)) {
				continue;
			}
			if (applyAutoMaxToStack(registry, stack, overEnchant25, bypassConflicts) > 0) {
				itemsMaxed++;
			}
		}
		if (itemsMaxed > 0) {
			playEnchantSound(player);
		}
		return itemsMaxed;
	}

	private static int applyAutoMaxToStack(Registry<Enchantment> registry, ItemStack stack, boolean overEnchant25, boolean bypassConflicts) {
		boolean isBook = stack.is(Items.ENCHANTED_BOOK);
		List<Holder.Reference<Enchantment>> candidates = new ArrayList<>();
		registry.listElements().forEach(entry -> {
			if (entry.is(CURSE_TAG)) {
				return;
			}
			if (isBook || entry.value().canEnchant(stack)) {
				candidates.add(entry);
			}
		});
		if (candidates.isEmpty()) {
			return 0;
		}

		candidates.sort(Comparator.comparingInt((Holder.Reference<Enchantment> e) ->
				PREFERRED_ENCHANTS.contains(e.key().identifier().toString()) ? 0 : 1
		).thenComparing(e -> e.key().identifier().toString()));

		List<Holder<Enchantment>> chosen = new ArrayList<>();
		EnchantmentHelper.updateEnchantments(stack, builder -> {
			for (Holder<Enchantment> existing : new ArrayList<>(builder.keySet())) {
				if (existing.is(CURSE_TAG)) {
					builder.set(existing, 0);
				}
			}

			for (Holder.Reference<Enchantment> entry : candidates) {
				String enchIdStr = entry.key().identifier().toString();
				// Even with Bypass Conflicts ON, never auto-apply Silk Touch alongside Fortune (Silk Touch overrides Fortune in vanilla loot tables!)
				if ("minecraft:silk_touch".equals(enchIdStr) && !isBook) {
					boolean hasFortuneChosen = chosen.stream().anyMatch(e -> e.is(Identifier.fromNamespaceAndPath("minecraft", "fortune")));
					if (hasFortuneChosen) {
						continue;
					}
				}

				if (!bypassConflicts) {
					boolean conflict = false;
					for (Holder<Enchantment> prev : chosen) {
						if (!prev.equals(entry) && !Enchantment.areCompatible(prev, entry)) {
							conflict = true;
							break;
						}
					}
					if (conflict) continue;

					for (Holder<Enchantment> existing : new ArrayList<>(builder.keySet())) {
						if (!existing.equals(entry) && !Enchantment.areCompatible(existing, entry)) {
							builder.set(existing, 0);
						}
					}
				}

				int vanillaMax = entry.value().getMaxLevel();
				int targetLevel = (vanillaMax <= 1) ? 1 : (overEnchant25 ? OVER_ENCHANT_MAX : vanillaMax);
				builder.set(entry, targetLevel);
				chosen.add(entry);
			}
		});
		return chosen.size();
	}

	public static boolean applySingleEnchant(ServerPlayer player, int preferredSlot, String enchantId, int requestedLevel, boolean bypassConflicts) {
		int resolved = resolveEffectiveSlotIndex(player, preferredSlot);
		ItemStack target = getStackAtSlot(player, resolved);
		if (target.isEmpty()) {
			return false;
		}
		Identifier id = Identifier.tryParse(enchantId);
		if (id == null) {
			return false;
		}
		Registry<Enchantment> registry = getEnchantmentRegistry(player);
		Holder.Reference<Enchantment> entry = registry.get(id).orElse(null);
		if (entry == null) {
			return false;
		}

		int vanillaMax = entry.value().getMaxLevel();
		int finalLevel = (vanillaMax <= 1)
				? 1
				: Math.max(1, Math.min(OVER_ENCHANT_MAX, requestedLevel));

		EnchantmentHelper.updateEnchantments(target, builder -> {
			if (!bypassConflicts) {
				for (Holder<Enchantment> existing : new ArrayList<>(builder.keySet())) {
					if (!existing.equals(entry) && !Enchantment.areCompatible(existing, entry)) {
						builder.set(existing, 0);
					}
				}
			}
			builder.set(entry, finalLevel);
		});

		playEnchantSound(player);
		return true;
	}

	public static boolean removeSingleEnchant(ServerPlayer player, int preferredSlot, String enchantId) {
		int resolved = resolveEffectiveSlotIndex(player, preferredSlot);
		ItemStack target = getStackAtSlot(player, resolved);
		if (target.isEmpty()) return false;
		Identifier id = Identifier.tryParse(enchantId);
		if (id == null) return false;
		Registry<Enchantment> registry = getEnchantmentRegistry(player);
		Holder.Reference<Enchantment> entry = registry.get(id).orElse(null);
		if (entry == null) return false;

		EnchantmentHelper.updateEnchantments(target, builder -> builder.set(entry, 0));
		McCompat.world(player).playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.9F, 1.1F);
		return true;
	}

	public static boolean clearTargetEnchants(ServerPlayer player, int preferredSlot) {
		int resolved = resolveEffectiveSlotIndex(player, preferredSlot);
		ItemStack target = getStackAtSlot(player, resolved);
		if (target.isEmpty()) return false;
		if (target.is(Items.ENCHANTED_BOOK)) {
			target.set(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
		} else {
			target.set(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
		}
		McCompat.world(player).playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 1.0F, 1.0F);
		return true;
	}

	public static boolean giveEnchantedBook(ServerPlayer player, String enchantId, int requestedLevel) {
		Identifier id = Identifier.tryParse(enchantId);
		if (id == null) return false;
		Registry<Enchantment> registry = getEnchantmentRegistry(player);
		Holder.Reference<Enchantment> entry = registry.get(id).orElse(null);
		if (entry == null) return false;

		int vanillaMax = entry.value().getMaxLevel();
		int finalLevel = (vanillaMax <= 1)
				? 1
				: Math.max(1, Math.min(OVER_ENCHANT_MAX, requestedLevel));

		ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
		ItemEnchantments.Mutable builder = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
		builder.set(entry, finalLevel);
		book.set(DataComponents.STORED_ENCHANTMENTS, builder.toImmutable());

		if (!player.getInventory().add(book)) {
			player.drop(book, false);
		}
		playEnchantSound(player);
		return true;
	}

	private static void playEnchantSound(ServerPlayer player) {
		McCompat.world(player).playSound(
				null,
				player.getX(),
				player.getY(),
				player.getZ(),
				SoundEvents.ENCHANTMENT_TABLE_USE,
				SoundSource.PLAYERS,
				1.0F,
				1.1F
		);
	}

	public static String toRoman(int num) {
		if (num <= 0) return String.valueOf(num);
		if (num > 50) return "Lv." + num;
		int[] values = {50, 40, 10, 9, 5, 4, 1};
		String[] numerals = {"L", "XL", "X", "IX", "V", "IV", "I"};
		StringBuilder sb = new StringBuilder();
		int rem = num;
		for (int i = 0; i < values.length; i++) {
			while (rem >= values[i]) {
				sb.append(numerals[i]);
				rem -= values[i];
			}
		}
		return sb.toString();
	}
}
