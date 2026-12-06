package com.axell.voidclient.feature;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RedStoneOreBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import com.axell.voidclient.network.VoidNetworking;
import com.axell.voidclient.state.VoidStateManager;
import com.axell.voidclient.state.PlayerProfile;

public final class VeinMinerHandler {
	private static final Set<UUID> ACTIVE_VEIN_PLAYERS = new HashSet<>();
	private static final TagKey<Block> C_ORES_TAG = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "ores"));
	private static final TagKey<Block> FORGE_ORES_TAG = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("forge", "ores"));
	private static final TagKey<Block> C_RAW_BLOCKS_TAG = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "storage_blocks/raw_materials"));
	private static final int[][] FACES_6 = {
			{1, 0, 0}, {-1, 0, 0},
			{0, 1, 0}, {0, -1, 0},
			{0, 0, 1}, {0, 0, -1}
	};

	private VeinMinerHandler() {
	}

	public static void register() {
		// Primary block break interception is handled via ServerPlayerInteractionManagerMixin#tryBreakBlock(@At("RETURN"))
		// so that Block#afterBreak has already spawned Block #1's ItemEntity drops before Auto-Collect runs.
	}

	public static boolean isActiveVeinPlayer(UUID uuid) {
		return ACTIVE_VEIN_PLAYERS.contains(uuid);
	}

	public static boolean needsPreBreakCapture(BlockState state) {
		return state != null && !state.isAir() && (isOreBlock(state) || isTreeLog(state));
	}

	public static void handlePrimaryBlockBroken(
			ServerLevel serverWorld,
			ServerPlayer serverPlayer,
			BlockPos pos,
			BlockState state,
			ItemStack preBreakTool,
			Set<Integer> preBreakItemIds
	) {
		if (serverPlayer.isCreative() || serverPlayer.isSpectator()) {
			return;
		}
		UUID uuid = serverPlayer.getUUID();
		if (ACTIVE_VEIN_PLAYERS.contains(uuid)) {
			return;
		}

		PlayerProfile profile = VoidStateManager.getProfile(serverPlayer);
		SystemQuestFeature.onBlockBroken(serverWorld, serverPlayer, pos, state);
		ItemStack liveTool = serverPlayer.getMainHandItem();
		ItemStack effectiveRefTool = preBreakTool.isEmpty() ? liveTool : preBreakTool;

		boolean isOre = isOreBlock(state);
		boolean isLog = isTreeLog(state);
		boolean shouldAutoCollectPrimary = profile.veinAutoCollect && (isOre || (isLog && profile.treeCapitator));
		int fortuneBonus = isOre ? getFortuneIfBothSilkAndFortune(serverWorld, effectiveRefTool) : 0;

		long preBpSeq = VoidBackpackFeature.getChangeSeq();

		// 1. Auto-Collect (and apply Silk+Fortune God-Stack if present) on Block #1's freshly spawned drops
		if (shouldAutoCollectPrimary || fortuneBonus > 0) {
			processPrimaryBlockDrops(
					serverWorld,
					serverPlayer,
					pos,
					shouldAutoCollectPrimary,
					fortuneBonus,
					preBreakItemIds
			);
		}

		// 2. Apply Ore Plus+ bonus drops to Block #1 as well
		if (isOre) {
			grantOrePlusBonus(serverWorld, serverPlayer, pos, state, effectiveRefTool);
		}

		// 3. Chain-mine connected Vein / Tree blocks
		if (isOre && profile.veinMiner && isValidOreTool(effectiveRefTool, state)) {
			ACTIVE_VEIN_PLAYERS.add(uuid);
			try {
				runVeinMine(serverWorld, serverPlayer, pos, state, liveTool, effectiveRefTool, profile);
				serverPlayer.inventoryMenu.broadcastChanges();
			} finally {
				ACTIVE_VEIN_PLAYERS.remove(uuid);
			}
		} else if (isLog && profile.treeCapitator && effectiveRefTool.is(ItemTags.AXES)) {
			if (hasMatchingNaturalLeavesNearby(serverWorld, pos, state.getBlock())) {
				ACTIVE_VEIN_PLAYERS.add(uuid);
				try {
					runTreeCapitator(serverWorld, serverPlayer, pos, state, liveTool, profile);
					serverPlayer.inventoryMenu.broadcastChanges();
				} finally {
					ACTIVE_VEIN_PLAYERS.remove(uuid);
				}
			}
		}

		if (VoidBackpackFeature.getChangeSeq() != preBpSeq) {
			VoidNetworking.sendVoidBackpackSync(serverPlayer, false, "", true);
		}
	}

	private static void processPrimaryBlockDrops(
			ServerLevel world,
			ServerPlayer player,
			BlockPos pos,
			boolean autoCollect,
			int godStackFortune,
			Set<Integer> preBreakItemIds
	) {
		List<ItemEntity> freshDrops = world.getEntitiesOfClass(
				ItemEntity.class,
				new AABB(pos).inflate(2.35),
				e -> !e.isRemoved() && e.getAge() <= 2 && (preBreakItemIds == null || !preBreakItemIds.contains(e.getId()))
		);
		if (freshDrops.isEmpty()) {
			return;
		}

		boolean inventoryChanged = false;

		for (ItemEntity entity : freshDrops) {
			ItemStack stack = entity.getItem();
			if (stack.isEmpty()) continue;

			ItemStack unitStack = stack.copyWithCount(1);
			int totalCount = stack.getCount();
			boolean modified = false;

			// If tool had BOTH Silk Touch + Fortune (God-Stack), convert Silk-dropped ore block count with Fortune!
			if (godStackFortune > 0 && isDroppedOreBlockItem(unitStack)) {
				int mult = 1 + world.getRandom().nextInt(godStackFortune + 1);
				totalCount *= mult;
				modified = true;
			}

			int maxSize = Math.max(1, unitStack.getMaxStackSize());
			if (autoCollect) {
				PlayerProfile profile = VoidStateManager.getProfile(player);
				totalCount = VoidBackpackFeature.filterMiningDropCount(profile, player.getInventory(), unitStack, totalCount);
				if (totalCount <= 0) {
					entity.discard();
					continue;
				}
				boolean overflowToBp = profile.backpackAutoOverflow;
				int remaining = totalCount;
				int leftover = 0;
				while (remaining > 0) {
					int batch = Math.min(maxSize, remaining);
					ItemStack part = unitStack.copyWithCount(batch);
					player.getInventory().add(part);
					if (!part.isEmpty() && overflowToBp) {
						VoidBackpackFeature.insertIntoBackpack(world.getServer(), player.getUUID(), part, 0);
					}
					if (!part.isEmpty()) {
						leftover += part.getCount();
					}
					remaining -= batch;
				}
				inventoryChanged = true;
				if (leftover <= 0) {
					entity.discard();
				} else {
					int firstLeft = Math.min(maxSize, leftover);
					entity.setItem(unitStack.copyWithCount(firstLeft));
					leftover -= firstLeft;
					while (leftover > 0) {
						int batch = Math.min(maxSize, leftover);
						Block.popResource(world, player.blockPosition(), unitStack.copyWithCount(batch));
						leftover -= batch;
					}
				}
			} else if (modified) {
				int remaining = totalCount;
				int firstBatch = Math.min(maxSize, remaining);
				entity.setItem(unitStack.copyWithCount(firstBatch));
				remaining -= firstBatch;
				while (remaining > 0) {
					int batch = Math.min(maxSize, remaining);
					Block.popResource(world, pos, unitStack.copyWithCount(batch));
					remaining -= batch;
				}
			}
		}

		if (inventoryChanged) {
			player.inventoryMenu.broadcastChanges();
		}
	}

	private static void runVeinMine(ServerLevel world, ServerPlayer player, BlockPos origin, BlockState targetState, ItemStack liveTool, ItemStack refTool, PlayerProfile profile) {
		String targetFamily = getOreFamily(targetState.getBlock());
		int maxBlocks = profile.veinMaxBlocks;
		ItemStack lootTool = buildEffectiveLootTool(world, refTool);

		Queue<BlockPos> queue = new ArrayDeque<>();
		Set<BlockPos> visited = new HashSet<>();
		visited.add(origin.immutable());
		enqueueNeighbors26(origin, visited, queue);

		int broken = 0;
		while (!queue.isEmpty() && broken < maxBlocks - 1) {
			if (!liveTool.isEmpty() && liveTool.isDamageableItem() && liveTool.getDamageValue() >= liveTool.getMaxDamage() - 1) {
				break;
			}
			BlockPos current = queue.poll();
			BlockState state = world.getBlockState(current);
			if (!isOreBlock(state) || !getOreFamily(state.getBlock()).equals(targetFamily)) {
				continue;
			}
			breakAndCollect(world, player, current, state, liveTool, lootTool, profile.veinAutoCollect, true);
			SystemQuestFeature.onBlockBroken(world, player, current, state);
			broken++;
			enqueueNeighbors26(current, visited, queue);
		}
	}

	private static void runTreeCapitator(ServerLevel world, ServerPlayer player, BlockPos origin, BlockState targetState, ItemStack tool, PlayerProfile profile) {
		Block originBlock = targetState.getBlock();
		int maxBlocks = profile.veinMaxBlocks;
		int maxHorizRadius = getMaxBranchRadius(originBlock);

		Queue<BlockPos> queue = new ArrayDeque<>();
		Set<BlockPos> visited = new HashSet<>();
		Set<BlockPos> brokenLogs = new HashSet<>();
		BlockPos originImm = origin.immutable();
		visited.add(originImm);
		brokenLogs.add(originImm);
		enqueueTreeNeighbors(originImm, originImm, visited, queue);

		int broken = 0;
		while (!queue.isEmpty() && broken < maxBlocks - 1) {
			if (tool.isEmpty() || (tool.isDamageableItem() && tool.getDamageValue() >= tool.getMaxDamage() - 1)) {
				break;
			}
			BlockPos current = queue.poll();
			if (current.getY() < origin.getY() - 1
					|| Math.abs(current.getX() - origin.getX()) > maxHorizRadius
					|| Math.abs(current.getZ() - origin.getZ()) > maxHorizRadius) {
				continue;
			}
			BlockState state = world.getBlockState(current);
			if (state.getBlock() != originBlock) {
				continue;
			}
			// Do not jump horizontally into a neighboring tree's separate grounded trunk!
			if ((Math.abs(current.getX() - origin.getX()) > 1 || Math.abs(current.getZ() - origin.getZ()) > 1)
					&& isSeparateGroundedTrunk(world, current, originBlock, origin, brokenLogs)) {
				continue;
			}

			breakAndCollect(world, player, current, state, tool, tool, profile.veinAutoCollect, false);
			SystemQuestFeature.onBlockBroken(world, player, current, state);
			BlockPos curImm = current.immutable();
			brokenLogs.add(curImm);
			broken++;
			enqueueTreeNeighbors(curImm, originImm, visited, queue);
		}

		if (profile.fastLeafDecay && !brokenLogs.isEmpty()) {
			decayIsolatedTreeLeaves(world, player, originBlock, brokenLogs, profile.veinAutoCollect);
		}
	}

	private static void decayIsolatedTreeLeaves(ServerLevel world, ServerPlayer player, Block originLogBlock, Set<BlockPos> brokenLogs, boolean autoCollect) {
		int maxLeafSteps = 6;
		Map<BlockPos, Integer> distFromFelled = new HashMap<>();
		Queue<BlockPos> leafQueue = new ArrayDeque<>();

		int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;

		for (BlockPos logPos : brokenLogs) {
			minX = Math.min(minX, logPos.getX());
			minY = Math.min(minY, logPos.getY());
			minZ = Math.min(minZ, logPos.getZ());
			maxX = Math.max(maxX, logPos.getX());
			maxY = Math.max(maxY, logPos.getY());
			maxZ = Math.max(maxZ, logPos.getZ());

			for (int[] d : FACES_6) {
				BlockPos adj = logPos.offset(d[0], d[1], d[2]).immutable();
				if (brokenLogs.contains(adj) || distFromFelled.containsKey(adj)) continue;
				if (matchesTreeLeaf(originLogBlock, world.getBlockState(adj))) {
					distFromFelled.put(adj, 1);
					leafQueue.add(adj);
				}
			}
		}

		while (!leafQueue.isEmpty() && distFromFelled.size() < 512) {
			BlockPos cur = leafQueue.poll();
			int curDist = distFromFelled.get(cur);
			if (curDist >= maxLeafSteps) continue;

			for (int[] d : FACES_6) {
				BlockPos nxt = cur.offset(d[0], d[1], d[2]).immutable();
				if (brokenLogs.contains(nxt) || distFromFelled.containsKey(nxt)) continue;
				if (matchesTreeLeaf(originLogBlock, world.getBlockState(nxt))) {
					distFromFelled.put(nxt, curDist + 1);
					leafQueue.add(nxt);
				}
			}
		}

		if (distFromFelled.isEmpty()) {
			return;
		}

		Map<BlockPos, Integer> distFromStanding = new HashMap<>();
		Queue<BlockPos> standingQueue = new ArrayDeque<>();
		int margin = maxLeafSteps + 2;

		for (int x = minX - margin; x <= maxX + margin; x++) {
			for (int y = minY - 2; y <= maxY + margin; y++) {
				for (int z = minZ - margin; z <= maxZ + margin; z++) {
					BlockPos scan = new BlockPos(x, y, z);
					if (brokenLogs.contains(scan)) continue;
					BlockState st = world.getBlockState(scan);
					if (!isTreeLog(st)) continue;

					for (int[] d : FACES_6) {
						BlockPos adj = scan.offset(d[0], d[1], d[2]).immutable();
						if (distFromStanding.containsKey(adj)) continue;
						BlockState adjState = world.getBlockState(adj);
						if (isNaturalLeaf(adjState)) {
							distFromStanding.put(adj, 1);
							standingQueue.add(adj);
						}
					}
				}
			}
		}

		while (!standingQueue.isEmpty()) {
			BlockPos cur = standingQueue.poll();
			int curDist = distFromStanding.get(cur);
			if (curDist >= maxLeafSteps) continue;

			for (int[] d : FACES_6) {
				BlockPos nxt = cur.offset(d[0], d[1], d[2]).immutable();
				Integer prev = distFromStanding.get(nxt);
				if (prev != null && prev <= curDist + 1) continue;
				if (nxt.getX() < minX - margin || nxt.getX() > maxX + margin
						|| nxt.getY() < minY - 3 || nxt.getY() > maxY + margin
						|| nxt.getZ() < minZ - margin || nxt.getZ() > maxZ + margin) {
					continue;
				}
				if (isNaturalLeaf(world.getBlockState(nxt))) {
					distFromStanding.put(nxt, curDist + 1);
					standingQueue.add(nxt);
				}
			}
		}

		int decayed = 0;
		for (Map.Entry<BlockPos, Integer> entry : distFromFelled.entrySet()) {
			if (decayed >= 220) break;
			BlockPos leafPos = entry.getKey();
			int dFelled = entry.getValue();
			Integer dStanding = distFromStanding.get(leafPos);

			if (dStanding != null && dStanding <= dFelled) {
				continue;
			}

			BlockState leafState = world.getBlockState(leafPos);
			if (!matchesTreeLeaf(originLogBlock, leafState)) {
				continue;
			}
			List<ItemStack> drops = Block.getDrops(leafState, world, leafPos, null, player, ItemStack.EMPTY);
			// NOTIFY_LISTENERS syncs clients & lighting without firing 6x neighbor leaf distance cascades per broken leaf.
			world.setBlock(leafPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			deliverDrops(world, player, leafPos, drops, autoCollect);
			decayed++;
		}
	}

	private static void enqueueTreeNeighbors(BlockPos center, BlockPos origin, Set<BlockPos> visited, Queue<BlockPos> queue) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = -1; dy <= 1; dy++) {
				for (int dz = -1; dz <= 1; dz++) {
					if (dx == 0 && dy == 0 && dz == 0) continue;
					BlockPos next = center.offset(dx, dy, dz);
					if (dy < 0 && (Math.abs(next.getX() - origin.getX()) > 1 || Math.abs(next.getZ() - origin.getZ()) > 1)) {
						continue;
					}
					if (visited.add(next.immutable())) {
						queue.add(next.immutable());
					}
				}
			}
		}
	}

	private static boolean isSeparateGroundedTrunk(ServerLevel world, BlockPos pos, Block logBlock, BlockPos origin, Set<BlockPos> brokenLogs) {
		int logsBelow = 0;
		for (int step = 1; step <= 16; step++) {
			BlockPos below = pos.below(step);
			if (brokenLogs.contains(below)) {
				return false;
			}
			BlockState st = world.getBlockState(below);
			if (st.getBlock() == logBlock) {
				logsBelow++;
				continue;
			}
			if (logsBelow >= 1 && isTreeSoil(st)) {
				return Math.abs(below.getX() - origin.getX()) > 1 || Math.abs(below.getZ() - origin.getZ()) > 1;
			}
			break;
		}
		return false;
	}

	private static boolean isTreeSoil(BlockState state) {
		return state.is(BlockTags.DIRT)
				|| state.is(Blocks.MUD)
				|| state.is(Blocks.MUDDY_MANGROVE_ROOTS)
				|| state.is(Blocks.MANGROVE_ROOTS)
				|| state.is(Blocks.NETHERRACK)
				|| state.is(Blocks.CRIMSON_NYLIUM)
				|| state.is(Blocks.WARPED_NYLIUM);
	}

	private static int getMaxBranchRadius(Block logBlock) {
		if (logBlock == Blocks.BIRCH_LOG || logBlock == Blocks.SPRUCE_LOG) {
			return 3;
		}
		return 8;
	}

	private static void breakAndCollect(ServerLevel world, ServerPlayer player, BlockPos pos, BlockState state, ItemStack liveTool, ItemStack lootTool, boolean autoCollect, boolean applyOrePlus) {
		BlockEntity be = world.getBlockEntity(pos);
		List<ItemStack> drops = Block.getDrops(state, world, pos, be, player, lootTool);
		world.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		state.spawnAfterBreak(world, pos, lootTool, true);

		deliverDrops(world, player, pos, drops, autoCollect);
		if (applyOrePlus) {
			grantOrePlusBonus(world, player, pos, state, lootTool);
		}

		if (!liveTool.isEmpty() && liveTool.isDamageableItem()) {
			liveTool.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
		}
	}

	private static void grantOrePlusBonus(ServerLevel world, ServerPlayer player, BlockPos pos, BlockState state, ItemStack tool) {
		String oreKey = getOrePlusKey(state.getBlock());
		if (oreKey == null || !VoidStateManager.isOreBoosted(world.getServer(), oreKey)) {
			return;
		}
		if (hasPureSilkTouchWithoutFortune(world, tool)) {
			return;
		}
		Item bonusDrop = getOreRawDrop(oreKey);
		if (bonusDrop == null) {
			return;
		}
		int mult = VoidStateManager.get(world.getServer()).orePlusMultiplier;
		int extraCount = Math.max(1, mult - 1);
		if (oreKey.equals("redstone") || oreKey.equals("lapis") || oreKey.equals("copper")) {
			extraCount *= (2 + world.getRandom().nextInt(2));
		}
		ItemStack bonusStack = new ItemStack(bonusDrop, extraCount);
		PlayerProfile profile = VoidStateManager.getProfile(player);
		deliverDrops(world, player, pos, List.of(bonusStack), profile.veinAutoCollect);
	}

	/**
	 * Returns true ONLY if the tool has Silk Touch WITHOUT Fortune (an intentional Silk-Touch-only pickaxe).
	 * If a tool has BOTH Silk Touch and Fortune (from Bypass Conflicts God-Stack), Fortune takes priority!
	 */
	private static boolean hasPureSilkTouchWithoutFortune(ServerLevel world, ItemStack tool) {
		if (tool.isEmpty()) return false;
		var reg = world.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		Holder<Enchantment> silk = reg.get(Enchantments.SILK_TOUCH).orElse(null);
		Holder<Enchantment> fortune = reg.get(Enchantments.FORTUNE).orElse(null);
		boolean hasSilk = silk != null && EnchantmentHelper.getItemEnchantmentLevel(silk, tool) > 0;
		boolean hasFortune = fortune != null && EnchantmentHelper.getItemEnchantmentLevel(fortune, tool) > 0;
		return hasSilk && !hasFortune;
	}

	private static int getFortuneIfBothSilkAndFortune(ServerLevel world, ItemStack tool) {
		if (tool.isEmpty()) return 0;
		var reg = world.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		Holder<Enchantment> silk = reg.get(Enchantments.SILK_TOUCH).orElse(null);
		Holder<Enchantment> fortune = reg.get(Enchantments.FORTUNE).orElse(null);
		if (silk != null && fortune != null && EnchantmentHelper.getItemEnchantmentLevel(silk, tool) > 0) {
			return EnchantmentHelper.getItemEnchantmentLevel(fortune, tool);
		}
		return 0;
	}

	private static ItemStack buildEffectiveLootTool(ServerLevel world, ItemStack tool) {
		if (tool.isEmpty()) return tool;
		var reg = world.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		Holder<Enchantment> silk = reg.get(Enchantments.SILK_TOUCH).orElse(null);
		Holder<Enchantment> fortune = reg.get(Enchantments.FORTUNE).orElse(null);
		boolean hasSilk = silk != null && EnchantmentHelper.getItemEnchantmentLevel(silk, tool) > 0;
		boolean hasFortune = fortune != null && EnchantmentHelper.getItemEnchantmentLevel(fortune, tool) > 0;
		if (hasSilk && hasFortune) {
			ItemStack cleanCopy = tool.copy();
			EnchantmentHelper.updateEnchantments(cleanCopy, b -> b.set(silk, 0));
			return cleanCopy;
		}
		return tool;
	}

	private static boolean isDroppedOreBlockItem(ItemStack stack) {
		if (stack.isEmpty()) return false;
		if (stack.is(Items.IRON_ORE) || stack.is(Items.DEEPSLATE_IRON_ORE)
				|| stack.is(Items.GOLD_ORE) || stack.is(Items.DEEPSLATE_GOLD_ORE)
				|| stack.is(Items.COPPER_ORE) || stack.is(Items.DEEPSLATE_COPPER_ORE)
				|| stack.is(Items.COAL_ORE) || stack.is(Items.DEEPSLATE_COAL_ORE)
				|| stack.is(Items.DIAMOND_ORE) || stack.is(Items.DEEPSLATE_DIAMOND_ORE)
				|| stack.is(Items.EMERALD_ORE) || stack.is(Items.DEEPSLATE_EMERALD_ORE)
				|| stack.is(Items.LAPIS_ORE) || stack.is(Items.DEEPSLATE_LAPIS_ORE)
				|| stack.is(Items.REDSTONE_ORE) || stack.is(Items.DEEPSLATE_REDSTONE_ORE)
				|| stack.is(Items.NETHER_GOLD_ORE) || stack.is(Items.NETHER_QUARTZ_ORE)
				|| stack.is(Items.GILDED_BLACKSTONE)) {
			return true;
		}
		String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		return path.endsWith("_ore") || path.startsWith("ore_") || path.contains("_ore_");
	}

	private static void deliverDrops(ServerLevel world, ServerPlayer player, BlockPos pos, List<ItemStack> drops, boolean autoCollect) {
		if (drops == null || drops.isEmpty()) {
			return;
		}
		PlayerProfile profile = VoidStateManager.getProfile(player);
		boolean overflowToBp = autoCollect && profile.backpackAutoOverflow;
		for (ItemStack drop : drops) {
			if (drop.isEmpty()) continue;
			ItemStack unitStack = drop.copyWithCount(1);
			int remaining = drop.getCount();
			if (autoCollect) {
				remaining = VoidBackpackFeature.filterMiningDropCount(profile, player.getInventory(), unitStack, remaining);
				if (remaining <= 0) {
					continue;
				}
			}
			int maxSize = Math.max(1, unitStack.getMaxStackSize());
			while (remaining > 0) {
				int batch = Math.min(maxSize, remaining);
				ItemStack part = unitStack.copyWithCount(batch);
				if (autoCollect) {
					player.getInventory().add(part);
					if (!part.isEmpty() && overflowToBp) {
						VoidBackpackFeature.insertIntoBackpack(world.getServer(), player.getUUID(), part, 0);
					}
					if (!part.isEmpty()) {
						Block.popResource(world, player.blockPosition(), part);
					}
				} else {
					Block.popResource(world, pos, part);
				}
				remaining -= batch;
			}
		}
	}

	private static void enqueueNeighbors26(BlockPos center, Set<BlockPos> visited, Queue<BlockPos> queue) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = -1; dy <= 1; dy++) {
				for (int dz = -1; dz <= 1; dz++) {
					if (dx == 0 && dy == 0 && dz == 0) continue;
					BlockPos next = center.offset(dx, dy, dz);
					if (visited.add(next)) {
						queue.add(next);
					}
				}
			}
		}
	}

	private static boolean hasMatchingNaturalLeavesNearby(ServerLevel world, BlockPos origin, Block logBlock) {
		for (int dx = -4; dx <= 4; dx++) {
			for (int dy = 0; dy <= 16; dy++) {
				for (int dz = -4; dz <= 4; dz++) {
					BlockState s = world.getBlockState(origin.offset(dx, dy, dz));
					if (matchesTreeLeaf(logBlock, s)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	private static boolean matchesTreeLeaf(Block logBlock, BlockState leafState) {
		if (!isNaturalLeaf(leafState)) {
			return false;
		}
		Block leaf = leafState.getBlock();
		if (logBlock == Blocks.OAK_LOG || logBlock == Blocks.OAK_WOOD) {
			return leaf == Blocks.OAK_LEAVES || leaf == Blocks.AZALEA_LEAVES || leaf == Blocks.FLOWERING_AZALEA_LEAVES;
		}
		if (logBlock == Blocks.SPRUCE_LOG || logBlock == Blocks.SPRUCE_WOOD) {
			return leaf == Blocks.SPRUCE_LEAVES;
		}
		if (logBlock == Blocks.BIRCH_LOG || logBlock == Blocks.BIRCH_WOOD) {
			return leaf == Blocks.BIRCH_LEAVES;
		}
		if (logBlock == Blocks.JUNGLE_LOG || logBlock == Blocks.JUNGLE_WOOD) {
			return leaf == Blocks.JUNGLE_LEAVES;
		}
		if (logBlock == Blocks.ACACIA_LOG || logBlock == Blocks.ACACIA_WOOD) {
			return leaf == Blocks.ACACIA_LEAVES;
		}
		if (logBlock == Blocks.DARK_OAK_LOG || logBlock == Blocks.DARK_OAK_WOOD) {
			return leaf == Blocks.DARK_OAK_LEAVES;
		}
		if (logBlock == Blocks.MANGROVE_LOG || logBlock == Blocks.MANGROVE_WOOD || logBlock == Blocks.MANGROVE_ROOTS) {
			return leaf == Blocks.MANGROVE_LEAVES;
		}
		if (logBlock == Blocks.CHERRY_LOG || logBlock == Blocks.CHERRY_WOOD) {
			return leaf == Blocks.CHERRY_LEAVES;
		}
		if (logBlock == Blocks.CRIMSON_STEM || logBlock == Blocks.CRIMSON_HYPHAE) {
			return leaf == Blocks.NETHER_WART_BLOCK || leaf == Blocks.SHROOMLIGHT;
		}
		if (logBlock == Blocks.WARPED_STEM || logBlock == Blocks.WARPED_HYPHAE) {
			return leaf == Blocks.WARPED_WART_BLOCK || leaf == Blocks.SHROOMLIGHT;
		}

		Identifier logId = BuiltInRegistries.BLOCK.getKey(logBlock);
		Identifier leafId = BuiltInRegistries.BLOCK.getKey(leaf);
		if (!logId.getNamespace().equals(leafId.getNamespace())) {
			return false;
		}
		String species = logId.getPath()
				.replace("_log", "")
				.replace("_wood", "")
				.replace("_stem", "")
				.replace("_hyphae", "");
		return !species.isEmpty() && leafId.getPath().startsWith(species);
	}

	private static boolean isNaturalLeaf(BlockState state) {
		if (state.is(Blocks.NETHER_WART_BLOCK) || state.is(Blocks.WARPED_WART_BLOCK) || state.is(Blocks.SHROOMLIGHT)) {
			return true;
		}
		if (!state.is(BlockTags.LEAVES)) {
			return false;
		}
		if (state.hasProperty(LeavesBlock.PERSISTENT) && state.getValue(LeavesBlock.PERSISTENT)) {
			return false;
		}
		return true;
	}

	private static boolean isTreeLog(BlockState state) {
		return state.is(BlockTags.LOGS) || state.is(Blocks.MANGROVE_ROOTS);
	}

	private static boolean isValidOreTool(ItemStack tool, BlockState state) {
		if (tool.isEmpty()) return false;
		return tool.is(ItemTags.PICKAXES) || tool.isCorrectToolForDrops(state);
	}

	private static boolean isOreBlock(BlockState state) {
		if (state.is(BlockTags.COAL_ORES)
				|| state.is(BlockTags.IRON_ORES)
				|| state.is(BlockTags.GOLD_ORES)
				|| state.is(BlockTags.COPPER_ORES)
				|| state.is(BlockTags.DIAMOND_ORES)
				|| state.is(BlockTags.EMERALD_ORES)
				|| state.is(BlockTags.LAPIS_ORES)
				|| state.is(BlockTags.REDSTONE_ORES)
				|| state.is(C_ORES_TAG)
				|| state.is(FORGE_ORES_TAG)
				|| state.is(C_RAW_BLOCKS_TAG)) {
			return true;
		}
		Block b = state.getBlock();
		if (b instanceof DropExperienceBlock || b instanceof RedStoneOreBlock
				|| state.is(Blocks.ANCIENT_DEBRIS) || state.is(Blocks.GILDED_BLACKSTONE)
				|| state.is(Blocks.RAW_IRON_BLOCK) || state.is(Blocks.RAW_GOLD_BLOCK)
				|| state.is(Blocks.RAW_COPPER_BLOCK) || state.is(Blocks.AMETHYST_CLUSTER)
				|| state.is(Blocks.GLOWSTONE)) {
			return true;
		}
		Identifier id = BuiltInRegistries.BLOCK.getKey(b);
		String path = id.getPath();
		return path.endsWith("_ore")
				|| path.startsWith("ore_")
				|| path.contains("_ore_")
				|| (path.startsWith("raw_") && path.endsWith("_block"))
				|| path.endsWith("_debris");
	}

	private static String getOreFamily(Block block) {
		if (block == Blocks.RAW_IRON_BLOCK) return "minecraft:iron_ore";
		if (block == Blocks.RAW_COPPER_BLOCK) return "minecraft:copper_ore";
		if (block == Blocks.RAW_GOLD_BLOCK) return "minecraft:gold_ore";
		if (block == Blocks.GILDED_BLACKSTONE || block == Blocks.NETHER_GOLD_ORE) return "minecraft:gold_ore";
		Identifier id = BuiltInRegistries.BLOCK.getKey(block);
		String path = id.getPath();
		if (path.startsWith("raw_") && path.endsWith("_block")) {
			String metal = path.substring(4, path.length() - 6);
			return id.getNamespace() + ":" + metal + "_ore";
		}
		return id.getNamespace() + ":" + stripHostStoneAffixes(path);
	}

	private static String stripHostStoneAffixes(String rawPath) {
		String p = rawPath;
		String[] prefixes = {
				"deepslate_", "nether_", "netherrack_", "end_stone_", "end_",
				"stone_", "tuff_", "andesite_", "granite_", "diorite_",
				"blackstone_", "basalt_", "calcite_", "dripstone_", "moon_", "mars_", "venus_", "mercury_", "glacio_"
		};
		for (String pre : prefixes) {
			if (p.startsWith(pre) && p.length() > pre.length()) {
				p = p.substring(pre.length());
			}
		}
		String[] suffixes = {"_deepslate", "_netherrack", "_end_stone", "_stone"};
		for (String suf : suffixes) {
			if (p.endsWith(suf) && p.length() > suf.length()) {
				p = p.substring(0, p.length() - suf.length());
			}
		}
		return p;
	}

	private static String getOrePlusKey(Block block) {
		Identifier id = BuiltInRegistries.BLOCK.getKey(block);
		String p = id.getPath();
		if (p.contains("coal_ore")) return "coal";
		if (p.contains("copper_ore")) return "copper";
		if (p.contains("iron_ore")) return "iron";
		if (p.equals("nether_gold_ore") || p.equals("gilded_blackstone")) return "nether_gold";
		if (p.contains("gold_ore")) return "gold";
		if (p.contains("redstone_ore")) return "redstone";
		if (p.contains("lapis_ore")) return "lapis";
		if (p.contains("diamond_ore")) return "diamond";
		if (p.contains("emerald_ore")) return "emerald";
		if (p.contains("quartz_ore")) return "quartz";
		if (p.equals("ancient_debris")) return "ancient_debris";
		if (p.equals("amethyst_cluster")) return "amethyst";
		return null;
	}

	private static Item getOreRawDrop(String oreKey) {
		return switch (oreKey) {
			case "coal" -> Items.COAL;
			case "copper" -> Items.RAW_COPPER;
			case "iron" -> Items.RAW_IRON;
			case "gold" -> Items.RAW_GOLD;
			case "nether_gold" -> Items.GOLD_NUGGET;
			case "redstone" -> Items.REDSTONE;
			case "lapis" -> Items.LAPIS_LAZULI;
			case "diamond" -> Items.DIAMOND;
			case "emerald" -> Items.EMERALD;
			case "quartz" -> Items.QUARTZ;
			case "ancient_debris" -> Items.ANCIENT_DEBRIS;
			case "amethyst" -> Items.AMETHYST_SHARD;
			default -> null;
		};
	}
}
