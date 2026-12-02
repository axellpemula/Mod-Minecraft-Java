package com.axell.hardcoretools.feature;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.axell.hardcoretools.HardcoreToolsMod;
import com.axell.hardcoretools.network.HardcoreNetworking;
import com.axell.hardcoretools.state.HardcoreStateManager;
import com.axell.hardcoretools.state.PlayerProfile;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.LootableInventory;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

public final class VoidBackpackFeature {
	public static final int PAGES = 5;
	public static final int SLOTS_PER_PAGE = 54;
	public static final int TOTAL_SLOTS = PAGES * SLOTS_PER_PAGE; // 270 dimensional slots
	private static final int QUICK_STACK_RADIUS = 10;

	private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

	private static final class WorldBackpacks {
		final Map<UUID, DefaultedList<ItemStack>> byPlayer = new HashMap<>();
		boolean dirty = false;
		int ticksSinceChange = 0;
	}

	private static final Set<Item> MINING_JUNK_ITEMS = Set.of(
			Items.COBBLESTONE,
			Items.COBBLED_DEEPSLATE,
			Items.STONE,
			Items.DEEPSLATE,
			Items.ANDESITE,
			Items.DIORITE,
			Items.GRANITE,
			Items.TUFF,
			Items.NETHERRACK,
			Items.BLACKSTONE,
			Items.BASALT,
			Items.DIRT,
			Items.COARSE_DIRT,
			Items.GRAVEL,
			Items.SAND,
			Items.RED_SAND,
			Items.CALCITE
	);

	private static final class HotbarWatchState {
		final ItemStack[] prevTemplates = new ItemStack[10];
		final int[] prevCounts = new int[10];
		final int[] prevInvTotals = new int[10];
		boolean initialized = false;
	}

	private static final Map<UUID, HotbarWatchState> HOTBAR_WATCH = new HashMap<>();

	private static MinecraftServer cachedServer = null;
	private static WorldBackpacks cachedData = null;
	private static long changeSeq = 0L;

	public static synchronized long getChangeSeq() {
		return changeSeq;
	}

	private VoidBackpackFeature() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTicks() % 2 == 0) {
				tickHotbarAutoRefill(server);
			}
			if (cachedServer == server && cachedData != null && cachedData.dirty) {
				cachedData.ticksSinceChange++;
				if (cachedData.ticksSinceChange >= 80) {
					saveNow(server);
				}
			}
		});
	}

	public static void onPlayerDisconnect(UUID uuid) {
		if (uuid != null) {
			HOTBAR_WATCH.remove(uuid);
		}
	}

	public static synchronized void onServerStopping(MinecraftServer server) {
		HOTBAR_WATCH.clear();
		if (cachedServer == server && cachedData != null && cachedData.dirty) {
			saveNow(server);
		}
		cachedServer = null;
		cachedData = null;
	}

	private static Path getSaveFile(MinecraftServer server) {
		return server.getSavePath(WorldSavePath.ROOT).resolve("void_backpacks.json");
	}

	private static synchronized WorldBackpacks getWorldData(MinecraftServer server) {
		if (cachedServer == server && cachedData != null) {
			return cachedData;
		}
		WorldBackpacks wb = new WorldBackpacks();
		Path file = getSaveFile(server);
		if (Files.exists(file)) {
			try {
				String raw = Files.readString(file, StandardCharsets.UTF_8);
				JsonObject root = GSON.fromJson(raw, JsonObject.class);
				if (root != null && root.has("players") && root.get("players").isJsonObject()) {
					RegistryOps<JsonElement> ops = server.getRegistryManager().getOps(JsonOps.INSTANCE);
					JsonObject playersObj = root.getAsJsonObject("players");
					for (Map.Entry<String, JsonElement> entry : playersObj.entrySet()) {
						UUID uuid;
						try {
							uuid = UUID.fromString(entry.getKey());
						} catch (Exception ignored) {
							continue;
						}
						DefaultedList<ItemStack> slots = DefaultedList.ofSize(TOTAL_SLOTS, ItemStack.EMPTY);
						if (entry.getValue().isJsonArray()) {
							JsonArray arr = entry.getValue().getAsJsonArray();
							for (JsonElement el : arr) {
								if (!el.isJsonObject()) continue;
								JsonObject slotObj = el.getAsJsonObject();
								int idx = slotObj.has("slot") ? slotObj.get("slot").getAsInt() : -1;
								if (idx < 0 || idx >= TOTAL_SLOTS || !slotObj.has("item")) continue;
								DataResult<ItemStack> decoded = ItemStack.OPTIONAL_CODEC.parse(ops, slotObj.get("item"));
								decoded.result().ifPresent(stack -> {
									if (stack != null && !stack.isEmpty()) {
										slots.set(idx, stack);
									}
								});
							}
						}
						wb.byPlayer.put(uuid, slots);
					}
				}
			} catch (Exception e) {
				HardcoreToolsMod.LOGGER.error("Failed reading void_backpacks.json", e);
			}
		}
		cachedServer = server;
		cachedData = wb;
		return wb;
	}

	public static synchronized void saveNow(MinecraftServer server) {
		if (server == null || cachedServer != server || cachedData == null) {
			return;
		}
		try {
			RegistryOps<JsonElement> ops = server.getRegistryManager().getOps(JsonOps.INSTANCE);
			JsonObject root = new JsonObject();
			JsonObject playersObj = new JsonObject();

			for (Map.Entry<UUID, DefaultedList<ItemStack>> entry : cachedData.byPlayer.entrySet()) {
				DefaultedList<ItemStack> slots = entry.getValue();
				JsonArray arr = new JsonArray();
				for (int i = 0; i < slots.size(); i++) {
					final int slotIdx = i;
					ItemStack s = slots.get(i);
					if (s == null || s.isEmpty()) continue;
					DataResult<JsonElement> encoded = ItemStack.OPTIONAL_CODEC.encodeStart(ops, s);
					encoded.result().ifPresent(itemJson -> {
						JsonObject slotObj = new JsonObject();
						slotObj.addProperty("slot", slotIdx);
						slotObj.add("item", itemJson);
						arr.add(slotObj);
					});
				}
				if (!arr.isEmpty()) {
					playersObj.add(entry.getKey().toString(), arr);
				}
			}
			root.add("players", playersObj);

			Path file = getSaveFile(server);
			Path tmp = file.resolveSibling("void_backpacks.json.tmp");
			Files.writeString(tmp, GSON.toJson(root), StandardCharsets.UTF_8);
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
			cachedData.dirty = false;
			cachedData.ticksSinceChange = 0;
		} catch (Exception e) {
			HardcoreToolsMod.LOGGER.error("Failed saving void_backpacks.json", e);
		}
	}

	private static synchronized void markDirty(MinecraftServer server) {
		WorldBackpacks wb = getWorldData(server);
		wb.dirty = true;
		wb.ticksSinceChange = 0;
		changeSeq++;
	}

	public static synchronized DefaultedList<ItemStack> getPlayerSlots(MinecraftServer server, UUID uuid) {
		WorldBackpacks wb = getWorldData(server);
		return wb.byPlayer.computeIfAbsent(uuid, k -> DefaultedList.ofSize(TOTAL_SLOTS, ItemStack.EMPTY));
	}

	public static synchronized List<ItemStack> snapshotSlotsForSync(MinecraftServer server, UUID uuid) {
		DefaultedList<ItemStack> slots = getPlayerSlots(server, uuid);
		List<ItemStack> copy = new ArrayList<>(TOTAL_SLOTS);
		for (int i = 0; i < TOTAL_SLOTS; i++) {
			ItemStack s = slots.get(i);
			copy.add(s == null || s.isEmpty() ? ItemStack.EMPTY : s.copy());
		}
		return copy;
	}

	public static synchronized int getUsedSlotCount(MinecraftServer server, UUID uuid) {
		DefaultedList<ItemStack> slots = getPlayerSlots(server, uuid);
		int used = 0;
		for (int i = 0; i < TOTAL_SLOTS; i++) {
			if (!slots.get(i).isEmpty()) {
				used++;
			}
		}
		return used;
	}

	/**
	 * Inserts as much of {@code stack} as possible into the player's Void Backpack,
	 * mutating {@code stack} down to any remainder that could not fit.
	 *
	 * @return number of items moved into the backpack
	 */
	public static synchronized int insertIntoBackpack(MinecraftServer server, UUID uuid, ItemStack stack, int preferredPage) {
		if (server == null || stack == null || stack.isEmpty()) {
			return 0;
		}
		DefaultedList<ItemStack> slots = getPlayerSlots(server, uuid);
		int startIdx = Math.max(0, Math.min(PAGES - 1, preferredPage)) * SLOTS_PER_PAGE;
		int maxStack = Math.max(1, stack.getMaxCount());
		int moved = 0;

		// Pass 1: Merge with existing identical stacks across all 270 slots (starting from preferredPage)
		if (maxStack > 1) {
			for (int step = 0; step < TOTAL_SLOTS && !stack.isEmpty(); step++) {
				int idx = (startIdx + step) % TOTAL_SLOTS;
				ItemStack cur = slots.get(idx);
				if (!cur.isEmpty() && cur.getCount() < cur.getMaxCount()
						&& ItemStack.areItemsAndComponentsEqual(cur, stack)) {
					int room = cur.getMaxCount() - cur.getCount();
					int add = Math.min(room, stack.getCount());
					cur.increment(add);
					stack.decrement(add);
					moved += add;
				}
			}
		}

		// Pass 2: Place into empty slots starting from preferredPage
		for (int step = 0; step < TOTAL_SLOTS && !stack.isEmpty(); step++) {
			int idx = (startIdx + step) % TOTAL_SLOTS;
			ItemStack cur = slots.get(idx);
			if (cur.isEmpty()) {
				int put = Math.min(maxStack, stack.getCount());
				slots.set(idx, stack.copyWithCount(put));
				stack.decrement(put);
				moved += put;
			}
		}

		if (moved > 0) {
			markDirty(server);
		}
		return moved;
	}

	public static synchronized String handleAction(ServerPlayerEntity player, PlayerProfile profile, String action, JsonObject obj) {
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null) return "";

		return switch (action) {
			case "backpack_open" -> {
				HardcoreNetworking.sendVoidBackpackSync(player, true, "", true);
				yield "";
			}
			case "backpack_sync" -> {
				HardcoreNetworking.sendVoidBackpackSync(player, false, "", true);
				yield "";
			}
			case "backpack_toggle_overflow" -> {
				profile.backpackAutoOverflow = !profile.backpackAutoOverflow;
				HardcoreStateManager.save(server);
				String msg = "Overflow: " + (profile.backpackAutoOverflow ? "ON" : "OFF");
				HardcoreNetworking.sendVoidBackpackSync(player, false, msg, true);
				yield msg;
			}
			case "backpack_toggle_refill" -> {
				profile.backpackAutoRefill = !profile.backpackAutoRefill;
				HardcoreStateManager.save(server);
				String msg = "Auto-Refill: " + (profile.backpackAutoRefill ? "ON" : "OFF");
				HardcoreNetworking.sendVoidBackpackSync(player, false, msg, true);
				yield msg;
			}
			case "backpack_toggle_junk" -> {
				profile.backpackFilterJunk = !profile.backpackFilterJunk;
				HardcoreStateManager.save(server);
				String msg = "Junk Filter: " + (profile.backpackFilterJunk ? "ON" : "OFF");
				HardcoreNetworking.sendVoidBackpackSync(player, false, msg, true);
				yield msg;
			}
			case "backpack_withdraw" -> {
				int slot = getInt(obj, "slot", -1);
				boolean half = getBool(obj, "half", false);
				String msg = withdrawSlot(server, player, slot, half);
				HardcoreNetworking.sendVoidBackpackSync(player, false, msg, !msg.startsWith("Inventory is full"));
				yield "";
			}
			case "backpack_deposit_slot" -> {
				int invSlot = getInt(obj, "slot", -1);
				int page = getInt(obj, "page", 0);
				boolean half = getBool(obj, "half", false);
				String msg = depositPlayerSlot(server, player, invSlot, page, half);
				HardcoreNetworking.sendVoidBackpackSync(player, false, msg, !msg.startsWith("Void Backpack is full"));
				yield "";
			}
			case "backpack_deposit_matching" -> {
				int page = getInt(obj, "page", 0);
				String msg = depositBulkFromBag(server, player, true, page);
				HardcoreNetworking.sendVoidBackpackSync(player, false, msg, true);
				yield msg;
			}
			case "backpack_deposit_bag" -> {
				int page = getInt(obj, "page", 0);
				String msg = depositBulkFromBag(server, player, false, page);
				HardcoreNetworking.sendVoidBackpackSync(player, false, msg, true);
				yield msg;
			}
			case "backpack_sort" -> {
				sortBackpack(server, player);
				String msg = "Sorted Void Backpack";
				HardcoreNetworking.sendVoidBackpackSync(player, false, msg, true);
				yield msg;
			}
			case "backpack_sort_bag" -> {
				sortPlayerBag(player);
				String msg = "Sorted Player Bag";
				HardcoreNetworking.sendVoidBackpackSync(player, false, msg, true);
				yield msg;
			}
			case "backpack_quick_stack" -> {
				boolean includeBp = getBool(obj, "includeBackpack", true);
				String msg = quickStackNearbyChests(server, player, includeBp);
				boolean ok = !msg.startsWith("No matching");
				HardcoreNetworking.sendVoidBackpackSync(player, false, msg, ok);
				yield msg;
			}
			default -> "";
		};
	}

	private static String withdrawSlot(MinecraftServer server, ServerPlayerEntity player, int bpSlot, boolean half) {
		if (bpSlot < 0 || bpSlot >= TOTAL_SLOTS) {
			return "";
		}
		DefaultedList<ItemStack> slots = getPlayerSlots(server, player.getUuid());
		ItemStack src = slots.get(bpSlot);
		if (src.isEmpty()) {
			return "";
		}
		int take = half ? Math.max(1, (src.getCount() + 1) / 2) : src.getCount();
		ItemStack moving = src.copyWithCount(take);
		player.getInventory().insertStack(moving);
		int actuallyMoved = take - moving.getCount();
		if (actuallyMoved <= 0) {
			return "Inventory is full!";
		}
		src.decrement(actuallyMoved);
		if (src.isEmpty()) {
			slots.set(bpSlot, ItemStack.EMPTY);
		}
		markDirty(server);
		player.playerScreenHandler.sendContentUpdates();
		player.getEntityWorld().playSound(null, player.getBlockPos(),
				SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.45F, 1.18F);
		return "";
	}

	private static String depositPlayerSlot(MinecraftServer server, ServerPlayerEntity player, int invSlot, int page, boolean half) {
		PlayerInventory inv = player.getInventory();
		if (invSlot < 0 || invSlot >= 36 && invSlot != PlayerInventory.OFF_HAND_SLOT) {
			return "";
		}
		ItemStack src = inv.getStack(invSlot);
		if (src.isEmpty()) {
			return "";
		}
		int take = half ? Math.max(1, (src.getCount() + 1) / 2) : src.getCount();
		ItemStack moving = src.copyWithCount(take);
		int moved = insertIntoBackpack(server, player.getUuid(), moving, page);
		if (moved <= 0) {
			return "Void Backpack is full!";
		}
		src.decrement(moved);
		if (src.isEmpty()) {
			inv.setStack(invSlot, ItemStack.EMPTY);
		}
		player.playerScreenHandler.sendContentUpdates();
		player.getEntityWorld().playSound(null, player.getBlockPos(),
				SoundEvents.ITEM_BUNDLE_INSERT, SoundCategory.PLAYERS, 0.65F, 1.12F);
		return "";
	}

	private static String depositBulkFromBag(MinecraftServer server, ServerPlayerEntity player, boolean matchingOnly, int page) {
		DefaultedList<ItemStack> bpSlots = getPlayerSlots(server, player.getUuid());
		Set<Item> existingItems = new HashSet<>();
		if (matchingOnly) {
			for (ItemStack s : bpSlots) {
				if (!s.isEmpty()) {
					existingItems.add(s.getItem());
				}
			}
			if (existingItems.isEmpty()) {
				return "Deposit at least one item first to use Deposit Matching";
			}
		}

		PlayerInventory inv = player.getInventory();
		int totalMoved = 0;
		// Main bag slots 9..35 only — never sweep the player's active hotbar 0..8!
		for (int i = 9; i < 36; i++) {
			ItemStack s = inv.getStack(i);
			if (s.isEmpty()) continue;
			if (matchingOnly && !existingItems.contains(s.getItem())) {
				continue;
			}
			ItemStack moving = s.copy();
			int moved = insertIntoBackpack(server, player.getUuid(), moving, page);
			if (moved > 0) {
				s.decrement(moved);
				if (s.isEmpty()) {
					inv.setStack(i, ItemStack.EMPTY);
				}
				totalMoved += moved;
			}
		}
		if (totalMoved > 0) {
			player.playerScreenHandler.sendContentUpdates();
			player.getEntityWorld().playSound(null, player.getBlockPos(),
					SoundEvents.ITEM_BUNDLE_INSERT, SoundCategory.PLAYERS, 0.8F, 1.05F);
			return "Deposited " + totalMoved + " items";
		}
		return matchingOnly ? "No matching items" : "Bag is empty";
	}

	public static synchronized void sortBackpack(MinecraftServer server, ServerPlayerEntity player) {
		DefaultedList<ItemStack> slots = getPlayerSlots(server, player.getUuid());
		List<ItemStack> merged = consolidateAndSort(slots, 0, TOTAL_SLOTS);
		for (int i = 0; i < TOTAL_SLOTS; i++) {
			slots.set(i, i < merged.size() ? merged.get(i) : ItemStack.EMPTY);
		}
		markDirty(server);
		player.getEntityWorld().playSound(null, player.getBlockPos(),
				SoundEvents.UI_LOOM_SELECT_PATTERN, SoundCategory.PLAYERS, 0.7F, 1.25F);
	}

	public static void sortPlayerBag(ServerPlayerEntity player) {
		PlayerInventory inv = player.getInventory();
		List<ItemStack> raw = new ArrayList<>(27);
		for (int i = 9; i < 36; i++) {
			raw.add(inv.getStack(i));
		}
		List<ItemStack> sorted = consolidateAndSort(raw, 0, raw.size());
		for (int i = 9; i < 36; i++) {
			int idx = i - 9;
			inv.setStack(i, idx < sorted.size() ? sorted.get(idx) : ItemStack.EMPTY);
		}
		player.playerScreenHandler.sendContentUpdates();
		player.getEntityWorld().playSound(null, player.getBlockPos(),
				SoundEvents.UI_LOOM_SELECT_PATTERN, SoundCategory.PLAYERS, 0.7F, 1.32F);
	}

	private static List<ItemStack> consolidateAndSort(List<ItemStack> input, int from, int to) {
		List<ItemStack> merged = new ArrayList<>();
		for (int i = from; i < to && i < input.size(); i++) {
			ItemStack src = input.get(i);
			if (src == null || src.isEmpty()) continue;
			ItemStack copy = src.copy();
			int max = Math.max(1, copy.getMaxCount());
			if (max > 1) {
				for (ItemStack m : merged) {
					if (m.getCount() < m.getMaxCount() && ItemStack.areItemsAndComponentsEqual(m, copy)) {
						int add = Math.min(m.getMaxCount() - m.getCount(), copy.getCount());
						m.increment(add);
						copy.decrement(add);
						if (copy.isEmpty()) break;
					}
				}
			}
			while (!copy.isEmpty()) {
				int batch = Math.min(max, copy.getCount());
				merged.add(copy.copyWithCount(batch));
				copy.decrement(batch);
			}
		}

		merged.sort(Comparator
				.comparingInt(VoidBackpackFeature::classifySortGroup)
				.thenComparing(s -> Registries.ITEM.getId(s.getItem()).toString())
				.thenComparing(Comparator.comparingInt(ItemStack::getCount).reversed()));
		return merged;
	}

	public static int classifySortGroup(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return 99;
		Item item = stack.getItem();
		Identifier id = Registries.ITEM.getId(item);
		String path = id.getPath().toLowerCase(Locale.ROOT);

		// 0: Gear, Weapons, Tools, Armor, Shields, Totems, Mod artifacts
		if (HardcoreToolsMod.MOD_ID.equals(id.getNamespace())
				|| stack.isDamageable()
				|| item == Items.TOTEM_OF_UNDYING
				|| stack.contains(DataComponentTypes.WEAPON)
				|| stack.contains(DataComponentTypes.TOOL)
				|| stack.contains(DataComponentTypes.EQUIPPABLE)) {
			return 0;
		}
		// 1: Ores, Ingots, Gems, Minerals
		if (path.contains("ingot") || path.contains("nugget") || path.contains("diamond")
				|| path.contains("emerald") || path.contains("netherite") || path.contains("quartz")
				|| path.contains("amethyst") || path.contains("redstone") || path.contains("lapis")
				|| path.contains("coal") || path.startsWith("raw_") || path.endsWith("_ore")) {
			return 1;
		}
		// 2: Building Blocks
		if (item instanceof BlockItem) {
			return 2;
		}
		// 3: Food & Potions
		if (stack.contains(DataComponentTypes.FOOD) || stack.contains(DataComponentTypes.POTION_CONTENTS)) {
			return 3;
		}
		// 4: Materials, Books, Misc
		return 4;
	}

	/**
	 * Quick-stacks matching items from the player's main bag (9..35) — and optionally Void Backpack —
	 * into nearby Chests, Double Chests, Barrels, and Shulker Boxes within 10 blocks!
	 */
	public static synchronized String quickStackNearbyChests(MinecraftServer server, ServerPlayerEntity player, boolean includeBackpack) {
		ServerWorld world = player.getEntityWorld();
		List<ContainerTarget> containers = findNearbyStorageContainers(world, player.getBlockPos(), QUICK_STACK_RADIUS);
		if (containers.isEmpty()) {
			return "No matching chests nearby";
		}

		PlayerInventory inv = player.getInventory();
		DefaultedList<ItemStack> bpSlots = includeBackpack ? getPlayerSlots(server, player.getUuid()) : null;

		int totalStacked = 0;
		int touchedContainers = 0;
		boolean bpChanged = false;
		boolean bagChanged = false;

		for (ContainerTarget target : containers) {
			Inventory chest = target.inventory();
			Set<Item> presentItems = new HashSet<>();
			for (int s = 0; s < chest.size(); s++) {
				ItemStack cs = chest.getStack(s);
				if (!cs.isEmpty()) {
					presentItems.add(cs.getItem());
				}
			}
			if (presentItems.isEmpty()) {
				continue;
			}

			int movedIntoThis = 0;
			// 1. Stack from Player Bag (9..35, keeping hotbar 0..8 untouched)
			for (int i = 9; i < 36; i++) {
				ItemStack src = inv.getStack(i);
				if (src.isEmpty() || !presentItems.contains(src.getItem())) continue;
				if (!canPutInContainer(chest, src)) continue;
				int moved = insertIntoInventory(chest, src);
				if (moved > 0) {
					if (src.isEmpty()) inv.setStack(i, ItemStack.EMPTY);
					movedIntoThis += moved;
					bagChanged = true;
				}
			}

			// 2. Optionally stack matching items from Void Backpack as well
			if (bpSlots != null) {
				for (int i = 0; i < TOTAL_SLOTS; i++) {
					ItemStack src = bpSlots.get(i);
					if (src.isEmpty() || !presentItems.contains(src.getItem())) continue;
					if (!canPutInContainer(chest, src)) continue;
					int moved = insertIntoInventory(chest, src);
					if (moved > 0) {
						if (src.isEmpty()) bpSlots.set(i, ItemStack.EMPTY);
						movedIntoThis += moved;
						bpChanged = true;
					}
				}
			}

			if (movedIntoThis > 0) {
				chest.markDirty();
				totalStacked += movedIntoThis;
				touchedContainers++;
				BlockPos p = target.pos();
				world.spawnParticles(ParticleTypes.HAPPY_VILLAGER,
						p.getX() + 0.5D, p.getY() + 0.85D, p.getZ() + 0.5D,
						5, 0.28D, 0.22D, 0.28D, 0.02D);
				world.spawnParticles(ParticleTypes.END_ROD,
						p.getX() + 0.5D, p.getY() + 0.9D, p.getZ() + 0.5D,
						3, 0.2D, 0.2D, 0.2D, 0.01D);
			}
		}

		if (bpChanged) {
			markDirty(server);
		}
		if (bagChanged) {
			player.playerScreenHandler.sendContentUpdates();
		}

		if (totalStacked > 0) {
			world.playSound(null, player.getBlockPos(),
					SoundEvents.BLOCK_BARREL_CLOSE, SoundCategory.BLOCKS, 0.8F, 1.18F);
			world.playSound(null, player.getBlockPos(),
					SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.55F, 1.35F);
			return "Quick-Stacked " + totalStacked + " items";
		}
		return "No matching items nearby";
	}

	public record ContainerTarget(BlockPos pos, Inventory inventory, boolean isShulker) {
	}

	public static List<ContainerTarget> findNearbyStorageContainers(ServerWorld world, BlockPos center, int radius) {
		List<ContainerTarget> out = new ArrayList<>();
		Set<Long> visitedPositions = new HashSet<>();
		BlockPos.Mutable mpos = new BlockPos.Mutable();

		for (int dy = -radius; dy <= radius; dy++) {
			int wy = center.getY() + dy;
			if (wy < world.getBottomY() || wy > world.getTopYInclusive()) continue;
			for (int dz = -radius; dz <= radius; dz++) {
				for (int dx = -radius; dx <= radius; dx++) {
					mpos.set(center.getX() + dx, wy, center.getZ() + dz);
					long key = mpos.asLong();
					if (visitedPositions.contains(key)) continue;
					if (!world.isChunkLoaded(mpos.getX() >> 4, mpos.getZ() >> 4)) continue;

					BlockEntity be = world.getBlockEntity(mpos);
					if (be == null) continue;
					// Never touch unopened natural dungeon/structure loot chests!
					if (be instanceof LootableInventory li && li.getLootTable() != null) {
						continue;
					}

					if (be instanceof ChestBlockEntity) {
						BlockState st = world.getBlockState(mpos);
						BlockPos imm = mpos.toImmutable();
						visitedPositions.add(key);
						if (st.getBlock() instanceof ChestBlock chestBlock) {
							Inventory chestInv = ChestBlock.getInventory(chestBlock, st, world, imm, true);
							if (chestInv != null) {
								// Mark adjacent partner chest half visited if double chest
								for (net.minecraft.util.math.Direction dir : net.minecraft.util.math.Direction.Type.HORIZONTAL) {
									BlockPos adj = imm.offset(dir);
									BlockState adjSt = world.getBlockState(adj);
									if (adjSt.getBlock() == chestBlock) {
										Inventory adjInv = ChestBlock.getInventory(chestBlock, adjSt, world, adj, true);
										if (adjInv != null && adjInv.size() == chestInv.size() && chestInv.size() > 27) {
											visitedPositions.add(adj.asLong());
										}
									}
								}
								out.add(new ContainerTarget(imm, chestInv, false));
							}
						} else if (be instanceof Inventory fallbackInv) {
							out.add(new ContainerTarget(imm, fallbackInv, false));
						}
					} else if (be instanceof BarrelBlockEntity barrel) {
						visitedPositions.add(key);
						out.add(new ContainerTarget(mpos.toImmutable(), barrel, false));
					} else if (be instanceof ShulkerBoxBlockEntity shulker) {
						visitedPositions.add(key);
						out.add(new ContainerTarget(mpos.toImmutable(), shulker, true));
					}
				}
			}
		}
		return out;
	}

	private static boolean canPutInContainer(Inventory container, ItemStack stack) {
		if (container instanceof ShulkerBoxBlockEntity) {
			return stack.getItem().canBeNested();
		}
		return container.isValid(0, stack);
	}

	private static int insertIntoInventory(Inventory inv, ItemStack stack) {
		int max = Math.min(inv.getMaxCountPerStack(), Math.max(1, stack.getMaxCount()));
		int moved = 0;

		// Pass 1: Merge into partial stacks
		for (int i = 0; i < inv.size() && !stack.isEmpty(); i++) {
			ItemStack cur = inv.getStack(i);
			if (!cur.isEmpty() && cur.getCount() < max && ItemStack.areItemsAndComponentsEqual(cur, stack)) {
				int add = Math.min(max - cur.getCount(), stack.getCount());
				cur.increment(add);
				stack.decrement(add);
				moved += add;
			}
		}
		// Pass 2: Place into empty slots
		for (int i = 0; i < inv.size() && !stack.isEmpty(); i++) {
			ItemStack cur = inv.getStack(i);
			if (cur.isEmpty() && inv.isValid(i, stack)) {
				int put = Math.min(max, stack.getCount());
				inv.setStack(i, stack.copyWithCount(put));
				stack.decrement(put);
				moved += put;
			}
		}
		return moved;
	}

	// ==================== HOUSE BUILDER MATERIAL SYNERGY ====================

	public static synchronized int countMaterialInBackpack(MinecraftServer server, UUID uuid, Item targetItem) {
		if (server == null || targetItem == null || targetItem == Items.AIR) return 0;
		DefaultedList<ItemStack> slots = getPlayerSlots(server, uuid);
		int count = 0;
		for (int i = 0; i < TOTAL_SLOTS; i++) {
			ItemStack s = slots.get(i);
			if (!s.isEmpty() && s.isOf(targetItem) && !s.contains(DataComponentTypes.CUSTOM_NAME)) {
				count += s.getCount();
			}
		}
		return count;
	}

	public static synchronized int consumeMaterialFromBackpack(MinecraftServer server, UUID uuid, Item targetItem, int maxToTake) {
		if (server == null || targetItem == null || targetItem == Items.AIR || maxToTake <= 0) return 0;
		DefaultedList<ItemStack> slots = getPlayerSlots(server, uuid);
		int rem = maxToTake;
		int taken = 0;
		for (int i = 0; i < TOTAL_SLOTS && rem > 0; i++) {
			ItemStack s = slots.get(i);
			if (!s.isEmpty() && s.isOf(targetItem) && !s.contains(DataComponentTypes.CUSTOM_NAME)) {
				int take = Math.min(rem, s.getCount());
				s.decrement(take);
				if (s.isEmpty()) {
					slots.set(i, ItemStack.EMPTY);
				}
				rem -= take;
				taken += take;
			}
		}
		if (taken > 0) {
			markDirty(server);
		}
		return taken;
	}

	// ==================== HOTBAR AUTO-REFILL & MINING JUNK FILTER ====================

	public static boolean isMiningJunkItem(Item item) {
		return item != null && MINING_JUNK_ITEMS.contains(item);
	}

	/**
	 * When Mining Junk Filter is ON, keeps up to 1 stack (64) of common filler blocks in the
	 * player's inventory for emergency bridging/pillaring and auto-voids excess drops beyond 64.
	 */
	public static int filterMiningDropCount(PlayerProfile profile, PlayerInventory inv, ItemStack unitStack, int incomingCount) {
		if (profile == null || !profile.backpackFilterJunk || incomingCount <= 0 || unitStack == null || unitStack.isEmpty()) {
			return incomingCount;
		}
		Item item = unitStack.getItem();
		if (!MINING_JUNK_ITEMS.contains(item) || unitStack.contains(DataComponentTypes.CUSTOM_NAME)) {
			return incomingCount;
		}
		int have = 0;
		for (int i = 0; i <= PlayerInventory.OFF_HAND_SLOT; i++) {
			if (i >= 36 && i < PlayerInventory.OFF_HAND_SLOT) continue;
			ItemStack s = inv.getStack(i);
			if (!s.isEmpty() && s.isOf(item)) {
				have += s.getCount();
				if (have >= 64) {
					return 0;
				}
			}
		}
		return Math.min(incomingCount, 64 - have);
	}

	private static void tickHotbarAutoRefill(MinecraftServer server) {
		List<ServerPlayerEntity> players = server.getPlayerManager().getPlayerList();
		if (players.isEmpty()) {
			return;
		}
		for (int p = 0, pn = players.size(); p < pn; p++) {
			ServerPlayerEntity player = players.get(p);
			UUID uuid = player.getUuid();
			if (!player.isAlive() || player.isSpectator()) {
				HOTBAR_WATCH.remove(uuid);
				continue;
			}
			PlayerProfile profile = HardcoreStateManager.getProfile(player);
			if (!profile.backpackAutoRefill) {
				HOTBAR_WATCH.remove(uuid);
				continue;
			}

			HotbarWatchState watch = HOTBAR_WATCH.computeIfAbsent(uuid, k -> new HotbarWatchState());
			PlayerInventory inv = player.getInventory();
			boolean canRefillNow = watch.initialized
					&& player.currentScreenHandler == player.playerScreenHandler
					&& player.playerScreenHandler.getCursorStack().isEmpty();

			boolean didRefill = false;
			String refilledSummary = "";

			for (int idx = 0; idx < 10; idx++) {
				int invSlot = (idx < 9) ? idx : PlayerInventory.OFF_HAND_SLOT;
				ItemStack cur = inv.getStack(invSlot);

				if (canRefillNow && cur.isEmpty() && watch.prevCounts[idx] > 0) {
					ItemStack tmpl = watch.prevTemplates[idx];
					if (tmpl != null && !tmpl.isEmpty() && tmpl.getMaxCount() > 1) {
						int nowTotal = countMatchingInBag(inv, tmpl);
						if (nowTotal < watch.prevInvTotals[idx] && !wasJustDroppedByPlayer(player, tmpl.getItem())) {
							ItemStack pulled = pullMatchingStackFromBackpack(server, uuid, tmpl, tmpl.getMaxCount());
							if (!pulled.isEmpty()) {
								inv.setStack(invSlot, pulled);
								cur = pulled;
								didRefill = true;
								refilledSummary = "+" + pulled.getCount() + " " + pulled.getName().getString();
							}
						}
					}
				}

				if (cur.isEmpty()) {
					watch.prevTemplates[idx] = ItemStack.EMPTY;
					watch.prevCounts[idx] = 0;
					watch.prevInvTotals[idx] = 0;
				} else {
					ItemStack prevTmpl = watch.prevTemplates[idx];
					if (prevTmpl == null || prevTmpl.isEmpty() || !ItemStack.areItemsAndComponentsEqual(prevTmpl, cur)) {
						prevTmpl = cur.copyWithCount(1);
						watch.prevTemplates[idx] = prevTmpl;
					}
					watch.prevCounts[idx] = cur.getCount();
					watch.prevInvTotals[idx] = cur.getMaxCount() > 1 ? countMatchingInBag(inv, prevTmpl) : cur.getCount();
				}
			}

			watch.initialized = true;
			if (didRefill) {
				player.playerScreenHandler.sendContentUpdates();
				player.getEntityWorld().playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.35F, 1.35F);
				player.sendMessage(Text.literal("✦ Auto-Refill: " + refilledSummary + " · Void Backpack")
						.formatted(Formatting.AQUA), true);
				HardcoreNetworking.sendVoidBackpackSync(player, false, "", true);
				HardcoreNetworking.sendLightSyncState(player, "", true);
			}
		}
	}

	private static int countMatchingInBag(PlayerInventory inv, ItemStack template) {
		int total = 0;
		for (int i = 0; i <= PlayerInventory.OFF_HAND_SLOT; i++) {
			if (i >= 36 && i < PlayerInventory.OFF_HAND_SLOT) continue;
			ItemStack s = inv.getStack(i);
			if (!s.isEmpty() && ItemStack.areItemsAndComponentsEqual(s, template)) {
				total += s.getCount();
			}
		}
		return total;
	}

	private static boolean wasJustDroppedByPlayer(ServerPlayerEntity player, Item item) {
		ServerWorld world = player.getEntityWorld();
		Box box = new Box(player.getEyePos(), player.getEyePos()).expand(2.8D);
		List<ItemEntity> nearby = world.getEntitiesByClass(
				ItemEntity.class,
				box,
				e -> !e.isRemoved() && e.cannotPickup() && e.getItemAge() <= 5 && e.getStack().isOf(item)
		);
		return !nearby.isEmpty();
	}

	private static synchronized ItemStack pullMatchingStackFromBackpack(
			MinecraftServer server,
			UUID uuid,
			ItemStack template,
			int maxToTake
	) {
		if (server == null || template == null || template.isEmpty() || maxToTake <= 0) {
			return ItemStack.EMPTY;
		}
		DefaultedList<ItemStack> slots = getPlayerSlots(server, uuid);
		ItemStack result = ItemStack.EMPTY;
		int rem = maxToTake;
		for (int i = 0; i < TOTAL_SLOTS && rem > 0; i++) {
			ItemStack s = slots.get(i);
			if (s.isEmpty() || !ItemStack.areItemsAndComponentsEqual(s, template)) {
				continue;
			}
			int take = Math.min(rem, s.getCount());
			if (result.isEmpty()) {
				result = s.copyWithCount(take);
			} else {
				result.increment(take);
			}
			s.decrement(take);
			if (s.isEmpty()) {
				slots.set(i, ItemStack.EMPTY);
			}
			rem -= take;
		}
		if (!result.isEmpty()) {
			markDirty(server);
		}
		return result;
	}

	private static int getInt(JsonObject o, String k, int def) {
		try {
			return (o != null && o.has(k) && !o.get(k).isJsonNull()) ? o.get(k).getAsInt() : def;
		} catch (Exception e) {
			return def;
		}
	}

	private static boolean getBool(JsonObject o, String k, boolean def) {
		try {
			return (o != null && o.has(k) && !o.get(k).isJsonNull()) ? o.get(k).getAsBoolean() : def;
		} catch (Exception e) {
			return def;
		}
	}
}
