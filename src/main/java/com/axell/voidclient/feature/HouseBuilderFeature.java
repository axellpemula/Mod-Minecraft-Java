package com.axell.voidclient.feature;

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

import com.axell.voidclient.builder.HouseBuilderCatalog.CustomBlueprintData;
import com.axell.voidclient.builder.HouseBuilderCatalog.StructureEntry;
import com.axell.voidclient.builder.HouseBuilderCatalog;
import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.item.VoidItems;
import com.axell.voidclient.network.VoidNetworking;
import com.axell.voidclient.state.PlayerProfile;
import com.axell.voidclient.state.VoidStateManager;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

public final class HouseBuilderFeature {
	private static final int MAX_UNDO_HISTORY = 3;
	private static final int MAX_SCAN_AXIS = 64;
	private static final int MAX_FOUNDATION_DEPTH = 12;
	private static final int CONTAINER_PULL_RADIUS = 16;
	private static final int PLACE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	public static final class PreviewSession {
		public ResourceKey<Level> dimension;
		public BlockPos anchor;
		public int rotation;

		PreviewSession(ResourceKey<Level> dimension, BlockPos anchor, int rotation) {
			this.dimension = dimension;
			this.anchor = anchor;
			this.rotation = HouseBuilderCatalog.normalizeRotation(rotation);
		}
	}

	public static final class ScanSession {
		public ResourceKey<Level> dimension;
		public BlockPos pos1;
		public BlockPos pos2;
		public BlockPos entrance;
		public Direction entranceFacing = Direction.NORTH;

		ScanSession(ResourceKey<Level> dimension) {
			this.dimension = dimension;
		}
	}

	private record CellOp(long posLong, int stateId) {
	}

	private record FoundationColumn(int wx, int minWy, int wz, int sampleStateId) {
	}

	private static final class UndoSnapshot {
		final ResourceKey<Level> dimension;
		final String structureName;
		final LinkedHashMap<Long, BlockState> previousStates;
		final Map<Item, Integer> consumedItems;

		UndoSnapshot(
				ResourceKey<Level> dimension,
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
		final ServerLevel world;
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
		final BlockPos.MutableBlockPos mutablePos = new BlockPos.MutableBlockPos();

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
				ServerLevel world,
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
				if (st.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
						&& st.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
					return 1;
				}
				if (st.hasProperty(BlockStateProperties.BED_PART)
						&& st.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD) {
					return 1;
				}
				return BlockPos.getY(op.posLong()) < -1000 ? -1 : 0;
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
			ItemStack held = player.getItemInHand(hand);
			if (!held.is(VoidItems.BLUEPRINT_SCANNER)) {
				return InteractionResult.PASS;
			}
			if (McCompat.isClient(world)) {
				return InteractionResult.SUCCESS;
			}
			if (player instanceof ServerPlayer serverPlayer) {
				if (!VoidStateManager.canUseTools(serverPlayer)) {
					VoidNetworking.sendSyncState(serverPlayer, "Permission denied on this server.", false);
					return InteractionResult.FAIL;
				}
				setScanPos1(serverPlayer, pos);
			}
			return InteractionResult.SUCCESS;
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

	private static ScanSession getOrCreateScan(ServerPlayer player) {
		ResourceKey<Level> dim = McCompat.world(player).dimension();
		ScanSession cur = SCANS.get(player.getUUID());
		if (cur == null || !cur.dimension.equals(dim)) {
			cur = new ScanSession(dim);
			SCANS.put(player.getUUID(), cur);
		}
		return cur;
	}

	public static void setScanPos1(ServerPlayer player, BlockPos pos) {
		ScanSession sc = getOrCreateScan(player);
		sc.pos1 = pos.immutable();
		if (sc.entranceFacing == null) {
			sc.entranceFacing = player.getDirection();
		}
		McCompat.world(player).playSound(null, player.blockPosition(),
				SoundEvents.AMETHYST_BLOCK_STEP, SoundSource.PLAYERS, 0.9F, 1.35F);
		String vol = formatScanDims(sc);
		player.displayClientMessage(
				Component.literal("✦ Pos 1: ").withStyle(ChatFormatting.AQUA)
						.append(Component.literal(pos.getX() + ", " + pos.getY() + ", " + pos.getZ()).withStyle(ChatFormatting.WHITE))
						.append(Component.literal(vol.isEmpty() ? "" : (" · " + vol)).withStyle(ChatFormatting.GRAY)),
				true
		);
		VoidNetworking.sendLightSyncState(player, "", true);
	}

	public static void setScanPos2(ServerPlayer player, BlockPos pos) {
		ScanSession sc = getOrCreateScan(player);
		sc.pos2 = pos.immutable();
		sc.entranceFacing = player.getDirection();
		McCompat.world(player).playSound(null, player.blockPosition(),
				SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9F, 1.25F);
		String vol = formatScanDims(sc);
		player.displayClientMessage(
				Component.literal("✦ Pos 2: ").withStyle(ChatFormatting.LIGHT_PURPLE)
						.append(Component.literal(pos.getX() + ", " + pos.getY() + ", " + pos.getZ()).withStyle(ChatFormatting.WHITE))
						.append(Component.literal(vol.isEmpty() ? "" : (" · " + vol)).withStyle(ChatFormatting.GOLD)),
				true
		);
		VoidNetworking.sendLightSyncState(player, "", true);
	}

	public static void setScanEntrance(ServerPlayer player, BlockPos pos, Direction facing) {
		ScanSession sc = getOrCreateScan(player);
		sc.entrance = pos.immutable();
		sc.entranceFacing = (facing == null || facing.getAxis().isVertical()) ? Direction.NORTH : facing;
		McCompat.world(player).playSound(null, player.blockPosition(),
				SoundEvents.AMETHYST_CLUSTER_PLACE, SoundSource.PLAYERS, 0.9F, 1.3F);
		player.displayClientMessage(
				Component.literal("✦ Entrance: ").withStyle(ChatFormatting.GOLD)
						.append(Component.literal(pos.getX() + ", " + pos.getY() + ", " + pos.getZ()
								+ " (" + sc.entranceFacing.getSerializedName().toUpperCase(Locale.ROOT) + ")").withStyle(ChatFormatting.WHITE)),
				true
		);
		VoidNetworking.sendLightSyncState(player, "", true);
	}

	private static String formatScanDims(ScanSession sc) {
		if (sc == null || sc.pos1 == null || sc.pos2 == null) return "";
		int sx = Math.abs(sc.pos2.getX() - sc.pos1.getX()) + 1;
		int sy = Math.abs(sc.pos2.getY() - sc.pos1.getY()) + 1;
		int sz = Math.abs(sc.pos2.getZ() - sc.pos1.getZ()) + 1;
		return sx + "x" + sy + "x" + sz;
	}

	public static void ensurePreviewIfUnset(ServerPlayer player, BlockPos anchor, Direction facing) {
		PreviewSession cur = PREVIEWS.get(player.getUUID());
		if (cur == null || !cur.dimension.equals(McCompat.world(player).dimension())) {
			PlayerProfile profile = VoidStateManager.getProfile(player);
			int rot = HouseBuilderCatalog.defaultRotationForFacing(facing);
			profile.builderRotation = rot;
			PREVIEWS.put(player.getUUID(), new PreviewSession(McCompat.world(player).dimension(), anchor.immutable(), rot));
			VoidStateManager.save(McCompat.server(player));
		}
	}

	public static void anchorPreview(ServerPlayer player, BlockPos anchor, Direction facing) {
		PlayerProfile profile = VoidStateManager.getProfile(player);
		int rot = HouseBuilderCatalog.defaultRotationForFacing(facing);
		profile.builderRotation = rot;
		PREVIEWS.put(player.getUUID(), new PreviewSession(
				McCompat.world(player).dimension(),
				anchor.immutable(),
				rot
		));
		VoidStateManager.save(McCompat.server(player));

		StructureEntry entry = HouseBuilderCatalog.getById(profile.builderStructureId);
		String sName = entry != null ? entry.nameEn : profile.builderStructureId;
		int rx = entry != null ? HouseBuilderCatalog.rotatedSizeX(entry, rot) : 0;
		int ry = entry != null ? entry.sizeY : 0;
		int rz = entry != null ? HouseBuilderCatalog.rotatedSizeZ(entry, rot) : 0;

		McCompat.world(player).playSound(
				null, player.blockPosition(),
				SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.85F, 1.25F
		);
		player.displayClientMessage(
				Component.literal("✦ Preview: ").withStyle(ChatFormatting.AQUA)
						.append(Component.literal(sName).withStyle(ChatFormatting.WHITE))
						.append(Component.literal(" · " + rx + "x" + ry + "x" + rz + " · " + rot + "°").withStyle(ChatFormatting.GRAY)),
				true
		);
		VoidNetworking.sendLightSyncState(player, "", true);
	}

	public static String handleAction(ServerPlayer player, PlayerProfile profile, String action, JsonObject obj) {
		MinecraftServer server = McCompat.server(player);
		return switch (action) {
			case "builder_open_screen" -> {
				VoidNetworking.sendOpenBuilderScreen(player);
				yield "";
			}
			case "scanner_open_screen" -> {
				VoidNetworking.sendOpenScannerScreen(player);
				yield "";
			}
			case "builder_claim_wand" -> claimBuilderWand(player);
			case "builder_claim_scanner" -> claimBlueprintScanner(player);
			case "builder_select_structure" -> {
				String id = getStr(obj, "id", profile.builderStructureId);
				StructureEntry entry = HouseBuilderCatalog.getById(id);
				if (entry != null) {
					profile.builderStructureId = entry.id;
					VoidStateManager.save(server);
					yield "Selected Blueprint: " + entry.nameEn;
				}
				yield "Unknown blueprint";
			}
			case "builder_toggle_source" -> {
				profile.builderConsumeInventory = !profile.builderConsumeInventory;
				VoidStateManager.save(server);
				yield profile.builderConsumeInventory ? "Mode: Bag Blocks" : "Mode: Free Blocks";
			}
			case "builder_set_source" -> {
				profile.builderConsumeInventory = getBool(obj, "inventory", false);
				VoidStateManager.save(server);
				yield profile.builderConsumeInventory ? "Mode: Bag Blocks" : "Mode: Free Blocks";
			}
			case "builder_toggle_foundation" -> {
				profile.builderAutoFoundation = !profile.builderAutoFoundation;
				VoidStateManager.save(server);
				yield "Foundation: " + (profile.builderAutoFoundation ? "ON" : "OFF");
			}
			case "builder_toggle_pull_containers" -> {
				profile.builderPullContainers = !profile.builderPullContainers;
				VoidStateManager.save(server);
				yield "BP+Chests Pull: " + (profile.builderPullContainers ? "ON" : "OFF");
			}
			case "builder_set_speed" -> {
				profile.builderSpeed = Math.max(1, Math.min(6, getInt(obj, "value", profile.builderSpeed)));
				VoidStateManager.save(server);
				String label = profile.builderSpeed >= 6 ? "Instant" : ("x" + profile.builderSpeed);
				yield "Speed: " + label;
			}
			case "builder_toggle_particles" -> {
				profile.builderParticles = !profile.builderParticles;
				VoidStateManager.save(server);
				yield "Particles: " + (profile.builderParticles ? "ON" : "OFF");
			}
			case "builder_toggle_clear_air" -> {
				profile.builderClearAir = !profile.builderClearAir;
				VoidStateManager.save(server);
				yield "Clear Air: " + (profile.builderClearAir ? "ON" : "OFF");
			}
			case "builder_snap_here" -> {
				Direction facing = player.getDirection();
				BlockPos front = player.blockPosition().relative(facing, 3);
				int rot = HouseBuilderCatalog.defaultRotationForFacing(facing);
				profile.builderRotation = rot;
				PREVIEWS.put(player.getUUID(), new PreviewSession(
						McCompat.world(player).dimension(),
						front.immutable(),
						rot
				));
				VoidStateManager.save(server);
				McCompat.world(player).playSound(null, player.blockPosition(),
						SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.85F, 1.2F);
				yield "Preview: " + front.getX() + ", " + front.getY() + ", " + front.getZ();
			}
			case "builder_rotate" -> {
				int step = getInt(obj, "delta", 90);
				int nextRot = HouseBuilderCatalog.normalizeRotation(profile.builderRotation + step);
				profile.builderRotation = nextRot;
				PreviewSession ps = PREVIEWS.get(player.getUUID());
				if (ps != null) {
					ps.rotation = nextRot;
				}
				VoidStateManager.save(server);
				yield "Rotation: " + nextRot + "°";
			}
			case "builder_nudge" -> {
				int dx = Math.max(-16, Math.min(16, getInt(obj, "dx", 0)));
				int dy = Math.max(-16, Math.min(16, getInt(obj, "dy", 0)));
				int dz = Math.max(-16, Math.min(16, getInt(obj, "dz", 0)));
				PreviewSession ps = PREVIEWS.get(player.getUUID());
				if (ps == null || !ps.dimension.equals(McCompat.world(player).dimension())) {
					Direction facing = player.getDirection();
					BlockPos front = player.blockPosition().relative(facing, 3).offset(dx, dy, dz);
					ps = new PreviewSession(McCompat.world(player).dimension(), front, profile.builderRotation);
					PREVIEWS.put(player.getUUID(), ps);
				} else {
					ps.anchor = ps.anchor.offset(dx, dy, dz);
				}
				yield "Anchor: " + ps.anchor.getX() + ", " + ps.anchor.getY() + ", " + ps.anchor.getZ();
			}
			case "builder_clear_preview" -> {
				PREVIEWS.remove(player.getUUID());
				yield "Preview cleared";
			}
			case "builder_confirm_build" -> startBuild(player, profile);
			case "builder_cancel_build" -> cancelActiveBuild(player);
			case "builder_undo" -> undoLastBuild(player);

			// Blueprint Scanner Actions
			case "scanner_set_pos1_here" -> {
				setScanPos1(player, player.blockPosition());
				yield "Pos 1 set";
			}
			case "scanner_set_pos2_here" -> {
				setScanPos2(player, player.blockPosition());
				yield "Pos 2 set";
			}
			case "scanner_set_entrance_here" -> {
				setScanEntrance(player, player.blockPosition(), player.getDirection());
				yield "Entrance set";
			}
			case "scanner_clear" -> {
				SCANS.remove(player.getUUID());
				yield "Selection cleared";
			}
			case "scanner_save_blueprint" -> saveScannedBlueprint(player, profile, getStr(obj, "name", ""));
			case "scanner_delete_blueprint" -> deleteCustomBlueprint(player, profile, getStr(obj, "id", ""));
			default -> "";
		};
	}

	public static String claimBuilderWand(ServerPlayer player) {
		Inventory inv = player.getInventory();
		for (int i = 0; i <= Inventory.SLOT_OFFHAND; i++) {
			if (inv.getItem(i).is(VoidItems.BUILDER_WAND)) {
				McCompat.world(player).playSound(null, player.blockPosition(),
						SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.7F, 1.2F);
				return "Builder Wand ready";
			}
		}
		ItemStack wand = new ItemStack(VoidItems.BUILDER_WAND);
		if (!inv.add(wand)) {
			player.drop(wand, false);
		}
		McCompat.world(player).playSound(null, player.blockPosition(),
				SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.9F, 1.25F);
		return "Added Builder Wand";
	}

	public static String claimBlueprintScanner(ServerPlayer player) {
		Inventory inv = player.getInventory();
		for (int i = 0; i <= Inventory.SLOT_OFFHAND; i++) {
			if (inv.getItem(i).is(VoidItems.BLUEPRINT_SCANNER)) {
				McCompat.world(player).playSound(null, player.blockPosition(),
						SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.7F, 1.2F);
				return "Scanner ready";
			}
		}
		ItemStack scanner = new ItemStack(VoidItems.BLUEPRINT_SCANNER);
		if (!inv.add(scanner)) {
			player.drop(scanner, false);
		}
		McCompat.world(player).playSound(null, player.blockPosition(),
				SoundEvents.AMETHYST_CLUSTER_PLACE, SoundSource.PLAYERS, 0.9F, 1.28F);
		return "Added Blueprint Scanner";
	}

	public static boolean hasBuilderWand(ServerPlayer player) {
		Inventory inv = player.getInventory();
		for (int i = 0; i <= Inventory.SLOT_OFFHAND; i++) {
			if (inv.getItem(i).is(VoidItems.BUILDER_WAND)) {
				return true;
			}
		}
		return false;
	}

	public static boolean hasBlueprintScanner(ServerPlayer player) {
		Inventory inv = player.getInventory();
		for (int i = 0; i <= Inventory.SLOT_OFFHAND; i++) {
			if (inv.getItem(i).is(VoidItems.BLUEPRINT_SCANNER)) {
				return true;
			}
		}
		return false;
	}

	// ==================== CUSTOM BLUEPRINT SCANNING & COMPRESSION ====================

	private static String saveScannedBlueprint(ServerPlayer player, PlayerProfile profile, String rawName) {
		ServerLevel world = McCompat.world(player);
		ScanSession sc = SCANS.get(player.getUUID());
		if (sc == null || sc.pos1 == null || sc.pos2 == null || !sc.dimension.equals(world.dimension())) {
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
				? sc.entranceFacing : player.getDirection();
		// Normalize facing so canonical stored orientation matches 0° (NORTH-extending from South edge)
		int invRot = switch (facing) {
			case WEST -> 270;
			case SOUTH -> 180;
			case EAST -> 90;
			default -> 0;
		};
		Rotation stateRot = switch (invRot) {
			case 90 -> Rotation.COUNTERCLOCKWISE_90;
			case 180 -> Rotation.CLOCKWISE_180;
			case 270 -> Rotation.CLOCKWISE_90;
			default -> Rotation.NONE;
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
		BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();

		for (int ry = 0; ry < rawH; ry++) {
			for (int rz = 0; rz < rawD; rz++) {
				for (int rx = 0; rx < rawW; rx++) {
					mpos.set(minX + rx, minY + ry, minZ + rz);
					BlockState st = world.getBlockState(mpos);
					if (st.isAir() || st.is(Blocks.BARRIER) || st.is(Blocks.STRUCTURE_VOID)) {
						continue;
					}
					BlockState normSt = (stateRot == Rotation.NONE) ? st : st.rotate(stateRot);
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
		VoidStateManager.save(server);
		VoidNetworking.broadcastCustomBlueprints(server);

		world.playSound(null, player.blockPosition(),
				SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.7F, 1.3F);
		return "Saved: " + saved.nameEn + " (" + canSx + "x" + canSy + "x" + canSz + ")";
	}

	private static String deleteCustomBlueprint(ServerPlayer player, PlayerProfile profile, String id) {
		if (id == null || id.isBlank() || !id.startsWith("custom_")) {
			return "Only custom blueprints can be deleted";
		}
		StructureEntry old = HouseBuilderCatalog.getById(id);
		String name = old != null ? old.nameEn : id;
		if (!HouseBuilderCatalog.deleteCustomBlueprintFromDisk(id)) {
			return "No blueprint found";
		}
		MinecraftServer server = McCompat.server(player);
		if (id.equals(profile.builderStructureId)) {
			profile.builderStructureId = "house_1";
			VoidStateManager.save(server);
		}
		VoidNetworking.broadcastCustomBlueprints(server);
		return "Deleted: " + name;
	}

	// ==================== CONSTRUCTION, AUTO-FOUNDATION & CONTAINER PULL ====================

	private static String startBuild(ServerPlayer player, PlayerProfile profile) {
		if (ACTIVE_JOBS.containsKey(player.getUUID())) {
			return "Construction is already in progress!";
		}
		StructureEntry entry = HouseBuilderCatalog.getById(profile.builderStructureId);
		if (entry == null) {
			return "No valid blueprint selected.";
		}

		ServerLevel world = McCompat.world(player);
		PreviewSession ps = PREVIEWS.get(player.getUUID());
		BlockPos origin;
		int rot;
		if (ps != null && ps.dimension.equals(world.dimension())) {
			origin = ps.anchor;
			rot = ps.rotation;
		} else {
			Direction facing = player.getDirection();
			origin = player.blockPosition().relative(facing, 3);
			rot = HouseBuilderCatalog.defaultRotationForFacing(facing);
			profile.builderRotation = rot;
			PREVIEWS.put(player.getUUID(), new PreviewSession(world.dimension(), origin, rot));
		}

		boolean useInv = profile.builderConsumeInventory && !player.isCreative();
		ActiveBuildJob job = new ActiveBuildJob(
				player.getUUID(),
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

		ACTIVE_JOBS.put(player.getUUID(), job);
		world.playSound(null, origin, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.65F, 1.35F);
		return "Building " + entry.nameEn + "...";
	}

	private static String cancelActiveBuild(ServerPlayer player) {
		ActiveBuildJob removed = ACTIVE_JOBS.remove(player.getUUID());
		if (removed == null) {
			return "No active build";
		}
		if (removed.usedBackpackItems) {
			VoidNetworking.sendVoidBackpackSync(player, false, "", true);
		}
		if (!removed.recordedPrevious.isEmpty()) {
			pushUndoSnapshot(player.getUUID(), new UndoSnapshot(
					removed.world.dimension(),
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
			ServerPlayer player = server.getPlayerList().getPlayer(job.playerUuid);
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
					VoidNetworking.sendSyncState(player, msg, job.placedCount > 0 || job.skippedMissingCount == 0);
				}
			} else if (finishedLayer && player != null && job.currentLayer != job.lastSyncedLayer
					&& server.getTickCount() - job.lastSyncTick >= 4L) {
				job.lastSyncedLayer = job.currentLayer;
				job.lastSyncTick = server.getTickCount();
				VoidNetworking.sendLightSyncState(player, "", true);
			}
		}
	}

	private static void executeFoundationPass(ActiveBuildJob job, ServerPlayer player) {
		job.foundationBuilt = true;
		if (!job.autoFoundation || job.foundationColumns.isEmpty()) {
			return;
		}
		BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
		for (FoundationColumn col : job.foundationColumns) {
			BlockState sample = HouseBuilderCatalog.getRotatedState(col.sampleStateId(), job.rotation);
			Block preferredFoundation = chooseFoundationBlock(sample);

			for (int step = 1; step <= MAX_FOUNDATION_DEPTH; step++) {
				int wy = col.minWy() - step;
				if (wy < job.world.getMinY()) break;
				mpos.set(col.wx(), wy, col.wz());
				if (!job.world.isInWorldBounds(mpos)) break;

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
				job.world.setBlock(mpos, chosenBlock.defaultBlockState(), PLACE_FLAGS);
				job.placedCount++;
				job.foundationPlacedCount++;
			}
		}
	}

	private static boolean isFoundationGapState(BlockState state) {
		if (state.isAir() || state.canBeReplaced()) {
			return true;
		}
		Block b = state.getBlock();
		return b == Blocks.WATER || b == Blocks.LAVA || b == Blocks.BUBBLE_COLUMN
				|| b instanceof VegetationBlock || b instanceof SnowLayerBlock
				|| state.is(BlockTags.LEAVES) || state.is(BlockTags.FLOWERS);
	}

	private static Block chooseFoundationBlock(BlockState sample) {
		if (sample == null || sample.isAir()) {
			return Blocks.COBBLESTONE;
		}
		String id = BuiltInRegistries.BLOCK.getKey(sample.getBlock()).getPath().toLowerCase(Locale.ROOT);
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

	private static Item resolveConsumableFoundationItem(ActiveBuildJob job, ServerPlayer player, Item preferred) {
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
			job.world.playSound(null, soundPos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.55F, 0.95F + (layerIdx % 5) * 0.06F);
		}
		if (job.spawnParticles) {
			BlockPos min = HouseBuilderCatalog.computeWorldMinCorner(job.entry, job.origin, job.rotation);
			int rx = HouseBuilderCatalog.rotatedSizeX(job.entry, job.rotation);
			int rz = HouseBuilderCatalog.rotatedSizeZ(job.entry, job.rotation);
			double cx = min.getX() + rx * 0.5D;
			double cz = min.getZ() + rz * 0.5D;
			job.world.sendParticles(ParticleTypes.CLOUD, cx, wy + 0.5D, cz, 6, rx * 0.32D, 0.15D, rz * 0.32D, 0.01D);
			job.world.sendParticles(ParticleTypes.HAPPY_VILLAGER, cx, wy + 0.6D, cz, 4, rx * 0.3D, 0.2D, rz * 0.3D, 0.02D);
		}
	}

	private static void finalizeBuildJob(ActiveBuildJob job, ServerPlayer player) {
		// Pass B: Deferred multi-blocks & attachments (doors, beds, torches, lanterns, plants, carpets, signs)
		for (CellOp op : job.deferredOps) {
			executeCellOp(job, player, op);
		}

		// Pass C: Neighbor auto-connections for stairs, fences, walls, and glass panes!
		BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
		for (long posLong : job.connectPositions) {
			mpos.set(posLong);
			BlockState cur = job.world.getBlockState(mpos);
			if (!cur.isAir()) {
				BlockState connected = Block.updateFromNeighbourShapes(cur, job.world, mpos);
				if (connected != cur) {
					job.world.setBlock(mpos, connected, PLACE_FLAGS);
				}
			}
		}

		if (player != null) {
			if (job.consumeInventory) {
				player.inventoryMenu.broadcastChanges();
			}
			if (job.usedBackpackItems) {
				VoidNetworking.sendVoidBackpackSync(player, false, "", true);
			}
		}

		if (!job.recordedPrevious.isEmpty()) {
			pushUndoSnapshot(job.playerUuid, new UndoSnapshot(
					job.world.dimension(),
					job.entry.nameEn,
					job.recordedPrevious,
					job.consumedItems
			));
			if (job.skippedMissingCount == 0) {
				PREVIEWS.remove(job.playerUuid);
			}
		}

		job.world.playSound(null, job.origin, SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8F, 1.25F);
		if (job.spawnParticles) {
			BlockPos min = HouseBuilderCatalog.computeWorldMinCorner(job.entry, job.origin, job.rotation);
			int rx = HouseBuilderCatalog.rotatedSizeX(job.entry, job.rotation);
			int rz = HouseBuilderCatalog.rotatedSizeZ(job.entry, job.rotation);
			job.world.sendParticles(
					ParticleTypes.HAPPY_VILLAGER,
					min.getX() + rx * 0.5D,
					job.origin.getY() + 2.5D,
					min.getZ() + rz * 0.5D,
					24, rx * 0.35D, 2.0D, rz * 0.35D, 0.05D
			);
		}
	}

	private static void executeCellOp(ActiveBuildJob job, ServerPlayer player, CellOp op) {
		BlockPos.MutableBlockPos mpos = job.mutablePos.set(op.posLong());
		if (!job.world.isInWorldBounds(mpos)) {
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

		BlockPos pos = mpos.immutable();
		job.recordedPrevious.putIfAbsent(op.posLong(), existing);
		job.world.setBlock(pos, target, PLACE_FLAGS);
		if (!target.isAir()) {
			job.placedCount++;
		}
	}

	private static List<VoidBackpackFeature.ContainerTarget> getJobContainers(ActiveBuildJob job, ServerPlayer player) {
		if (job.cachedContainers != null) {
			return job.cachedContainers;
		}
		List<VoidBackpackFeature.ContainerTarget> nearOrigin =
				VoidBackpackFeature.findNearbyStorageContainers(job.world, job.origin, CONTAINER_PULL_RADIUS);
		if (player != null && player.blockPosition().distSqr(job.origin) > 64.0D) {
			List<VoidBackpackFeature.ContainerTarget> nearPlayer =
					VoidBackpackFeature.findNearbyStorageContainers(job.world, player.blockPosition(), CONTAINER_PULL_RADIUS);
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

	private static boolean hasAvailableMaterial(ActiveBuildJob job, ServerPlayer player, Item targetItem, int needed) {
		Integer failedNeed = job.exhaustedMinNeedThisTick.get(targetItem);
		if (failedNeed != null && needed >= failedNeed) {
			return false;
		}

		int avail = countInPlayerInventory(player.getInventory(), targetItem);
		if (avail >= needed) return true;

		if (job.pullContainers) {
			MinecraftServer server = job.world.getServer();
			avail += VoidBackpackFeature.countMaterialInBackpack(server, player.getUUID(), targetItem);
			if (avail >= needed) return true;

			for (VoidBackpackFeature.ContainerTarget ct : getJobContainers(job, player)) {
				Container inv = ct.inventory();
				for (int s = 0; s < inv.getContainerSize(); s++) {
					ItemStack stack = inv.getItem(s);
					if (!stack.isEmpty() && stack.is(targetItem) && !stack.has(DataComponents.CUSTOM_NAME)) {
						avail += stack.getCount();
						if (avail >= needed) return true;
					}
				}
			}
		}
		job.exhaustedMinNeedThisTick.merge(targetItem, needed, Math::min);
		return false;
	}

	private static boolean tryConsumeMaterialFromSources(ActiveBuildJob job, ServerPlayer player, Item targetItem, int count) {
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
		Inventory inv = player.getInventory();
		for (int i = 0; i <= Inventory.SLOT_OFFHAND && rem > 0; i++) {
			if (i >= 36 && i < Inventory.SLOT_OFFHAND) continue;
			ItemStack s = inv.getItem(i);
			if (!s.isEmpty() && s.is(targetItem) && !s.has(DataComponents.CUSTOM_NAME)) {
				int take = Math.min(rem, s.getCount());
				s.shrink(take);
				rem -= take;
			}
		}

		// 2. Consume from Void Backpack
		if (rem > 0 && job.pullContainers) {
			int fromBp = VoidBackpackFeature.consumeMaterialFromBackpack(job.world.getServer(), player.getUUID(), targetItem, rem);
			if (fromBp > 0) {
				rem -= fromBp;
				job.usedBackpackItems = true;
			}
		}

		// 3. Consume from Nearby Storage Containers (Chests / Double Chests / Barrels / Shulker Boxes)
		if (rem > 0 && job.pullContainers) {
			for (VoidBackpackFeature.ContainerTarget ct : getJobContainers(job, player)) {
				if (rem <= 0) break;
				Container chest = ct.inventory();
				boolean modified = false;
				for (int s = 0; s < chest.getContainerSize() && rem > 0; s++) {
					ItemStack stack = chest.getItem(s);
					if (!stack.isEmpty() && stack.is(targetItem) && !stack.has(DataComponents.CUSTOM_NAME)) {
						int take = Math.min(rem, stack.getCount());
						stack.shrink(take);
						if (stack.isEmpty()) {
							chest.setItem(s, ItemStack.EMPTY);
						}
						rem -= take;
						modified = true;
					}
				}
				if (modified) {
					chest.setChanged();
				}
			}
		}

		if (rem > 0) {
			job.exhaustedMinNeedThisTick.merge(targetItem, count, Math::min);
			return false;
		}
		return true;
	}

	private static int countInPlayerInventory(Inventory inv, Item targetItem) {
		int available = 0;
		for (int i = 0; i <= Inventory.SLOT_OFFHAND; i++) {
			if (i >= 36 && i < Inventory.SLOT_OFFHAND) continue;
			ItemStack s = inv.getItem(i);
			if (!s.isEmpty() && s.is(targetItem) && !s.has(DataComponents.CUSTOM_NAME)) {
				available += s.getCount();
			}
		}
		return available;
	}

	private static boolean isLowerOrFootHalf(BlockState state) {
		if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
				&& state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER) {
			return true;
		}
		return state.hasProperty(BlockStateProperties.BED_PART) && state.getValue(BlockStateProperties.BED_PART) == BedPart.FOOT;
	}

	private static boolean isUpperOrHeadHalf(BlockState state) {
		if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
				&& state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
			return true;
		}
		return state.hasProperty(BlockStateProperties.BED_PART) && state.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD;
	}

	private static long resolvePartnerPosLong(BlockPos pos, BlockState upperOrHead) {
		if (upperOrHead.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
			return pos.below().asLong();
		}
		if (upperOrHead.hasProperty(BlockStateProperties.BED_PART) && upperOrHead.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
			Direction facing = upperOrHead.getValue(BlockStateProperties.HORIZONTAL_FACING);
			return pos.relative(facing.getOpposite()).asLong();
		}
		return pos.below().asLong();
	}

	private static boolean isUnbreakableOrProtected(ServerLevel world, BlockPos pos, BlockState existing) {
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
			if (be instanceof Container inv && !inv.isEmpty()) {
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

	public static String undoLastBuild(ServerPlayer player) {
		if (ACTIVE_JOBS.containsKey(player.getUUID())) {
			return "Cancel or finish active construction before Undo!";
		}
		Deque<UndoSnapshot> stack = UNDO_STACKS.get(player.getUUID());
		if (stack == null || stack.isEmpty()) {
			return "No recent build to undo.";
		}

		UndoSnapshot snap = stack.pop();
		MinecraftServer server = McCompat.server(player);
		ServerLevel targetWorld = server != null ? server.getLevel(snap.dimension) : null;
		if (targetWorld == null) {
			return "Target world is unavailable.";
		}

		List<Map.Entry<Long, BlockState>> entries = new ArrayList<>(snap.previousStates.entrySet());
		BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
		for (int i = entries.size() - 1; i >= 0; i--) {
			Map.Entry<Long, BlockState> e = entries.get(i);
			mpos.set(e.getKey());
			if (targetWorld.isInWorldBounds(mpos)) {
				BlockState cur = targetWorld.getBlockState(mpos);
				if (isUnbreakableOrProtected(targetWorld, mpos, cur)) {
					continue;
				}
				targetWorld.setBlock(mpos, e.getValue(), PLACE_FLAGS);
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
			int maxStack = Math.max(1, item.getDefaultMaxStackSize());
			while (rem > 0) {
				int batch = Math.min(rem, maxStack);
				ItemStack refund = new ItemStack(item, batch);
				player.getInventory().add(refund);
				if (!refund.isEmpty()) {
					int toBp = VoidBackpackFeature.insertIntoBackpack(server, player.getUUID(), refund, 0);
					if (toBp > 0) refundedToBp = true;
				}
				if (!refund.isEmpty()) {
					player.drop(refund, false);
				}
				rem -= batch;
			}
		}
		player.inventoryMenu.broadcastChanges();
		if (refundedToBp) {
			VoidNetworking.sendVoidBackpackSync(player, false, "", true);
		}

		McCompat.world(player).playSound(null, player.blockPosition(),
				SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.8F, 1.15F);
		if (refundedTotal > 0) {
			return "Undid " + snap.structureName + " & refunded " + refundedTotal + " items!";
		}
		return "Undid " + snap.structureName + " (" + entries.size() + " blocks restored)!";
	}

	public static JsonObject buildBuilderJson(ServerPlayer player, PlayerProfile profile) {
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

		PreviewSession ps = PREVIEWS.get(player.getUUID());
		if (ps != null) {
			o.addProperty("previewActive", true);
			o.addProperty("previewDim", ps.dimension.identifier().toString());
			o.addProperty("previewX", ps.anchor.getX());
			o.addProperty("previewY", ps.anchor.getY());
			o.addProperty("previewZ", ps.anchor.getZ());
			o.addProperty("previewRot", ps.rotation);
		} else {
			o.addProperty("previewActive", false);
		}

		ScanSession sc = SCANS.get(player.getUUID());
		if (sc != null && (sc.pos1 != null || sc.pos2 != null || sc.entrance != null)) {
			o.addProperty("scanActive", true);
			o.addProperty("scanDim", sc.dimension.identifier().toString());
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
			o.addProperty("scanFacing", (sc.entranceFacing != null ? sc.entranceFacing : Direction.NORTH).getSerializedName());
		} else {
			o.addProperty("scanActive", false);
		}

		ActiveBuildJob job = ACTIVE_JOBS.get(player.getUUID());
		if (job != null) {
			o.addProperty("buildingActive", true);
			o.addProperty("buildingStructureId", job.entry.id);
			o.addProperty("buildingDim", job.world.dimension().identifier().toString());
			o.addProperty("buildingX", job.origin.getX());
			o.addProperty("buildingY", job.origin.getY());
			o.addProperty("buildingZ", job.origin.getZ());
			o.addProperty("buildingRot", job.rotation);
			o.addProperty("buildingLayer", job.currentLayer);
			o.addProperty("buildingTotalLayers", job.solidLayers.length);
		} else {
			o.addProperty("buildingActive", false);
		}

		Deque<UndoSnapshot> stack = UNDO_STACKS.get(player.getUUID());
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
