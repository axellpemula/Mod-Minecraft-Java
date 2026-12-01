package com.axell.hardcoretools.feature;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.axell.hardcoretools.builder.HouseBuilderCatalog;
import com.axell.hardcoretools.builder.HouseBuilderCatalog.CustomBlueprintData;
import com.axell.hardcoretools.builder.HouseBuilderCatalog.StructureEntry;
import com.axell.hardcoretools.item.HardcoreItems;
import com.axell.hardcoretools.network.HardcoreNetworking;
import com.axell.hardcoretools.state.HardcoreStateManager;
import com.axell.hardcoretools.state.PlayerProfile;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.PlantBlock;
import net.minecraft.block.SnowBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

public final class HouseBuilderFeature {
	private static final int MAX_UNDO_HISTORY = 3;
	private static final int MAX_SCAN_AXIS = 64;
	private static final int MAX_FOUNDATION_DEPTH = 12;
	private static final int CONTAINER_PULL_RADIUS = 16;
	private static final int PLACE_FLAGS = Block.NOTIFY_LISTENERS | Block.FORCE_STATE | Block.SKIP_DROPS;

	public static final class PreviewSession {
		public RegistryKey<World> dimension;
		public BlockPos anchor;
		public int rotation;

		PreviewSession(RegistryKey<World> dimension, BlockPos anchor, int rotation) {
			this.dimension = dimension;
			this.anchor = anchor;
			this.rotation = HouseBuilderCatalog.normalizeRotation(rotation);
		}
	}

	public static final class ScanSession {
		public RegistryKey<World> dimension;
		public BlockPos pos1;
		public BlockPos pos2;
		public BlockPos entrance;
		public Direction entranceFacing = Direction.NORTH;

		ScanSession(RegistryKey<World> dimension) {
			this.dimension = dimension;
		}
	}

	private record CellOp(long posLong, int stateId) {
	}

	private record FoundationColumn(int wx, int minWy, int wz, int sampleStateId) {
	}

	private static final class UndoSnapshot {
		final RegistryKey<World> dimension;
		final String structureName;
		final LinkedHashMap<Long, BlockState> previousStates;
		final Map<Item, Integer> consumedItems;

		UndoSnapshot(
				RegistryKey<World> dimension,
				String structureName,
				LinkedHashMap<Long, BlockState> previousStates,
				Map<Item, Integer> consumedItems
		) {
			this.dimension = dimension;
			this.structureName = structureName;
			this.previousStates = previousStates;
			this.consumedItems = consumedItems;
		}
	}

	private static final class ActiveBuildJob {
		final UUID playerUuid;
		final ServerWorld world;
		final StructureEntry entry;
		final BlockPos origin;
		final int rotation;
		final boolean consumeInventory;
		final boolean autoFoundation;
		final boolean pullContainers;
		final boolean clearAir;
		final boolean spawnParticles;
		final int speed;

		final List<CellOp>[] solidLayers;
		final List<CellOp> deferredOps;
		final List<Long> connectPositions;
		final List<FoundationColumn> foundationColumns;

		final LinkedHashMap<Long, BlockState> recordedPrevious = new LinkedHashMap<>();
		final Map<Item, Integer> consumedItems = new LinkedHashMap<>();
		final Set<Long> paidLowerOrFootPositions = new HashSet<>();
		/** Per-tick cache of depleted items (item -> minimum count that failed this tick) to avoid O(cells * slots) rescans. */
		final Map<Item, Integer> exhaustedMinNeedThisTick = new HashMap<>();
		final BlockPos.Mutable mutablePos = new BlockPos.Mutable();

		List<VoidBackpackFeature.ContainerTarget> cachedContainers = null;
		boolean foundationBuilt = false;
		boolean usedBackpackItems = false;

		int currentLayer = 0;
		int cursorInLayer = 0;
		int tickWait = 0;
		int placedCount = 0;
		int foundationPlacedCount = 0;
		int skippedMissingCount = 0;
		int lastSyncedLayer = -1;
		long lastSyncTick = -99L;

		@SuppressWarnings("unchecked")
		ActiveBuildJob(
				UUID playerUuid,
				ServerWorld world,
				StructureEntry entry,
				BlockPos origin,
				int rotation,
				boolean consumeInventory,
				boolean autoFoundation,
				boolean pullContainers,
				boolean clearAir,
				boolean spawnParticles,
				int speed
		) {
			this.playerUuid = playerUuid;
			this.world = world;
			this.entry = entry;
			this.origin = origin;
			this.rotation = HouseBuilderCatalog.normalizeRotation(rotation);
			this.consumeInventory = consumeInventory;
			this.autoFoundation = autoFoundation;
			this.pullContainers = pullContainers;
			this.clearAir = clearAir;
			this.spawnParticles = spawnParticles;
			this.speed = Math.max(1, Math.min(6, speed));

			int sy = Math.max(1, entry.sizeY);
			this.solidLayers = new List[sy];
			for (int y = 0; y < sy; y++) {
				this.solidLayers[y] = new ArrayList<>();
			}
			this.deferredOps = new ArrayList<>();
			this.connectPositions = new ArrayList<>();
			this.foundationColumns = new ArrayList<>();
			compileOperations();
		}

		private void compileOperations() {
			int sx = entry.sizeX;
			int sy = entry.sizeY;
			int sz = entry.sizeZ;
			BlockPos minWorld = HouseBuilderCatalog.computeWorldMinCorner(entry, origin, rotation);
			int baseWx = minWorld.getX();
			int baseWy = minWorld.getY();
			int baseWz = minWorld.getZ();

			// Track lowest solid block per (wx, wz) column for Auto-Foundation
			Map<Long, FoundationColumn> columnMinY = new HashMap<>();

			int n = entry.cuboidCount();
			for (int i = 0; i < n; i++) {
				int sid = entry.stateIdAt(i);
				if (sid == 0 && !clearAir) {
					continue;
				}
				int lx0 = entry.x0(i);
				int ly0 = entry.y0(i);
				int lz0 = entry.z0(i);
				int lx1 = entry.x1(i);
				int ly1 = entry.y1(i);
				int lz1 = entry.z1(i);

				int rx0 = HouseBuilderCatalog.rotateLocalX(lx0, lz0, rotation, sx, sz);
				int rz0 = HouseBuilderCatalog.rotateLocalZ(lx0, lz0, rotation, sx, sz);
				int rx1 = HouseBuilderCatalog.rotateLocalX(lx1, lz1, rotation, sx, sz);
				int rz1 = HouseBuilderCatalog.rotateLocalZ(lx1, lz1, rotation, sx, sz);

				int wxMin = baseWx + Math.min(rx0, rx1);
				int wxMax = baseWx + Math.max(rx0, rx1);
				int wzMin = baseWz + Math.min(rz0, rz1);
				int wzMax = baseWz + Math.max(rz0, rz1);

				boolean deferred = HouseBuilderCatalog.isDeferredState(sid);
				boolean needsConn = HouseBuilderCatalog.needsNeighborConnect(sid);

				for (int ly = ly0; ly <= ly1 && ly < sy; ly++) {
					int wy = baseWy + ly;
					List<CellOp> targetLayer = solidLayers[ly];
					for (int wz = wzMin; wz <= wzMax; wz++) {
						for (int wx = wxMin; wx <= wxMax; wx++) {
							long pLong = BlockPos.asLong(wx, wy, wz);
							CellOp op = new CellOp(pLong, sid);
							if (deferred) {
								deferredOps.add(op);
							} else {
								targetLayer.add(op);
								if (sid > 0 && ly <= 2) {
									long colKey = (((long) wx) << 32) ^ (wz & 0xFFFFFFFFL);
									FoundationColumn prevCol = columnMinY.get(colKey);
									if (prevCol == null || wy < prevCol.minWy) {
										columnMinY.put(colKey, new FoundationColumn(wx, wy, wz, sid));
									}
								}
							}
							if (needsConn) {
								connectPositions.add(pLong);
							}
						}
					}
				}
			}

			if (autoFoundation && !columnMinY.isEmpty()) {
				foundationColumns.addAll(columnMinY.values());
			}

			// Ensure LOWER halves & FOOT beds always execute before UPPER halves & HEAD beds!
			deferredOps.sort(Comparator.comparingInt(op -> {
				BlockState st = HouseBuilderCatalog.getRotatedState(op.stateId(), rotation);
				if (st.contains(Properties.DOUBLE_BLOCK_HALF)
						&& st.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
					return 1;
				}
				if (st.contains(Properties.BED_PART)
						&& st.get(Properties.BED_PART) == BedPart.HEAD) {
					return 1;
				}
				return BlockPos.unpackLongY(op.posLong()) < -1000 ? -1 : 0;
			}));
		}
	}

	private static final Map<UUID, PreviewSession> PREVIEWS = new HashMap<>();
	private static final Map<UUID, ScanSession> SCANS = new HashMap<>();
	private static final Map<UUID, ActiveBuildJob> ACTIVE_JOBS = new HashMap<>();
	private static final Map<UUID, Deque<UndoSnapshot>> UNDO_STACKS = new HashMap<>();

	private HouseBuilderFeature() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(HouseBuilderFeature::onServerTick);

		// Blueprint Scanner Left-Click Block -> Set Pos 1 cleanly without breaking blocks!
		AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
			ItemStack held = player.getStackInHand(hand);
			if (!held.isOf(HardcoreItems.BLUEPRINT_SCANNER)) {
				return ActionResult.PASS;
			}
			if (world.isClient()) {
				return ActionResult.SUCCESS;
			}
			if (player instanceof ServerPlayerEntity serverPlayer) {
				if (!HardcoreStateManager.canUseTools(serverPlayer)) {
					HardcoreNetworking.sendSyncState(serverPlayer, "Permission denied on this server.", false);
					return ActionResult.FAIL;
				}
				setScanPos1(serverPlayer, pos);
			}
			return ActionResult.SUCCESS;
		});
	}

	public static void onPlayerDisconnect(UUID uuid) {
		PREVIEWS.remove(uuid);
		SCANS.remove(uuid);
	}

	public static void clearAll() {
		PREVIEWS.clear();
		SCANS.clear();
		ACTIVE_JOBS.clear();
		UNDO_STACKS.clear();
	}

	public static PreviewSession getPreview(UUID uuid) {
		return PREVIEWS.get(uuid);
	}

	private static ScanSession getOrCreateScan(ServerPlayerEntity player) {
		RegistryKey<World> dim = player.getEntityWorld().getRegistryKey();
		ScanSession cur = SCANS.get(player.getUuid());
		if (cur == null || !cur.dimension.equals(dim)) {
			cur = new ScanSession(dim);
			SCANS.put(player.getUuid(), cur);
		}
		return cur;
	}

	public static void setScanPos1(ServerPlayerEntity player, BlockPos pos) {
		ScanSession sc = getOrCreateScan(player);
		sc.pos1 = pos.toImmutable();
		if (sc.entranceFacing == null) {
			sc.entranceFacing = player.getHorizontalFacing();
		}
		player.getEntityWorld().playSound(null, player.getBlockPos(),
				SoundEvents.BLOCK_AMETHYST_BLOCK_STEP, SoundCategory.PLAYERS, 0.9F, 1.35F);
		String vol = formatScanDims(sc);
		player.sendMessage(
				Text.literal("✦ Pos 1: ").formatted(Formatting.AQUA)
						.append(Text.literal(pos.getX() + ", " + pos.getY() + ", " + pos.getZ()).formatted(Formatting.WHITE))
						.append(Text.literal(vol.isEmpty() ? "" : (" · " + vol)).formatted(Formatting.GRAY)),
				true
		);
		HardcoreNetworking.sendLightSyncState(player, "", true);
	}

	public static void setScanPos2(ServerPlayerEntity player, BlockPos pos) {
		ScanSession sc = getOrCreateScan(player);
		sc.pos2 = pos.toImmutable();
		sc.entranceFacing = player.getHorizontalFacing();
		player.getEntityWorld().playSound(null, player.getBlockPos(),
				SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.9F, 1.25F);
		String vol = formatScanDims(sc);
		player.sendMessage(
				Text.literal("✦ Pos 2: ").formatted(Formatting.LIGHT_PURPLE)
						.append(Text.literal(pos.getX() + ", " + pos.getY() + ", " + pos.getZ()).formatted(Formatting.WHITE))
						.append(Text.literal(vol.isEmpty() ? "" : (" · " + vol)).formatted(Formatting.GOLD)),
				true
		);
		HardcoreNetworking.sendLightSyncState(player, "", true);
	}

	public static void setScanEntrance(ServerPlayerEntity player, BlockPos pos, Direction facing) {
		ScanSession sc = getOrCreateScan(player);
		sc.entrance = pos.toImmutable();
		sc.entranceFacing = (facing == null || facing.getAxis().isVertical()) ? Direction.NORTH : facing;
		player.getEntityWorld().playSound(null, player.getBlockPos(),
				SoundEvents.BLOCK_AMETHYST_CLUSTER_PLACE, SoundCategory.PLAYERS, 0.9F, 1.3F);
		player.sendMessage(
				Text.literal("✦ Entrance: ").formatted(Formatting.GOLD)
						.append(Text.literal(pos.getX() + ", " + pos.getY() + ", " + pos.getZ()
								+ " (" + sc.entranceFacing.asString().toUpperCase(Locale.ROOT) + ")").formatted(Formatting.WHITE)),
				true
		);
		HardcoreNetworking.sendLightSyncState(player, "", true);
	}

	private static String formatScanDims(ScanSession sc) {
		if (sc == null || sc.pos1 == null || sc.pos2 == null) return "";
		int sx = Math.abs(sc.pos2.getX() - sc.pos1.getX()) + 1;
		int sy = Math.abs(sc.pos2.getY() - sc.pos1.getY()) + 1;
		int sz = Math.abs(sc.pos2.getZ() - sc.pos1.getZ()) + 1;
		return sx + "x" + sy + "x" + sz;
	}

	public static void ensurePreviewIfUnset(ServerPlayerEntity player, BlockPos anchor, Direction facing) {
		PreviewSession cur = PREVIEWS.get(player.getUuid());
		if (cur == null || !cur.dimension.equals(player.getEntityWorld().getRegistryKey())) {
			PlayerProfile profile = HardcoreStateManager.getProfile(player);
			int rot = HouseBuilderCatalog.defaultRotationForFacing(facing);
			profile.builderRotation = rot;
			PREVIEWS.put(player.getUuid(), new PreviewSession(player.getEntityWorld().getRegistryKey(), anchor.toImmutable(), rot));
			HardcoreStateManager.save(player.getEntityWorld().getServer());
		}
	}

	public static void anchorPreview(ServerPlayerEntity player, BlockPos anchor, Direction facing) {
		PlayerProfile profile = HardcoreStateManager.getProfile(player);
		int rot = HouseBuilderCatalog.defaultRotationForFacing(facing);
		profile.builderRotation = rot;
		PREVIEWS.put(player.getUuid(), new PreviewSession(
				player.getEntityWorld().getRegistryKey(),
				anchor.toImmutable(),
				rot
		));
		HardcoreStateManager.save(player.getEntityWorld().getServer());

		StructureEntry entry = HouseBuilderCatalog.getById(profile.builderStructureId);
		String sName = entry != null ? entry.nameEn : profile.builderStructureId;
		int rx = entry != null ? HouseBuilderCatalog.rotatedSizeX(entry, rot) : 0;
		int ry = entry != null ? entry.sizeY : 0;
		int rz = entry != null ? HouseBuilderCatalog.rotatedSizeZ(entry, rot) : 0;

		player.getEntityWorld().playSound(
				null, player.getBlockPos(),
				SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.85F, 1.25F
		);
		player.sendMessage(
				Text.literal("✦ Preview: ").formatted(Formatting.AQUA)
						.append(Text.literal(sName).formatted(Formatting.WHITE))
						.append(Text.literal(" · " + rx + "x" + ry + "x" + rz + " · " + rot + "°").formatted(Formatting.GRAY)),
				true
		);
		HardcoreNetworking.sendLightSyncState(player, "", true);
	}

	public static String handleAction(ServerPlayerEntity player, PlayerProfile profile, String action, JsonObject obj) {
		MinecraftServer server = player.getEntityWorld().getServer();
		return switch (action) {
			case "builder_open_screen" -> {
				HardcoreNetworking.sendOpenBuilderScreen(player);
				yield "";
			}
			case "scanner_open_screen" -> {
				HardcoreNetworking.sendOpenScannerScreen(player);
				yield "";
			}
			case "builder_claim_wand" -> claimBuilderWand(player);
			case "builder_claim_scanner" -> claimBlueprintScanner(player);
			case "builder_select_structure" -> {
				String id = getStr(obj, "id", profile.builderStructureId);
				StructureEntry entry = HouseBuilderCatalog.getById(id);
				if (entry != null) {
					profile.builderStructureId = entry.id;
					HardcoreStateManager.save(server);
					yield "Selected Blueprint: " + entry.nameEn;
				}
				yield "Unknown blueprint";
			}
			case "builder_toggle_source" -> {
				profile.builderConsumeInventory = !profile.builderConsumeInventory;
				HardcoreStateManager.save(server);
				yield profile.builderConsumeInventory ? "Mode: Bag Blocks" : "Mode: Free Blocks";
			}
			case "builder_set_source" -> {
				profile.builderConsumeInventory = getBool(obj, "inventory", false);
				HardcoreStateManager.save(server);
				yield profile.builderConsumeInventory ? "Mode: Bag Blocks" : "Mode: Free Blocks";
			}
			case "builder_toggle_foundation" -> {
				profile.builderAutoFoundation = !profile.builderAutoFoundation;
				HardcoreStateManager.save(server);
				yield "Foundation: " + (profile.builderAutoFoundation ? "ON" : "OFF");
			}
			case "builder_toggle_pull_containers" -> {
				profile.builderPullContainers = !profile.builderPullContainers;
				HardcoreStateManager.save(server);
				yield "BP+Chests Pull: " + (profile.builderPullContainers ? "ON" : "OFF");
			}
			case "builder_set_speed" -> {
				profile.builderSpeed = Math.max(1, Math.min(6, getInt(obj, "value", profile.builderSpeed)));
				HardcoreStateManager.save(server);
				String label = profile.builderSpeed >= 6 ? "Instant" : ("x" + profile.builderSpeed);
				yield "Speed: " + label;
			}
			case "builder_toggle_particles" -> {
				profile.builderParticles = !profile.builderParticles;
				HardcoreStateManager.save(server);
				yield "Particles: " + (profile.builderParticles ? "ON" : "OFF");
			}
			case "builder_toggle_clear_air" -> {
				profile.builderClearAir = !profile.builderClearAir;
				HardcoreStateManager.save(server);
				yield "Clear Air: " + (profile.builderClearAir ? "ON" : "OFF");
			}
			case "builder_snap_here" -> {
				Direction facing = player.getHorizontalFacing();
				BlockPos front = player.getBlockPos().offset(facing, 3);
				int rot = HouseBuilderCatalog.defaultRotationForFacing(facing);
				profile.builderRotation = rot;
				PREVIEWS.put(player.getUuid(), new PreviewSession(
						player.getEntityWorld().getRegistryKey(),
						front.toImmutable(),
						rot
				));
				HardcoreStateManager.save(server);
				player.getEntityWorld().playSound(null, player.getBlockPos(),
						SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.85F, 1.2F);
				yield "Preview: " + front.getX() + ", " + front.getY() + ", " + front.getZ();
			}
			case "builder_rotate" -> {
				int step = getInt(obj, "delta", 90);
				int nextRot = HouseBuilderCatalog.normalizeRotation(profile.builderRotation + step);
				profile.builderRotation = nextRot;
				PreviewSession ps = PREVIEWS.get(player.getUuid());
				if (ps != null) {
					ps.rotation = nextRot;
				}
				HardcoreStateManager.save(server);
				yield "Rotation: " + nextRot + "°";
			}
			case "builder_nudge" -> {
				int dx = Math.max(-16, Math.min(16, getInt(obj, "dx", 0)));
				int dy = Math.max(-16, Math.min(16, getInt(obj, "dy", 0)));
				int dz = Math.max(-16, Math.min(16, getInt(obj, "dz", 0)));
				PreviewSession ps = PREVIEWS.get(player.getUuid());
				if (ps == null || !ps.dimension.equals(player.getEntityWorld().getRegistryKey())) {
					Direction facing = player.getHorizontalFacing();
					BlockPos front = player.getBlockPos().offset(facing, 3).add(dx, dy, dz);
					ps = new PreviewSession(player.getEntityWorld().getRegistryKey(), front, profile.builderRotation);
					PREVIEWS.put(player.getUuid(), ps);
				} else {
					ps.anchor = ps.anchor.add(dx, dy, dz);
				}
				yield "Anchor: " + ps.anchor.getX() + ", " + ps.anchor.getY() + ", " + ps.anchor.getZ();
			}
			case "builder_clear_preview" -> {
				PREVIEWS.remove(player.getUuid());
				yield "Preview cleared";
			}
			case "builder_confirm_build" -> startBuild(player, profile);
			case "builder_cancel_build" -> cancelActiveBuild(player);
			case "builder_undo" -> undoLastBuild(player);

			// Blueprint Scanner Actions
			case "scanner_set_pos1_here" -> {
				setScanPos1(player, player.getBlockPos());
				yield "Pos 1 set";
			}
			case "scanner_set_pos2_here" -> {
				setScanPos2(player, player.getBlockPos());
				yield "Pos 2 set";
			}
			case "scanner_set_entrance_here" -> {
				setScanEntrance(player, player.getBlockPos(), player.getHorizontalFacing());
				yield "Entrance set";
			}
			case "scanner_clear" -> {
				SCANS.remove(player.getUuid());
				yield "Selection cleared";
			}
			case "scanner_save_blueprint" -> saveScannedBlueprint(player, profile, getStr(obj, "name", ""));
			case "scanner_delete_blueprint" -> deleteCustomBlueprint(player, profile, getStr(obj, "id", ""));
			default -> "";
		};
	}

	public static String claimBuilderWand(ServerPlayerEntity player) {
		PlayerInventory inv = player.getInventory();
		for (int i = 0; i <= PlayerInventory.OFF_HAND_SLOT; i++) {
			if (inv.getStack(i).isOf(HardcoreItems.BUILDER_WAND)) {
				player.getEntityWorld().playSound(null, player.getBlockPos(),
						SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.7F, 1.2F);
				return "Builder Wand ready";
			}
		}
		ItemStack wand = new ItemStack(HardcoreItems.BUILDER_WAND);
		if (!inv.insertStack(wand)) {
			player.dropItem(wand, false);
		}
		player.getEntityWorld().playSound(null, player.getBlockPos(),
				SoundEvents.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.PLAYERS, 0.9F, 1.25F);
		return "Added Builder Wand";
	}

	public static String claimBlueprintScanner(ServerPlayerEntity player) {
		PlayerInventory inv = player.getInventory();
		for (int i = 0; i <= PlayerInventory.OFF_HAND_SLOT; i++) {
			if (inv.getStack(i).isOf(HardcoreItems.BLUEPRINT_SCANNER)) {
				player.getEntityWorld().playSound(null, player.getBlockPos(),
						SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.7F, 1.2F);
				return "Scanner ready";
			}
		}
		ItemStack scanner = new ItemStack(HardcoreItems.BLUEPRINT_SCANNER);
		if (!inv.insertStack(scanner)) {
			player.dropItem(scanner, false);
		}
		player.getEntityWorld().playSound(null, player.getBlockPos(),
				SoundEvents.BLOCK_AMETHYST_CLUSTER_PLACE, SoundCategory.PLAYERS, 0.9F, 1.28F);
		return "Added Blueprint Scanner";
	}

	public static boolean hasBuilderWand(ServerPlayerEntity player) {
		PlayerInventory inv = player.getInventory();
		for (int i = 0; i <= PlayerInventory.OFF_HAND_SLOT; i++) {
			if (inv.getStack(i).isOf(HardcoreItems.BUILDER_WAND)) {
				return true;
			}
		}
		return false;
	}

	public static boolean hasBlueprintScanner(ServerPlayerEntity player) {
		PlayerInventory inv = player.getInventory();
		for (int i = 0; i <= PlayerInventory.OFF_HAND_SLOT; i++) {
			if (inv.getStack(i).isOf(HardcoreItems.BLUEPRINT_SCANNER)) {
				return true;
			}
		}
		return false;
	}

	// ==================== CUSTOM BLUEPRINT SCANNING & COMPRESSION ====================

	private static String saveScannedBlueprint(ServerPlayerEntity player, PlayerProfile profile, String rawName) {
		ServerWorld world = player.getEntityWorld();
		ScanSession sc = SCANS.get(player.getUuid());
		if (sc == null || sc.pos1 == null || sc.pos2 == null || !sc.dimension.equals(world.getRegistryKey())) {
			return "Need Pos 1 & Pos 2 first";
		}

		int minX = Math.min(sc.pos1.getX(), sc.pos2.getX());
		int minY = Math.min(sc.pos1.getY(), sc.pos2.getY());
		int minZ = Math.min(sc.pos1.getZ(), sc.pos2.getZ());
		int maxX = Math.max(sc.pos1.getX(), sc.pos2.getX());
		int maxY = Math.max(sc.pos1.getY(), sc.pos2.getY());
		int maxZ = Math.max(sc.pos1.getZ(), sc.pos2.getZ());

		int rawW = maxX - minX + 1;
		int rawH = maxY - minY + 1;
		int rawD = maxZ - minZ + 1;

		if (rawW > MAX_SCAN_AXIS || rawH > MAX_SCAN_AXIS || rawD > MAX_SCAN_AXIS) {
			return "Need selection within " + MAX_SCAN_AXIS + "x" + MAX_SCAN_AXIS + "x" + MAX_SCAN_AXIS
					+ " (current: " + rawW + "x" + rawH + "x" + rawD + ")";
		}

		String cleanName = rawName == null ? "" : rawName.trim();
		if (cleanName.isEmpty()) {
			cleanName = "Custom Build " + (HouseBuilderCatalog.customCount() + 1);
		}
		if (cleanName.length() > 42) {
			cleanName = cleanName.substring(0, 42).trim();
		}

		Direction facing = (sc.entranceFacing != null && sc.entranceFacing.getAxis().isHorizontal())
				? sc.entranceFacing : player.getHorizontalFacing();
		// Normalize facing so canonical stored orientation matches 0° (NORTH-extending from South edge)
		int invRot = switch (facing) {
			case WEST -> 270;
			case SOUTH -> 180;
			case EAST -> 90;
			default -> 0;
		};
		BlockRotation stateRot = switch (invRot) {
			case 90 -> BlockRotation.COUNTERCLOCKWISE_90;
			case 180 -> BlockRotation.CLOCKWISE_180;
			case 270 -> BlockRotation.CLOCKWISE_90;
			default -> BlockRotation.NONE;
		};

		int canSx = (invRot == 90 || invRot == 270) ? rawD : rawW;
		int canSy = rawH;
		int canSz = (invRot == 90 || invRot == 270) ? rawW : rawD;

		// Determine entrance marker in canonical local coordinates
		int rawMx, rawMy, rawMz;
		if (sc.entrance != null) {
			rawMx = Math.max(0, Math.min(rawW - 1, sc.entrance.getX() - minX));
			rawMy = Math.max(0, Math.min(rawH - 1, sc.entrance.getY() - minY));
			rawMz = Math.max(0, Math.min(rawD - 1, sc.entrance.getZ() - minZ));
		} else {
			// Default entrance at front edge facing the player, y = 0
			rawMy = 0;
			switch (facing) {
				case SOUTH -> { rawMx = rawW / 2; rawMz = 0; }
				case WEST -> { rawMx = rawW - 1; rawMz = rawD / 2; }
				case EAST -> { rawMx = 0; rawMz = rawD / 2; }
				default -> { rawMx = rawW / 2; rawMz = rawD - 1; }
			}
		}
		int canMx = HouseBuilderCatalog.rotateLocalX(rawMx, rawMz, invRot, rawW, rawD);
		int canMz = HouseBuilderCatalog.rotateLocalZ(rawMx, rawMz, invRot, rawW, rawD);

		List<String> localPalette = new ArrayList<>();
		Map<String, Integer> localMap = new HashMap<>();
		localPalette.add("air");
		localMap.put("air", 0);

		int vol = canSx * canSy * canSz;
		int[] grid = new int[vol];
		int solidCount = 0;
		BlockPos.Mutable mpos = new BlockPos.Mutable();

		for (int ry = 0; ry < rawH; ry++) {
			for (int rz = 0; rz < rawD; rz++) {
				for (int rx = 0; rx < rawW; rx++) {
					mpos.set(minX + rx, minY + ry, minZ + rz);
					BlockState st = world.getBlockState(mpos);
					if (st.isAir() || st.isOf(Blocks.BARRIER) || st.isOf(Blocks.STRUCTURE_VOID)) {
						continue;
					}
					BlockState normSt = (stateRot == BlockRotation.NONE) ? st : st.rotate(stateRot);
					String spec = HouseBuilderCatalog.formatBlockStateSpec(normSt);
					if ("air".equals(spec)) continue;

					Integer pid = localMap.get(spec);
					if (pid == null) {
						pid = localPalette.size();
						localPalette.add(spec);
						localMap.put(spec, pid);
					}
					int cx = HouseBuilderCatalog.rotateLocalX(rx, rz, invRot, rawW, rawD);
					int cz = HouseBuilderCatalog.rotateLocalZ(rx, rz, invRot, rawW, rawD);
					grid[(ry * canSz + cz) * canSx + cx] = pid;
					solidCount++;
				}
			}
		}

		if (solidCount <= 0) {
			return "No solid blocks found inside selection!";
		}

		// Greedy 3D Cuboid RLE Compression (merges both solid blocks and interior air cleanly)
		boolean[] used = new boolean[vol];
		List<Integer> flatCuboids = new ArrayList<>();
		for (int y = 0; y < canSy; y++) {
			for (int z = 0; z < canSz; z++) {
				for (int x = 0; x < canSx; x++) {
					int baseIdx = (y * canSz + z) * canSx + x;
					if (used[baseIdx]) continue;
					int pid = grid[baseIdx];

					int x1 = x;
					while (x1 + 1 < canSx) {
						int idx = (y * canSz + z) * canSx + (x1 + 1);
						if (used[idx] || grid[idx] != pid) break;
						x1++;
					}

					int z1 = z;
					outerZ:
					while (z1 + 1 < canSz) {
						for (int tx = x; tx <= x1; tx++) {
							int idx = (y * canSz + (z1 + 1)) * canSx + tx;
							if (used[idx] || grid[idx] != pid) break outerZ;
						}
						z1++;
					}

					int y1 = y;
					outerY:
					while (y1 + 1 < canSy) {
						for (int tz = z; tz <= z1; tz++) {
							for (int tx = x; tx <= x1; tx++) {
								int idx = ((y1 + 1) * canSz + tz) * canSx + tx;
								if (used[idx] || grid[idx] != pid) break outerY;
							}
						}
						y1++;
					}

					for (int ty = y; ty <= y1; ty++) {
						for (int tz = z; tz <= z1; tz++) {
							for (int tx = x; tx <= x1; tx++) {
								used[(ty * canSz + tz) * canSx + tx] = true;
							}
						}
					}

					flatCuboids.add(pid);
					flatCuboids.add(x);
					flatCuboids.add(y);
					flatCuboids.add(z);
					flatCuboids.add(x1);
					flatCuboids.add(y1);
					flatCuboids.add(z1);
				}
			}
		}

		String slug = cleanName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
		if (slug.isEmpty()) slug = "structure";
		if (slug.length() > 24) slug = slug.substring(0, 24);
		String customId = "custom_" + slug + "_" + Long.toHexString(System.currentTimeMillis() & 0xFFFFFL);

		int[] cuboidArr = new int[flatCuboids.size()];
		for (int i = 0; i < flatCuboids.size(); i++) {
			cuboidArr[i] = flatCuboids.get(i);
		}

		CustomBlueprintData data = new CustomBlueprintData();
		data.id = customId;
		data.name = cleanName;
		data.sizeX = canSx;
		data.sizeY = canSy;
		data.sizeZ = canSz;
		data.markerX = canMx;
		data.markerY = rawMy;
		data.markerZ = canMz;
		data.solidBlockCount = solidCount;
		data.palette = localPalette;
		data.cuboids = cuboidArr;

		StructureEntry saved = HouseBuilderCatalog.saveCustomBlueprintToDisk(data);
		if (saved == null) {
			return "Need valid blueprint dimensions to save.";
		}

		MinecraftServer server = world.getServer();
		profile.builderStructureId = saved.id;
		HardcoreStateManager.save(server);
		HardcoreNetworking.broadcastCustomBlueprints(server);

		world.playSound(null, player.getBlockPos(),
				SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.7F, 1.3F);
		return "Saved: " + saved.nameEn + " (" + canSx + "x" + canSy + "x" + canSz + ")";
	}

	private static String deleteCustomBlueprint(ServerPlayerEntity player, PlayerProfile profile, String id) {
		if (id == null || id.isBlank() || !id.startsWith("custom_")) {
			return "Only custom blueprints can be deleted";
		}
		StructureEntry old = HouseBuilderCatalog.getById(id);
		String name = old != null ? old.nameEn : id;
		if (!HouseBuilderCatalog.deleteCustomBlueprintFromDisk(id)) {
			return "No blueprint found";
		}
		MinecraftServer server = player.getEntityWorld().getServer();
		if (id.equals(profile.builderStructureId)) {
			profile.builderStructureId = "house_1";
			HardcoreStateManager.save(server);
		}
		HardcoreNetworking.broadcastCustomBlueprints(server);
		return "Deleted: " + name;
	}

	// ==================== CONSTRUCTION, AUTO-FOUNDATION & CONTAINER PULL ====================

	private static String startBuild(ServerPlayerEntity player, PlayerProfile profile) {
		if (ACTIVE_JOBS.containsKey(player.getUuid())) {
			return "Construction is already in progress!";
		}
		StructureEntry entry = HouseBuilderCatalog.getById(profile.builderStructureId);
		if (entry == null) {
			return "No valid blueprint selected.";
		}

		ServerWorld world = player.getEntityWorld();
		PreviewSession ps = PREVIEWS.get(player.getUuid());
		BlockPos origin;
		int rot;
		if (ps != null && ps.dimension.equals(world.getRegistryKey())) {
			origin = ps.anchor;
			rot = ps.rotation;
		} else {
			Direction facing = player.getHorizontalFacing();
			origin = player.getBlockPos().offset(facing, 3);
			rot = HouseBuilderCatalog.defaultRotationForFacing(facing);
			profile.builderRotation = rot;
			PREVIEWS.put(player.getUuid(), new PreviewSession(world.getRegistryKey(), origin, rot));
		}

		boolean useInv = profile.builderConsumeInventory && !player.isCreative();
		ActiveBuildJob job = new ActiveBuildJob(
				player.getUuid(),
				world,
				entry,
				origin,
				rot,
				useInv,
				profile.builderAutoFoundation,
				profile.builderPullContainers,
				profile.builderClearAir,
				profile.builderParticles,
				profile.builderSpeed
		);

		if (profile.builderSpeed >= 6) {
			// Instant build!
			executeFoundationPass(job, player);
			for (int y = 0; y < job.solidLayers.length; y++) {
				List<CellOp> ops = job.solidLayers[y];
				for (CellOp op : ops) {
					executeCellOp(job, player, op);
				}
			}
			finalizeBuildJob(job, player);
			if (job.placedCount == 0 && job.skippedMissingCount > 0) {
				return "Need blocks in Bag/BP or use Free Mode";
			}
			if (job.skippedMissingCount > 0) {
				return "Built " + job.placedCount + " blocks (" + job.skippedMissingCount + " missing)";
			}
			return "Built " + entry.nameEn;
		}

		ACTIVE_JOBS.put(player.getUuid(), job);
		world.playSound(null, origin, SoundEvents.BLOCK_ANVIL_USE, SoundCategory.BLOCKS, 0.65F, 1.35F);
		return "Building " + entry.nameEn + "...";
	}

	private static String cancelActiveBuild(ServerPlayerEntity player) {
		ActiveBuildJob removed = ACTIVE_JOBS.remove(player.getUuid());
		if (removed == null) {
			return "No active build";
		}
		if (removed.usedBackpackItems) {
			HardcoreNetworking.sendVoidBackpackSync(player, false, "", true);
		}
		if (!removed.recordedPrevious.isEmpty()) {
			pushUndoSnapshot(player.getUuid(), new UndoSnapshot(
					removed.world.getRegistryKey(),
					removed.entry.nameEn + " (Partial)",
					removed.recordedPrevious,
					removed.consumedItems
			));
		}
		return "Build stopped";
	}

	private static void onServerTick(MinecraftServer server) {
		if (ACTIVE_JOBS.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, ActiveBuildJob>> it = ACTIVE_JOBS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, ActiveBuildJob> mapEntry = it.next();
			ActiveBuildJob job = mapEntry.getValue();
			ServerPlayerEntity player = server.getPlayerManager().getPlayer(job.playerUuid);
			if (player == null && job.consumeInventory) {
				continue;
			}

			if (job.tickWait > 0) {
				job.tickWait--;
				continue;
			}

			job.exhaustedMinNeedThisTick.clear();

			if (!job.foundationBuilt) {
				executeFoundationPass(job, player);
			}

			int blockBudget = switch (job.speed) {
				case 1 -> 180;
				case 2 -> 360;
				case 3 -> 650;
				case 4 -> 1100;
				default -> 1800;
			};
			int layerDelayTicks = switch (job.speed) {
				case 1 -> 2;
				case 2 -> 1;
				default -> 0;
			};

			int processedThisTick = 0;
			boolean finishedLayer = false;
			while (job.currentLayer < job.solidLayers.length && processedThisTick < blockBudget) {
				List<CellOp> layerOps = job.solidLayers[job.currentLayer];
				while (job.cursorInLayer < layerOps.size() && processedThisTick < blockBudget) {
					CellOp op = layerOps.get(job.cursorInLayer++);
					executeCellOp(job, player, op);
					processedThisTick++;
				}
				if (job.cursorInLayer >= layerOps.size()) {
					spawnLayerEffects(job, job.currentLayer);
					job.currentLayer++;
					job.cursorInLayer = 0;
					finishedLayer = true;
					if (layerDelayTicks > 0) {
						job.tickWait = layerDelayTicks;
						break;
					}
				}
			}

			if (job.currentLayer >= job.solidLayers.length) {
				it.remove();
				finalizeBuildJob(job, player);
				if (player != null) {
					String msg = job.skippedMissingCount > 0
							? ("✦ Built " + job.entry.nameEn + ": " + job.placedCount + " blocks (" + job.skippedMissingCount + " missing)")
							: ("✦ Build Complete: " + job.entry.nameEn + "!");
					HardcoreNetworking.sendSyncState(player, msg, job.placedCount > 0 || job.skippedMissingCount == 0);
				}
			} else if (finishedLayer && player != null && job.currentLayer != job.lastSyncedLayer
					&& server.getTicks() - job.lastSyncTick >= 4L) {
				job.lastSyncedLayer = job.currentLayer;
				job.lastSyncTick = server.getTicks();
				HardcoreNetworking.sendLightSyncState(player, "", true);
			}
		}
	}

	private static void executeFoundationPass(ActiveBuildJob job, ServerPlayerEntity player) {
		job.foundationBuilt = true;
		if (!job.autoFoundation || job.foundationColumns.isEmpty()) {
			return;
		}
		BlockPos.Mutable mpos = new BlockPos.Mutable();
		for (FoundationColumn col : job.foundationColumns) {
			BlockState sample = HouseBuilderCatalog.getRotatedState(col.sampleStateId(), job.rotation);
			Block preferredFoundation = chooseFoundationBlock(sample);

			for (int step = 1; step <= MAX_FOUNDATION_DEPTH; step++) {
				int wy = col.minWy() - step;
				if (wy < job.world.getBottomY()) break;
				mpos.set(col.wx(), wy, col.wz());
				if (!job.world.isInBuildLimit(mpos)) break;

				BlockState cur = job.world.getBlockState(mpos);
				if (!isFoundationGapState(cur)) {
					break;
				}
				if (isUnbreakableOrProtected(job.world, mpos, cur)) {
					break;
				}

				Block chosenBlock = preferredFoundation;
				if (job.consumeInventory) {
					if (player == null) break;
					Item chosenItem = resolveConsumableFoundationItem(job, player, preferredFoundation.asItem());
					if (chosenItem == null || !tryConsumeMaterialFromSources(job, player, chosenItem, 1)) {
						break;
					}
					job.consumedItems.merge(chosenItem, 1, Integer::sum);
					if (chosenItem instanceof BlockItem bi) {
						chosenBlock = bi.getBlock();
					}
				}

				long pLong = mpos.asLong();
				job.recordedPrevious.putIfAbsent(pLong, cur);
				job.world.setBlockState(mpos, chosenBlock.getDefaultState(), PLACE_FLAGS);
				job.placedCount++;
				job.foundationPlacedCount++;
			}
		}
	}

	private static boolean isFoundationGapState(BlockState state) {
		if (state.isAir() || state.isReplaceable()) {
			return true;
		}
		Block b = state.getBlock();
		return b == Blocks.WATER || b == Blocks.LAVA || b == Blocks.BUBBLE_COLUMN
				|| b instanceof PlantBlock || b instanceof SnowBlock
				|| state.isIn(BlockTags.LEAVES) || state.isIn(BlockTags.FLOWERS);
	}

	private static Block chooseFoundationBlock(BlockState sample) {
		if (sample == null || sample.isAir()) {
			return Blocks.COBBLESTONE;
		}
		String id = Registries.BLOCK.getId(sample.getBlock()).getPath().toLowerCase(Locale.ROOT);
		if (id.contains("deepslate") || id.contains("blackstone") || id.contains("basalt")) {
			return Blocks.COBBLED_DEEPSLATE;
		}
		if (id.contains("sandstone") || id.contains("sand")) {
			return Blocks.SANDSTONE;
		}
		if (id.contains("red_sandstone")) {
			return Blocks.RED_SANDSTONE;
		}
		if (id.contains("mud")) {
			return Blocks.MUD_BRICKS;
		}
		if (id.contains("brick") || id.contains("terracotta") || id.contains("granite")) {
			return Blocks.BRICKS;
		}
		if (id.contains("quartz") || id.contains("diorite") || id.contains("calcite")) {
			return Blocks.QUARTZ_BRICKS;
		}
		if (id.contains("prismarine") || id.contains("warped")) {
			return Blocks.PRISMARINE_BRICKS;
		}
		if (id.contains("crimson") || id.contains("nether")) {
			return Blocks.NETHER_BRICKS;
		}
		if (id.contains("mossy")) {
			return Blocks.MOSSY_STONE_BRICKS;
		}
		return Blocks.STONE_BRICKS;
	}

	private static Item resolveConsumableFoundationItem(ActiveBuildJob job, ServerPlayerEntity player, Item preferred) {
		Item[] fallbacks = {
				preferred,
				Items.STONE_BRICKS,
				Items.COBBLESTONE,
				Items.COBBLED_DEEPSLATE,
				Items.STONE,
				Items.DIRT
		};
		for (Item candidate : fallbacks) {
			if (candidate != null && candidate != Items.AIR && hasAvailableMaterial(job, player, candidate, 1)) {
				return candidate;
			}
		}
		return null;
	}

	private static void spawnLayerEffects(ActiveBuildJob job, int layerIdx) {
		int wy = HouseBuilderCatalog.computeWorldMinCorner(job.entry, job.origin, job.rotation).getY() + layerIdx;
		BlockPos soundPos = new BlockPos(job.origin.getX(), wy, job.origin.getZ());
		if (layerIdx % 2 == 0) {
			job.world.playSound(null, soundPos, SoundEvents.BLOCK_WOOD_PLACE, SoundCategory.BLOCKS, 0.55F, 0.95F + (layerIdx % 5) * 0.06F);
		}
		if (job.spawnParticles) {
			BlockPos min = HouseBuilderCatalog.computeWorldMinCorner(job.entry, job.origin, job.rotation);
			int rx = HouseBuilderCatalog.rotatedSizeX(job.entry, job.rotation);
			int rz = HouseBuilderCatalog.rotatedSizeZ(job.entry, job.rotation);
			double cx = min.getX() + rx * 0.5D;
			double cz = min.getZ() + rz * 0.5D;
			job.world.spawnParticles(ParticleTypes.CLOUD, cx, wy + 0.5D, cz, 6, rx * 0.32D, 0.15D, rz * 0.32D, 0.01D);
			job.world.spawnParticles(ParticleTypes.HAPPY_VILLAGER, cx, wy + 0.6D, cz, 4, rx * 0.3D, 0.2D, rz * 0.3D, 0.02D);
		}
	}

	private static void finalizeBuildJob(ActiveBuildJob job, ServerPlayerEntity player) {
		// Pass B: Deferred multi-blocks & attachments (doors, beds, torches, lanterns, plants, carpets, signs)
		for (CellOp op : job.deferredOps) {
			executeCellOp(job, player, op);
		}

		// Pass C: Neighbor auto-connections for stairs, fences, walls, and glass panes!
		BlockPos.Mutable mpos = new BlockPos.Mutable();
		for (long posLong : job.connectPositions) {
			mpos.set(posLong);
			BlockState cur = job.world.getBlockState(mpos);
			if (!cur.isAir()) {
				BlockState connected = Block.postProcessState(cur, job.world, mpos);
				if (connected != cur) {
					job.world.setBlockState(mpos, connected, PLACE_FLAGS);
				}
			}
		}

		if (player != null) {
			if (job.consumeInventory) {
				player.playerScreenHandler.sendContentUpdates();
			}
			if (job.usedBackpackItems) {
				HardcoreNetworking.sendVoidBackpackSync(player, false, "", true);
			}
		}

		if (!job.recordedPrevious.isEmpty()) {
			pushUndoSnapshot(job.playerUuid, new UndoSnapshot(
					job.world.getRegistryKey(),
					job.entry.nameEn,
					job.recordedPrevious,
					job.consumedItems
			));
			if (job.skippedMissingCount == 0) {
				PREVIEWS.remove(job.playerUuid);
			}
		}

		job.world.playSound(null, job.origin, SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.8F, 1.25F);
		if (job.spawnParticles) {
			BlockPos min = HouseBuilderCatalog.computeWorldMinCorner(job.entry, job.origin, job.rotation);
			int rx = HouseBuilderCatalog.rotatedSizeX(job.entry, job.rotation);
			int rz = HouseBuilderCatalog.rotatedSizeZ(job.entry, job.rotation);
			job.world.spawnParticles(
					ParticleTypes.HAPPY_VILLAGER,
					min.getX() + rx * 0.5D,
					job.origin.getY() + 2.5D,
					min.getZ() + rz * 0.5D,
					24, rx * 0.35D, 2.0D, rz * 0.35D, 0.05D
			);
		}
	}

	private static void executeCellOp(ActiveBuildJob job, ServerPlayerEntity player, CellOp op) {
		BlockPos.Mutable mpos = job.mutablePos.set(op.posLong());
		if (!job.world.isInBuildLimit(mpos)) {
			return;
		}
		BlockState existing = job.world.getBlockState(mpos);
		if (isUnbreakableOrProtected(job.world, mpos, existing)) {
			return;
		}

		BlockState target = HouseBuilderCatalog.getRotatedState(op.stateId(), job.rotation);
		if (existing.equals(target)) {
			if (isLowerOrFootHalf(target)) {
				job.paidLowerOrFootPositions.add(op.posLong());
			}
			return;
		}

		// Survival Inventory + Void Backpack + Nearby Chests material consumption
		if (job.consumeInventory && op.stateId() > 0) {
			if (isUpperOrHeadHalf(target)) {
				long partnerLong = resolvePartnerPosLong(mpos, target);
				if (!job.paidLowerOrFootPositions.contains(partnerLong)) {
					job.skippedMissingCount++;
					return;
				}
			} else {
				Item reqItem = HouseBuilderCatalog.getRequiredItem(op.stateId());
				int mult = HouseBuilderCatalog.getRequiredItemMultiplier(op.stateId());
				if (reqItem != null && reqItem != Items.AIR && mult > 0) {
					if (player == null || !tryConsumeMaterialFromSources(job, player, reqItem, mult)) {
						job.skippedMissingCount++;
						return;
					}
					job.consumedItems.merge(reqItem, mult, Integer::sum);
				}
				if (isLowerOrFootHalf(target)) {
					job.paidLowerOrFootPositions.add(op.posLong());
				}
			}
		}

		BlockPos pos = mpos.toImmutable();
		job.recordedPrevious.putIfAbsent(op.posLong(), existing);
		job.world.setBlockState(pos, target, PLACE_FLAGS);
		if (!target.isAir()) {
			job.placedCount++;
		}
	}

	private static List<VoidBackpackFeature.ContainerTarget> getJobContainers(ActiveBuildJob job, ServerPlayerEntity player) {
		if (job.cachedContainers != null) {
			return job.cachedContainers;
		}
		List<VoidBackpackFeature.ContainerTarget> nearOrigin =
				VoidBackpackFeature.findNearbyStorageContainers(job.world, job.origin, CONTAINER_PULL_RADIUS);
		if (player != null && player.getBlockPos().getSquaredDistance(job.origin) > 64.0D) {
			List<VoidBackpackFeature.ContainerTarget> nearPlayer =
					VoidBackpackFeature.findNearbyStorageContainers(job.world, player.getBlockPos(), CONTAINER_PULL_RADIUS);
			Set<Long> seenPos = new HashSet<>();
			List<VoidBackpackFeature.ContainerTarget> merged = new ArrayList<>();
			for (VoidBackpackFeature.ContainerTarget ct : nearOrigin) {
				if (seenPos.add(ct.pos().asLong())) merged.add(ct);
			}
			for (VoidBackpackFeature.ContainerTarget ct : nearPlayer) {
				if (seenPos.add(ct.pos().asLong())) merged.add(ct);
			}
			job.cachedContainers = merged;
		} else {
			job.cachedContainers = nearOrigin;
		}
		return job.cachedContainers;
	}

	private static boolean hasAvailableMaterial(ActiveBuildJob job, ServerPlayerEntity player, Item targetItem, int needed) {
		Integer failedNeed = job.exhaustedMinNeedThisTick.get(targetItem);
		if (failedNeed != null && needed >= failedNeed) {
			return false;
		}

		int avail = countInPlayerInventory(player.getInventory(), targetItem);
		if (avail >= needed) return true;

		if (job.pullContainers) {
			MinecraftServer server = job.world.getServer();
			avail += VoidBackpackFeature.countMaterialInBackpack(server, player.getUuid(), targetItem);
			if (avail >= needed) return true;

			for (VoidBackpackFeature.ContainerTarget ct : getJobContainers(job, player)) {
				Inventory inv = ct.inventory();
				for (int s = 0; s < inv.size(); s++) {
					ItemStack stack = inv.getStack(s);
					if (!stack.isEmpty() && stack.isOf(targetItem) && !stack.contains(DataComponentTypes.CUSTOM_NAME)) {
						avail += stack.getCount();
						if (avail >= needed) return true;
					}
				}
			}
		}
		job.exhaustedMinNeedThisTick.merge(targetItem, needed, Math::min);
		return false;
	}

	private static boolean tryConsumeMaterialFromSources(ActiveBuildJob job, ServerPlayerEntity player, Item targetItem, int count) {
		Integer failedNeed = job.exhaustedMinNeedThisTick.get(targetItem);
		if (failedNeed != null && count >= failedNeed) {
			return false;
		}
		// Only multi-item cells (e.g. double slabs, count == 2) require a pre-flight count check to stay atomic;
		// single-item cells (99.5% of blocks) consume in a single pass without scanning inventories twice.
		if (count > 1 && !hasAvailableMaterial(job, player, targetItem, count)) {
			return false;
		}

		int rem = count;
		// 1. Consume from Player Inventory first
		PlayerInventory inv = player.getInventory();
		for (int i = 0; i <= PlayerInventory.OFF_HAND_SLOT && rem > 0; i++) {
			if (i >= 36 && i < PlayerInventory.OFF_HAND_SLOT) continue;
			ItemStack s = inv.getStack(i);
			if (!s.isEmpty() && s.isOf(targetItem) && !s.contains(DataComponentTypes.CUSTOM_NAME)) {
				int take = Math.min(rem, s.getCount());
				s.decrement(take);
				rem -= take;
			}
		}

		// 2. Consume from Void Backpack
		if (rem > 0 && job.pullContainers) {
			int fromBp = VoidBackpackFeature.consumeMaterialFromBackpack(job.world.getServer(), player.getUuid(), targetItem, rem);
			if (fromBp > 0) {
				rem -= fromBp;
				job.usedBackpackItems = true;
			}
		}

		// 3. Consume from Nearby Storage Containers (Chests / Double Chests / Barrels / Shulker Boxes)
		if (rem > 0 && job.pullContainers) {
			for (VoidBackpackFeature.ContainerTarget ct : getJobContainers(job, player)) {
				if (rem <= 0) break;
				Inventory chest = ct.inventory();
				boolean modified = false;
				for (int s = 0; s < chest.size() && rem > 0; s++) {
					ItemStack stack = chest.getStack(s);
					if (!stack.isEmpty() && stack.isOf(targetItem) && !stack.contains(DataComponentTypes.CUSTOM_NAME)) {
						int take = Math.min(rem, stack.getCount());
						stack.decrement(take);
						if (stack.isEmpty()) {
							chest.setStack(s, ItemStack.EMPTY);
						}
						rem -= take;
						modified = true;
					}
				}
				if (modified) {
					chest.markDirty();
				}
			}
		}

		if (rem > 0) {
			job.exhaustedMinNeedThisTick.merge(targetItem, count, Math::min);
			return false;
		}
		return true;
	}

	private static int countInPlayerInventory(PlayerInventory inv, Item targetItem) {
		int available = 0;
		for (int i = 0; i <= PlayerInventory.OFF_HAND_SLOT; i++) {
			if (i >= 36 && i < PlayerInventory.OFF_HAND_SLOT) continue;
			ItemStack s = inv.getStack(i);
			if (!s.isEmpty() && s.isOf(targetItem) && !s.contains(DataComponentTypes.CUSTOM_NAME)) {
				available += s.getCount();
			}
		}
		return available;
	}

	private static boolean isLowerOrFootHalf(BlockState state) {
		if (state.contains(Properties.DOUBLE_BLOCK_HALF)
				&& state.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER) {
			return true;
		}
		return state.contains(Properties.BED_PART) && state.get(Properties.BED_PART) == BedPart.FOOT;
	}

	private static boolean isUpperOrHeadHalf(BlockState state) {
		if (state.contains(Properties.DOUBLE_BLOCK_HALF)
				&& state.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
			return true;
		}
		return state.contains(Properties.BED_PART) && state.get(Properties.BED_PART) == BedPart.HEAD;
	}

	private static long resolvePartnerPosLong(BlockPos pos, BlockState upperOrHead) {
		if (upperOrHead.contains(Properties.DOUBLE_BLOCK_HALF)) {
			return pos.down().asLong();
		}
		if (upperOrHead.contains(Properties.BED_PART) && upperOrHead.contains(Properties.HORIZONTAL_FACING)) {
			Direction facing = upperOrHead.get(Properties.HORIZONTAL_FACING);
			return pos.offset(facing.getOpposite()).asLong();
		}
		return pos.down().asLong();
	}

	private static boolean isUnbreakableOrProtected(ServerWorld world, BlockPos pos, BlockState existing) {
		if (existing.isAir()) return false;
		Block b = existing.getBlock();
		if (b == Blocks.BEDROCK || b == Blocks.BARRIER || b == Blocks.END_PORTAL
				|| b == Blocks.END_PORTAL_FRAME || b == Blocks.COMMAND_BLOCK
				|| b == Blocks.CHAIN_COMMAND_BLOCK || b == Blocks.REPEATING_COMMAND_BLOCK
				|| b == Blocks.STRUCTURE_BLOCK || b == Blocks.JIGSAW) {
			return true;
		}
		if (existing.hasBlockEntity()) {
			BlockEntity be = world.getBlockEntity(pos);
			if (be instanceof Inventory inv && !inv.isEmpty()) {
				return true;
			}
		}
		return false;
	}

	private static void pushUndoSnapshot(UUID uuid, UndoSnapshot snap) {
		Deque<UndoSnapshot> stack = UNDO_STACKS.computeIfAbsent(uuid, k -> new ArrayDeque<>());
		stack.push(snap);
		while (stack.size() > MAX_UNDO_HISTORY) {
			stack.removeLast();
		}
	}

	public static String undoLastBuild(ServerPlayerEntity player) {
		if (ACTIVE_JOBS.containsKey(player.getUuid())) {
			return "Cancel or finish active construction before Undo!";
		}
		Deque<UndoSnapshot> stack = UNDO_STACKS.get(player.getUuid());
		if (stack == null || stack.isEmpty()) {
			return "No recent build to undo.";
		}

		UndoSnapshot snap = stack.pop();
		MinecraftServer server = player.getEntityWorld().getServer();
		ServerWorld targetWorld = server != null ? server.getWorld(snap.dimension) : null;
		if (targetWorld == null) {
			return "Target world is unavailable.";
		}

		List<Map.Entry<Long, BlockState>> entries = new ArrayList<>(snap.previousStates.entrySet());
		BlockPos.Mutable mpos = new BlockPos.Mutable();
		for (int i = entries.size() - 1; i >= 0; i--) {
			Map.Entry<Long, BlockState> e = entries.get(i);
			mpos.set(e.getKey());
			if (targetWorld.isInBuildLimit(mpos)) {
				BlockState cur = targetWorld.getBlockState(mpos);
				if (isUnbreakableOrProtected(targetWorld, mpos, cur)) {
					continue;
				}
				targetWorld.setBlockState(mpos, e.getValue(), PLACE_FLAGS);
			}
		}

		// Refund consumed items to Player Inventory -> Void Backpack -> Ground
		int refundedTotal = 0;
		boolean refundedToBp = false;
		for (Map.Entry<Item, Integer> ce : snap.consumedItems.entrySet()) {
			Item item = ce.getKey();
			int rem = ce.getValue();
			if (item == null || item == Items.AIR || rem <= 0) continue;
			refundedTotal += rem;
			int maxStack = Math.max(1, item.getMaxCount());
			while (rem > 0) {
				int batch = Math.min(rem, maxStack);
				ItemStack refund = new ItemStack(item, batch);
				player.getInventory().insertStack(refund);
				if (!refund.isEmpty()) {
					int toBp = VoidBackpackFeature.insertIntoBackpack(server, player.getUuid(), refund, 0);
					if (toBp > 0) refundedToBp = true;
				}
				if (!refund.isEmpty()) {
					player.dropItem(refund, false);
				}
				rem -= batch;
			}
		}
		player.playerScreenHandler.sendContentUpdates();
		if (refundedToBp) {
			HardcoreNetworking.sendVoidBackpackSync(player, false, "", true);
		}

		player.getEntityWorld().playSound(null, player.getBlockPos(),
				SoundEvents.BLOCK_BEACON_DEACTIVATE, SoundCategory.PLAYERS, 0.8F, 1.15F);
		if (refundedTotal > 0) {
			return "Undid " + snap.structureName + " & refunded " + refundedTotal + " items!";
		}
		return "Undid " + snap.structureName + " (" + entries.size() + " blocks restored)!";
	}

	public static JsonObject buildBuilderJson(ServerPlayerEntity player, PlayerProfile profile) {
		JsonObject o = new JsonObject();
		o.addProperty("structureId", profile.builderStructureId);
		o.addProperty("consumeInventory", profile.builderConsumeInventory);
		o.addProperty("autoFoundation", profile.builderAutoFoundation);
		o.addProperty("pullContainers", profile.builderPullContainers);
		o.addProperty("speed", profile.builderSpeed);
		o.addProperty("particles", profile.builderParticles);
		o.addProperty("clearAir", profile.builderClearAir);
		o.addProperty("rotation", profile.builderRotation);
		o.addProperty("hasWand", hasBuilderWand(player));
		o.addProperty("hasScanner", hasBlueprintScanner(player));

		PreviewSession ps = PREVIEWS.get(player.getUuid());
		if (ps != null) {
			o.addProperty("previewActive", true);
			o.addProperty("previewDim", ps.dimension.getValue().toString());
			o.addProperty("previewX", ps.anchor.getX());
			o.addProperty("previewY", ps.anchor.getY());
			o.addProperty("previewZ", ps.anchor.getZ());
			o.addProperty("previewRot", ps.rotation);
		} else {
			o.addProperty("previewActive", false);
		}

		ScanSession sc = SCANS.get(player.getUuid());
		if (sc != null && (sc.pos1 != null || sc.pos2 != null || sc.entrance != null)) {
			o.addProperty("scanActive", true);
			o.addProperty("scanDim", sc.dimension.getValue().toString());
			o.addProperty("scanHasPos1", sc.pos1 != null);
			if (sc.pos1 != null) {
				o.addProperty("scanX1", sc.pos1.getX());
				o.addProperty("scanY1", sc.pos1.getY());
				o.addProperty("scanZ1", sc.pos1.getZ());
			}
			o.addProperty("scanHasPos2", sc.pos2 != null);
			if (sc.pos2 != null) {
				o.addProperty("scanX2", sc.pos2.getX());
				o.addProperty("scanY2", sc.pos2.getY());
				o.addProperty("scanZ2", sc.pos2.getZ());
			}
			o.addProperty("scanHasEntrance", sc.entrance != null);
			if (sc.entrance != null) {
				o.addProperty("scanEx", sc.entrance.getX());
				o.addProperty("scanEy", sc.entrance.getY());
				o.addProperty("scanEz", sc.entrance.getZ());
			}
			o.addProperty("scanFacing", (sc.entranceFacing != null ? sc.entranceFacing : Direction.NORTH).asString());
		} else {
			o.addProperty("scanActive", false);
		}

		ActiveBuildJob job = ACTIVE_JOBS.get(player.getUuid());
		if (job != null) {
			o.addProperty("buildingActive", true);
			o.addProperty("buildingStructureId", job.entry.id);
			o.addProperty("buildingDim", job.world.getRegistryKey().getValue().toString());
			o.addProperty("buildingX", job.origin.getX());
			o.addProperty("buildingY", job.origin.getY());
			o.addProperty("buildingZ", job.origin.getZ());
			o.addProperty("buildingRot", job.rotation);
			o.addProperty("buildingLayer", job.currentLayer);
			o.addProperty("buildingTotalLayers", job.solidLayers.length);
		} else {
			o.addProperty("buildingActive", false);
		}

		Deque<UndoSnapshot> stack = UNDO_STACKS.get(player.getUuid());
		o.addProperty("undoCount", stack == null ? 0 : stack.size());
		o.addProperty("lastUndoName", (stack == null || stack.isEmpty()) ? "" : stack.peek().structureName);
		return o;
	}

	private static String getStr(JsonObject o, String k, String def) {
		return (o != null && o.has(k) && !o.get(k).isJsonNull()) ? o.get(k).getAsString() : def;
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
