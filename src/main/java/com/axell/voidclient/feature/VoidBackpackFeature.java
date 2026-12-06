package com.axell.voidclient.feature;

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

import com.axell.voidclient.VoidMod;
import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.network.VoidNetworking;
import com.axell.voidclient.state.PlayerProfile;
import com.axell.voidclient.state.VoidStateManager;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;

public final class VoidBackpackFeature {
	public static final int PAGES = 5;
	public static final int SLOTS_PER_PAGE = 54;
	public static final int TOTAL_SLOTS = PAGES * SLOTS_PER_PAGE; // 270 dimensional slots
	private static final int QUICK_STACK_RADIUS = 10;

	private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

	private static final class WorldBackpacks {
		final Map<UUID, NonNullList<ItemStack>> byPlayer = new HashMap<>();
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
			if (server.getTickCount() % 2 == 0) {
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
		return server.getWorldPath(LevelResource.ROOT).resolve("void_backpacks.json");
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
					RegistryOps<JsonElement> ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
					JsonObject playersObj = root.getAsJsonObject("players");
					for (Map.Entry<String, JsonElement> entry : playersObj.entrySet()) {
						UUID uuid;
						try {
							uuid = UUID.fromString(entry.getKey());
						} catch (Exception ignored) {
							continue;
						}
						NonNullList<ItemStack> slots = NonNullList.withSize(TOTAL_SLOTS, ItemStack.EMPTY);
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
				VoidMod.LOGGER.error("Failed reading void_backpacks.json", e);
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
			RegistryOps<JsonElement> ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
			JsonObject root = new JsonObject();
			JsonObject playersObj = new JsonObject();

			for (Map.Entry<UUID, NonNullList<ItemStack>> entry : cachedData.byPlayer.entrySet()) {
				NonNullList<ItemStack> slots = entry.getValue();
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
			VoidMod.LOGGER.error("Failed saving void_backpacks.json", e);
		}
	}

	private static synchronized void markDirty(MinecraftServer server) {
		WorldBackpacks wb = getWorldData(server);
		wb.dirty = true;
		wb.ticksSinceChange = 0;
		changeSeq++;
	}

	public static synchronized NonNullList<ItemStack> getPlayerSlots(MinecraftServer server, UUID uuid) {
		WorldBackpacks wb = getWorldData(server);
		return wb.byPlayer.computeIfAbsent(uuid, k -> NonNullList.withSize(TOTAL_SLOTS, ItemStack.EMPTY));
	}

	public static synchronized List<ItemStack> snapshotSlotsForSync(MinecraftServer server, UUID uuid) {
		NonNullList<ItemStack> slots = getPlayerSlots(server, uuid);
		List<ItemStack> copy = new ArrayList<>(TOTAL_SLOTS);
		for (int i = 0; i < TOTAL_SLOTS; i++) {
			ItemStack s = slots.get(i);
			copy.add(s == null || s.isEmpty() ? ItemStack.EMPTY : s.copy());
		}
		return copy;
	}

	public static synchronized int getUsedSlotCount(MinecraftServer server, UUID uuid) {
		NonNullList<ItemStack> slots = getPlayerSlots(server, uuid);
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
		NonNullList<ItemStack> slots = getPlayerSlots(server, uuid);
		int startIdx = Math.max(0, Math.min(PAGES - 1, preferredPage)) * SLOTS_PER_PAGE;
		int maxStack = Math.max(1, stack.getMaxStackSize());
		int moved = 0;

		// Pass 1: Merge with existing identical stacks across all 270 slots (starting from preferredPage)
		if (maxStack > 1) {
			for (int step = 0; step < TOTAL_SLOTS && !stack.isEmpty(); step++) {
				int idx = (startIdx + step) % TOTAL_SLOTS;
				ItemStack cur = slots.get(idx);
				if (!cur.isEmpty() && cur.getCount() < cur.getMaxStackSize()
						&& ItemStack.isSameItemSameComponents(cur, stack)) {
					int room = cur.getMaxStackSize() - cur.getCount();
					int add = Math.min(room, stack.getCount());
					cur.grow(add);
					stack.shrink(add);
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
				stack.shrink(put);
				moved += put;
			}
		}

		if (moved > 0) {
			markDirty(server);
		}
		return moved;
	}

	public static synchronized String handleAction(ServerPlayer player, PlayerProfile profile, String action, JsonObject obj) {
		MinecraftServer server = McCompat.server(player);
		if (server == null) return "";

		return switch (action) {
			case "backpack_open" -> {
				VoidNetworking.sendVoidBackpackSync(player, true, "", true);
				yield "";
			}
			case "backpack_sync" -> {
				VoidNetworking.sendVoidBackpackSync(player, false, "", true);
				yield "";
			}
			case "backpack_toggle_overflow" -> {
				profile.backpackAutoOverflow = !profile.backpackAutoOverflow;
				VoidStateManager.save(server);
				String msg = "Overflow: " + (profile.backpackAutoOverflow ? "ON" : "OFF");
				VoidNetworking.sendVoidBackpackSync(player, false, msg, true);
				yield msg;
			}
			case "backpack_toggle_refill" -> {
				profile.backpackAutoRefill = !profile.backpackAutoRefill;
				VoidStateManager.save(server);
				String msg = "Auto-Refill: " + (profile.backpackAutoRefill ? "ON" : "OFF");
				VoidNetworking.sendVoidBackpackSync(player, false, msg, true);
				yield msg;
			}
			case "backpack_toggle_junk" -> {
				profile.backpackFilterJunk = !profile.backpackFilterJunk;
				VoidStateManager.save(server);
				String msg = "Junk Filter: " + (profile.backpackFilterJunk ? "ON" : "OFF");
				VoidNetworking.sendVoidBackpackSync(player, false, msg, true);
				yield msg;
			}
			case "backpack_withdraw" -> {
				int slot = getInt(obj, "slot", -1);
				boolean half = getBool(obj, "half", false);
				String msg = withdrawSlot(server, player, slot, half);
				VoidNetworking.sendVoidBackpackSync(player, false, msg, !msg.startsWith("Inventory is full"));
				yield "";
			}
			case "backpack_deposit_slot" -> {
				int invSlot = getInt(obj, "slot", -1);
				int page = getInt(obj, "page", 0);
				boolean half = getBool(obj, "half", false);
				String msg = depositPlayerSlot(server, player, invSlot, page, half);
				VoidNetworking.sendVoidBackpackSync(player, false, msg, !msg.startsWith("Void Backpack is full"));
				yield "";
			}
			case "backpack_deposit_matching" -> {
				int page = getInt(obj, "page", 0);
				String msg = depositBulkFromBag(server, player, true, page);
				VoidNetworking.sendVoidBackpackSync(player, false, msg, true);
				yield msg;
			}
			case "backpack_deposit_bag" -> {
				int page = getInt(obj, "page", 0);
				String msg = depositBulkFromBag(server, player, false, page);
				VoidNetworking.sendVoidBackpackSync(player, false, msg, true);
				yield msg;
			}
			case "backpack_sort" -> {
				sortBackpack(server, player);
				String msg = "Sorted Void Backpack";
				VoidNetworking.sendVoidBackpackSync(player, false, msg, true);
				yield msg;
			}
			case "backpack_sort_bag" -> {
				sortPlayerBag(player);
				String msg = "Sorted Player Bag";
				VoidNetworking.sendVoidBackpackSync(player, false, msg, true);
				yield msg;
			}
			case "backpack_quick_stack" -> {
				boolean includeBp = getBool(obj, "includeBackpack", true);
				String msg = quickStackNearbyChests(server, player, includeBp);
				boolean ok = !msg.startsWith("No matching");
				VoidNetworking.sendVoidBackpackSync(player, false, msg, ok);
				yield msg;
			}
			default -> "";
		};
	}

	private static String withdrawSlot(MinecraftServer server, ServerPlayer player, int bpSlot, boolean half) {
		if (bpSlot < 0 || bpSlot >= TOTAL_SLOTS) {
			return "";
		}
		NonNullList<ItemStack> slots = getPlayerSlots(server, player.getUUID());
		ItemStack src = slots.get(bpSlot);
		if (src.isEmpty()) {
			return "";
		}
		int take = half ? Math.max(1, (src.getCount() + 1) / 2) : src.getCount();
		ItemStack moving = src.copyWithCount(take);
		player.getInventory().add(moving);
		int actuallyMoved = take - moving.getCount();
		if (actuallyMoved <= 0) {
			return "Inventory is full!";
		}
		src.shrink(actuallyMoved);
		if (src.isEmpty()) {
			slots.set(bpSlot, ItemStack.EMPTY);
		}
		markDirty(server);
		player.inventoryMenu.broadcastChanges();
		McCompat.world(player).playSound(null, player.blockPosition(),
				SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.45F, 1.18F);
		return "";
	}

	private static String depositPlayerSlot(MinecraftServer server, ServerPlayer player, int invSlot, int page, boolean half) {
		Inventory inv = player.getInventory();
		if (invSlot < 0 || invSlot >= 36 && invSlot != Inventory.SLOT_OFFHAND) {
			return "";
		}
		ItemStack src = inv.getItem(invSlot);
		if (src.isEmpty()) {
			return "";
		}
		int take = half ? Math.max(1, (src.getCount() + 1) / 2) : src.getCount();
		ItemStack moving = src.copyWithCount(take);
		int moved = insertIntoBackpack(server, player.getUUID(), moving, page);
		if (moved <= 0) {
			return "Void Backpack is full!";
		}
		src.shrink(moved);
		if (src.isEmpty()) {
			inv.setItem(invSlot, ItemStack.EMPTY);
		}
		player.inventoryMenu.broadcastChanges();
		McCompat.world(player).playSound(null, player.blockPosition(),
				SoundEvents.BUNDLE_INSERT, SoundSource.PLAYERS, 0.65F, 1.12F);
		return "";
	}

	private static String depositBulkFromBag(MinecraftServer server, ServerPlayer player, boolean matchingOnly, int page) {
		NonNullList<ItemStack> bpSlots = getPlayerSlots(server, player.getUUID());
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

		Inventory inv = player.getInventory();
		int totalMoved = 0;
		// Main bag slots 9..35 only — never sweep the player's active hotbar 0..8!
		for (int i = 9; i < 36; i++) {
			ItemStack s = inv.getItem(i);
			if (s.isEmpty()) continue;
			if (matchingOnly && !existingItems.contains(s.getItem())) {
				continue;
			}
			ItemStack moving = s.copy();
			int moved = insertIntoBackpack(server, player.getUUID(), moving, page);
			if (moved > 0) {
				s.shrink(moved);
				if (s.isEmpty()) {
					inv.setItem(i, ItemStack.EMPTY);
				}
				totalMoved += moved;
			}
		}
		if (totalMoved > 0) {
			player.inventoryMenu.broadcastChanges();
			McCompat.world(player).playSound(null, player.blockPosition(),
					SoundEvents.BUNDLE_INSERT, SoundSource.PLAYERS, 0.8F, 1.05F);
			return "Deposited " + totalMoved + " items";
		}
		return matchingOnly ? "No matching items" : "Bag is empty";
	}

	public static synchronized void sortBackpack(MinecraftServer server, ServerPlayer player) {
		NonNullList<ItemStack> slots = getPlayerSlots(server, player.getUUID());
		List<ItemStack> merged = consolidateAndSort(slots, 0, TOTAL_SLOTS);
		for (int i = 0; i < TOTAL_SLOTS; i++) {
			slots.set(i, i < merged.size() ? merged.get(i) : ItemStack.EMPTY);
		}
		markDirty(server);
		McCompat.world(player).playSound(null, player.blockPosition(),
				SoundEvents.UI_LOOM_SELECT_PATTERN, SoundSource.PLAYERS, 0.7F, 1.25F);
	}

	public static void sortPlayerBag(ServerPlayer player) {
		Inventory inv = player.getInventory();
		List<ItemStack> raw = new ArrayList<>(27);
		for (int i = 9; i < 36; i++) {
			raw.add(inv.getItem(i));
		}
		List<ItemStack> sorted = consolidateAndSort(raw, 0, raw.size());
		for (int i = 9; i < 36; i++) {
			int idx = i - 9;
			inv.setItem(i, idx < sorted.size() ? sorted.get(idx) : ItemStack.EMPTY);
		}
		player.inventoryMenu.broadcastChanges();
		McCompat.world(player).playSound(null, player.blockPosition(),
				SoundEvents.UI_LOOM_SELECT_PATTERN, SoundSource.PLAYERS, 0.7F, 1.32F);
	}

	private static List<ItemStack> consolidateAndSort(List<ItemStack> input, int from, int to) {
		List<ItemStack> merged = new ArrayList<>();
		for (int i = from; i < to && i < input.size(); i++) {
			ItemStack src = input.get(i);
			if (src == null || src.isEmpty()) continue;
			ItemStack copy = src.copy();
			int max = Math.max(1, copy.getMaxStackSize());
			if (max > 1) {
				for (ItemStack m : merged) {
					if (m.getCount() < m.getMaxStackSize() && ItemStack.isSameItemSameComponents(m, copy)) {
						int add = Math.min(m.getMaxStackSize() - m.getCount(), copy.getCount());
						m.grow(add);
						copy.shrink(add);
						if (copy.isEmpty()) break;
					}
				}
			}
			while (!copy.isEmpty()) {
				int batch = Math.min(max, copy.getCount());
				merged.add(copy.copyWithCount(batch));
				copy.shrink(batch);
			}
		}

		merged.sort(Comparator
				.comparingInt(VoidBackpackFeature::classifySortGroup)
				.thenComparing(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).toString())
				.thenComparing(Comparator.comparingInt(ItemStack::getCount).reversed()));
		return merged;
	}

	public static int classifySortGroup(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return 99;
		Item item = stack.getItem();
		Identifier id = BuiltInRegistries.ITEM.getKey(item);
		String path = id.getPath().toLowerCase(Locale.ROOT);

		// 0: Gear, Weapons, Tools, Armor, Shields, Totems, Mod artifacts
		if (VoidMod.MOD_ID.equals(id.getNamespace())
				|| stack.isDamageableItem()
				|| item == Items.TOTEM_OF_UNDYING
				|| stack.has(DataComponents.WEAPON)
				|| stack.has(DataComponents.TOOL)
				|| stack.has(DataComponents.EQUIPPABLE)) {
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
		if (stack.has(DataComponents.FOOD) || stack.has(DataComponents.POTION_CONTENTS)) {
			return 3;
		}
		// 4: Materials, Books, Misc
		return 4;
	}

	/**
	 * Quick-stacks matching items from the player's main bag (9..35) — and optionally Void Backpack —
	 * into nearby Chests, Double Chests, Barrels, and Shulker Boxes within 10 blocks!
	 */
	public static synchronized String quickStackNearbyChests(MinecraftServer server, ServerPlayer player, boolean includeBackpack) {
		ServerLevel world = McCompat.world(player);
		List<ContainerTarget> containers = findNearbyStorageContainers(world, player.blockPosition(), QUICK_STACK_RADIUS);
		if (containers.isEmpty()) {
			return "No matching chests nearby";
		}

		Inventory inv = player.getInventory();
		NonNullList<ItemStack> bpSlots = includeBackpack ? getPlayerSlots(server, player.getUUID()) : null;

		int totalStacked = 0;
		int touchedContainers = 0;
		boolean bpChanged = false;
		boolean bagChanged = false;

		for (ContainerTarget target : containers) {
			Container chest = target.inventory();
			Set<Item> presentItems = new HashSet<>();
			for (int s = 0; s < chest.getContainerSize(); s++) {
				ItemStack cs = chest.getItem(s);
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
				ItemStack src = inv.getItem(i);
				if (src.isEmpty() || !presentItems.contains(src.getItem())) continue;
				if (!canPutInContainer(chest, src)) continue;
				int moved = insertIntoInventory(chest, src);
				if (moved > 0) {
					if (src.isEmpty()) inv.setItem(i, ItemStack.EMPTY);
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
				chest.setChanged();
				totalStacked += movedIntoThis;
				touchedContainers++;
				BlockPos p = target.pos();
				world.sendParticles(ParticleTypes.HAPPY_VILLAGER,
						p.getX() + 0.5D, p.getY() + 0.85D, p.getZ() + 0.5D,
						5, 0.28D, 0.22D, 0.28D, 0.02D);
				world.sendParticles(ParticleTypes.END_ROD,
						p.getX() + 0.5D, p.getY() + 0.9D, p.getZ() + 0.5D,
						3, 0.2D, 0.2D, 0.2D, 0.01D);
			}
		}

		if (bpChanged) {
			markDirty(server);
		}
		if (bagChanged) {
			player.inventoryMenu.broadcastChanges();
		}

		if (totalStacked > 0) {
			world.playSound(null, player.blockPosition(),
					SoundEvents.BARREL_CLOSE, SoundSource.BLOCKS, 0.8F, 1.18F);
			world.playSound(null, player.blockPosition(),
					SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.55F, 1.35F);
			return "Quick-Stacked " + totalStacked + " items";
		}
		return "No matching items nearby";
	}

	public record ContainerTarget(BlockPos pos, Container inventory, boolean isShulker) {
	}

	public static List<ContainerTarget> findNearbyStorageContainers(ServerLevel world, BlockPos center, int radius) {
		List<ContainerTarget> out = new ArrayList<>();
		Set<Long> visitedPositions = new HashSet<>();
		BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();

		for (int dy = -radius; dy <= radius; dy++) {
			int wy = center.getY() + dy;
			if (wy < world.getMinY() || wy > world.getMaxY()) continue;
			for (int dz = -radius; dz <= radius; dz++) {
				for (int dx = -radius; dx <= radius; dx++) {
					mpos.set(center.getX() + dx, wy, center.getZ() + dz);
					long key = mpos.asLong();
					if (visitedPositions.contains(key)) continue;
					if (!world.hasChunk(mpos.getX() >> 4, mpos.getZ() >> 4)) continue;

					BlockEntity be = world.getBlockEntity(mpos);
					if (be == null) continue;
					// Never touch unopened natural dungeon/structure loot chests!
					if (be instanceof RandomizableContainer li && li.getLootTable() != null) {
						continue;
					}

					if (be instanceof ChestBlockEntity) {
						BlockState st = world.getBlockState(mpos);
						BlockPos imm = mpos.immutable();
						visitedPositions.add(key);
						if (st.getBlock() instanceof ChestBlock chestBlock) {
							Container chestInv = ChestBlock.getContainer(chestBlock, st, world, imm, true);
							if (chestInv != null) {
								// Mark adjacent partner chest half visited if double chest
								for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.Plane.HORIZONTAL) {
									BlockPos adj = imm.relative(dir);
									BlockState adjSt = world.getBlockState(adj);
									if (adjSt.getBlock() == chestBlock) {
										Container adjInv = ChestBlock.getContainer(chestBlock, adjSt, world, adj, true);
										if (adjInv != null && adjInv.getContainerSize() == chestInv.getContainerSize() && chestInv.getContainerSize() > 27) {
											visitedPositions.add(adj.asLong());
										}
									}
								}
								out.add(new ContainerTarget(imm, chestInv, false));
							}
						} else if (be instanceof Container fallbackInv) {
							out.add(new ContainerTarget(imm, fallbackInv, false));
						}
					} else if (be instanceof BarrelBlockEntity barrel) {
						visitedPositions.add(key);
						out.add(new ContainerTarget(mpos.immutable(), barrel, false));
					} else if (be instanceof ShulkerBoxBlockEntity shulker) {
						visitedPositions.add(key);
						out.add(new ContainerTarget(mpos.immutable(), shulker, true));
					}
				}
			}
		}
		return out;
	}

	private static boolean canPutInContainer(Container container, ItemStack stack) {
		if (container instanceof ShulkerBoxBlockEntity) {
			return stack.getItem().canFitInsideContainerItems();
		}
		return container.canPlaceItem(0, stack);
	}

	private static int insertIntoInventory(Container inv, ItemStack stack) {
		int max = Math.min(inv.getMaxStackSize(), Math.max(1, stack.getMaxStackSize()));
		int moved = 0;

		// Pass 1: Merge into partial stacks
		for (int i = 0; i < inv.getContainerSize() && !stack.isEmpty(); i++) {
			ItemStack cur = inv.getItem(i);
			if (!cur.isEmpty() && cur.getCount() < max && ItemStack.isSameItemSameComponents(cur, stack)) {
				int add = Math.min(max - cur.getCount(), stack.getCount());
				cur.grow(add);
				stack.shrink(add);
				moved += add;
			}
		}
		// Pass 2: Place into empty slots
		for (int i = 0; i < inv.getContainerSize() && !stack.isEmpty(); i++) {
			ItemStack cur = inv.getItem(i);
			if (cur.isEmpty() && inv.canPlaceItem(i, stack)) {
				int put = Math.min(max, stack.getCount());
				inv.setItem(i, stack.copyWithCount(put));
				stack.shrink(put);
				moved += put;
			}
		}
		return moved;
	}

	// ==================== HOUSE BUILDER MATERIAL SYNERGY ====================

	public static synchronized int countMaterialInBackpack(MinecraftServer server, UUID uuid, Item targetItem) {
		if (server == null || targetItem == null || targetItem == Items.AIR) return 0;
		NonNullList<ItemStack> slots = getPlayerSlots(server, uuid);
		int count = 0;
		for (int i = 0; i < TOTAL_SLOTS; i++) {
			ItemStack s = slots.get(i);
			if (!s.isEmpty() && s.is(targetItem) && !s.has(DataComponents.CUSTOM_NAME)) {
				count += s.getCount();
			}
		}
		return count;
	}

	public static synchronized int consumeMaterialFromBackpack(MinecraftServer server, UUID uuid, Item targetItem, int maxToTake) {
		if (server == null || targetItem == null || targetItem == Items.AIR || maxToTake <= 0) return 0;
		NonNullList<ItemStack> slots = getPlayerSlots(server, uuid);
		int rem = maxToTake;
		int taken = 0;
		for (int i = 0; i < TOTAL_SLOTS && rem > 0; i++) {
			ItemStack s = slots.get(i);
			if (!s.isEmpty() && s.is(targetItem) && !s.has(DataComponents.CUSTOM_NAME)) {
				int take = Math.min(rem, s.getCount());
				s.shrink(take);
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
	public static int filterMiningDropCount(PlayerProfile profile, Inventory inv, ItemStack unitStack, int incomingCount) {
		if (profile == null || !profile.backpackFilterJunk || incomingCount <= 0 || unitStack == null || unitStack.isEmpty()) {
			return incomingCount;
		}
		Item item = unitStack.getItem();
		if (!MINING_JUNK_ITEMS.contains(item) || unitStack.has(DataComponents.CUSTOM_NAME)) {
			return incomingCount;
		}
		int have = 0;
		for (int i = 0; i <= Inventory.SLOT_OFFHAND; i++) {
			if (i >= 36 && i < Inventory.SLOT_OFFHAND) continue;
			ItemStack s = inv.getItem(i);
			if (!s.isEmpty() && s.is(item)) {
				have += s.getCount();
				if (have >= 64) {
					return 0;
				}
			}
		}
		return Math.min(incomingCount, 64 - have);
	}

	private static void tickHotbarAutoRefill(MinecraftServer server) {
		List<ServerPlayer> players = server.getPlayerList().getPlayers();
		if (players.isEmpty()) {
			return;
		}
		for (int p = 0, pn = players.size(); p < pn; p++) {
			ServerPlayer player = players.get(p);
			UUID uuid = player.getUUID();
			if (!player.isAlive() || player.isSpectator()) {
				HOTBAR_WATCH.remove(uuid);
				continue;
			}
			PlayerProfile profile = VoidStateManager.getProfile(player);
			if (!profile.backpackAutoRefill) {
				HOTBAR_WATCH.remove(uuid);
				continue;
			}

			HotbarWatchState watch = HOTBAR_WATCH.computeIfAbsent(uuid, k -> new HotbarWatchState());
			Inventory inv = player.getInventory();
			boolean canRefillNow = watch.initialized
					&& player.containerMenu == player.inventoryMenu
					&& player.inventoryMenu.getCarried().isEmpty();

			boolean didRefill = false;
			String refilledSummary = "";

			for (int idx = 0; idx < 10; idx++) {
				int invSlot = (idx < 9) ? idx : Inventory.SLOT_OFFHAND;
				ItemStack cur = inv.getItem(invSlot);

				if (canRefillNow && cur.isEmpty() && watch.prevCounts[idx] > 0) {
					ItemStack tmpl = watch.prevTemplates[idx];
					if (tmpl != null && !tmpl.isEmpty() && tmpl.getMaxStackSize() > 1) {
						int nowTotal = countMatchingInBag(inv, tmpl);
						if (nowTotal < watch.prevInvTotals[idx] && !wasJustDroppedByPlayer(player, tmpl.getItem())) {
							ItemStack pulled = pullMatchingStackFromBackpack(server, uuid, tmpl, tmpl.getMaxStackSize());
							if (!pulled.isEmpty()) {
								inv.setItem(invSlot, pulled);
								cur = pulled;
								didRefill = true;
								refilledSummary = "+" + pulled.getCount() + " " + pulled.getHoverName().getString();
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
					if (prevTmpl == null || prevTmpl.isEmpty() || !ItemStack.isSameItemSameComponents(prevTmpl, cur)) {
						prevTmpl = cur.copyWithCount(1);
						watch.prevTemplates[idx] = prevTmpl;
					}
					watch.prevCounts[idx] = cur.getCount();
					watch.prevInvTotals[idx] = cur.getMaxStackSize() > 1 ? countMatchingInBag(inv, prevTmpl) : cur.getCount();
				}
			}

			watch.initialized = true;
			if (didRefill) {
				player.inventoryMenu.broadcastChanges();
				McCompat.world(player).playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.35F, 1.35F);
				player.displayClientMessage(Component.literal("✦ Auto-Refill: " + refilledSummary + " · Void Backpack")
						.withStyle(ChatFormatting.AQUA), true);
				VoidNetworking.sendVoidBackpackSync(player, false, "", true);
				VoidNetworking.sendLightSyncState(player, "", true);
			}
		}
	}

	private static int countMatchingInBag(Inventory inv, ItemStack template) {
		int total = 0;
		for (int i = 0; i <= Inventory.SLOT_OFFHAND; i++) {
			if (i >= 36 && i < Inventory.SLOT_OFFHAND) continue;
			ItemStack s = inv.getItem(i);
			if (!s.isEmpty() && ItemStack.isSameItemSameComponents(s, template)) {
				total += s.getCount();
			}
		}
		return total;
	}

	private static boolean wasJustDroppedByPlayer(ServerPlayer player, Item item) {
		ServerLevel world = McCompat.world(player);
		AABB box = new AABB(player.getEyePosition(), player.getEyePosition()).inflate(2.8D);
		List<ItemEntity> nearby = world.getEntitiesOfClass(
				ItemEntity.class,
				box,
				e -> !e.isRemoved() && e.hasPickUpDelay() && e.getAge() <= 5 && e.getItem().is(item)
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
		NonNullList<ItemStack> slots = getPlayerSlots(server, uuid);
		ItemStack result = ItemStack.EMPTY;
		int rem = maxToTake;
		for (int i = 0; i < TOTAL_SLOTS && rem > 0; i++) {
			ItemStack s = slots.get(i);
			if (s.isEmpty() || !ItemStack.isSameItemSameComponents(s, template)) {
				continue;
			}
			int take = Math.min(rem, s.getCount());
			if (result.isEmpty()) {
				result = s.copyWithCount(take);
			} else {
				result.grow(take);
			}
			s.shrink(take);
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
