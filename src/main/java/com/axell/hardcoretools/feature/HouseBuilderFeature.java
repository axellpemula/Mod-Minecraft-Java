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
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.axell.hardcoretools.builder.HouseBuilderCatalog;
import com.axell.hardcoretools.builder.HouseBuilderCatalog.StructureEntry;
import com.axell.hardcoretools.item.HardcoreItems;
import com.axell.hardcoretools.network.HardcoreNetworking;
import com.axell.hardcoretools.state.HardcoreStateManager;
import com.axell.hardcoretools.state.PlayerProfile;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

public final class HouseBuilderFeature {
	private static final int MAX_UNDO_HISTORY = 3;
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

	private record CellOp(long posLong, int stateId) {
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
		final boolean clearAir;
		final boolean spawnParticles;
		final int speed;

		final List<CellOp>[] solidLayers;
		final List<CellOp> deferredOps;
		final List<Long> connectPositions;

		final LinkedHashMap<Long, BlockState> recordedPrevious = new LinkedHashMap<>();
		final Map<Item, Integer> consumedItems = new LinkedHashMap<>();
		final Set<Long> paidLowerOrFootPositions = new HashSet<>();

		int currentLayer = 0;
		int cursorInLayer = 0;
		int tickWait = 0;
		int placedCount = 0;
		int skippedMissingCount = 0;
		int lastSyncedLayer = -1;

		@SuppressWarnings("unchecked")
		ActiveBuildJob(
				UUID playerUuid,
				ServerWorld world,
				StructureEntry entry,
				BlockPos origin,
				int rotation,
				boolean consumeInventory,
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
							}
							if (needsConn) {
								connectPositions.add(pLong);
							}
						}
					}
				}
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
	private static final Map<UUID, ActiveBuildJob> ACTIVE_JOBS = new HashMap<>();
	private static final Map<UUID, Deque<UndoSnapshot>> UNDO_STACKS = new HashMap<>();

	private HouseBuilderFeature() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(HouseBuilderFeature::onServerTick);
	}

	public static void onPlayerDisconnect(UUID uuid) {
		PREVIEWS.remove(uuid);
	}

	public static void clearAll() {
		PREVIEWS.clear();
		ACTIVE_JOBS.clear();
		UNDO_STACKS.clear();
	}

	public static PreviewSession getPreview(UUID uuid) {
		return PREVIEWS.get(uuid);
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
						.append(Text.literal(" (" + rx + "x" + ry + "x" + rz + " · " + rot + "°) ").formatted(Formatting.GRAY))
						.append(Text.literal("Right-Click Air or Sneak+Use to Build").formatted(Formatting.GOLD)),
				true
		);
		HardcoreNetworking.sendSyncState(player, "", true);
	}

	public static String handleAction(ServerPlayerEntity player, PlayerProfile profile, String action, JsonObject obj) {
		MinecraftServer server = player.getEntityWorld().getServer();
		return switch (action) {
			case "builder_open_screen" -> {
				HardcoreNetworking.sendOpenBuilderScreen(player);
				yield "";
			}
			case "builder_claim_wand" -> claimBuilderWand(player);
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
				yield profile.builderConsumeInventory
						? "Block Source: Player Inventory"
						: "Block Source: Free & Infinite";
			}
			case "builder_set_source" -> {
				profile.builderConsumeInventory = getBool(obj, "inventory", false);
				HardcoreStateManager.save(server);
				yield profile.builderConsumeInventory
						? "Block Source: Player Inventory"
						: "Block Source: Free & Infinite";
			}
			case "builder_set_speed" -> {
				profile.builderSpeed = Math.max(1, Math.min(6, getInt(obj, "value", profile.builderSpeed)));
				HardcoreStateManager.save(server);
				String label = profile.builderSpeed >= 6 ? "Instant" : ("x" + profile.builderSpeed);
				yield "Build Speed: " + label;
			}
			case "builder_toggle_particles" -> {
				profile.builderParticles = !profile.builderParticles;
				HardcoreStateManager.save(server);
				yield "Build Particles: " + (profile.builderParticles ? "ON" : "OFF");
			}
			case "builder_toggle_clear_air" -> {
				profile.builderClearAir = !profile.builderClearAir;
				HardcoreStateManager.save(server);
				yield "Clear Interior Terrain: " + (profile.builderClearAir ? "ON" : "OFF");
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
				yield "Preview anchored in front of you (" + front.getX() + ", " + front.getY() + ", " + front.getZ() + ")";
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
				yield "Cleared 3D Preview";
			}
			case "builder_confirm_build" -> startBuild(player, profile);
			case "builder_cancel_build" -> cancelActiveBuild(player);
			case "builder_undo" -> undoLastBuild(player);
			default -> "";
		};
	}

	public static String claimBuilderWand(ServerPlayerEntity player) {
		PlayerInventory inv = player.getInventory();
		for (int i = 0; i <= PlayerInventory.OFF_HAND_SLOT; i++) {
			if (inv.getStack(i).isOf(HardcoreItems.BUILDER_WAND)) {
				player.getEntityWorld().playSound(null, player.getBlockPos(),
						SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.7F, 1.2F);
				return "Builder Wand is already in your bag!";
			}
		}
		ItemStack wand = new ItemStack(HardcoreItems.BUILDER_WAND);
		if (!inv.insertStack(wand)) {
			player.dropItem(wand, false);
		}
		player.getEntityWorld().playSound(null, player.getBlockPos(),
				SoundEvents.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.PLAYERS, 0.9F, 1.25F);
		return "Received Builder Wand! Right-Click ground to preview or Air to open Studio.";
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
				profile.builderClearAir,
				profile.builderParticles,
				profile.builderSpeed
		);

		if (profile.builderSpeed >= 6) {
			// Instant build!
			for (int y = 0; y < job.solidLayers.length; y++) {
				List<CellOp> ops = job.solidLayers[y];
				for (CellOp op : ops) {
					executeCellOp(job, player, op);
				}
			}
			finalizeBuildJob(job, player);
			if (job.placedCount == 0 && job.skippedMissingCount > 0) {
				return "Need matching blocks in Inventory (0 placed) or switch to Free Mode!";
			}
			if (job.skippedMissingCount > 0) {
				return "Built " + job.placedCount + " blocks from Bag (" + job.skippedMissingCount + " missing skipped)";
			}
			return "Built " + entry.nameEn + " (" + job.placedCount + " blocks)!";
		}

		ACTIVE_JOBS.put(player.getUuid(), job);
		world.playSound(null, origin, SoundEvents.BLOCK_ANVIL_USE, SoundCategory.BLOCKS, 0.65F, 1.35F);
		return "Building " + entry.nameEn + "...";
	}

	private static String cancelActiveBuild(ServerPlayerEntity player) {
		ActiveBuildJob removed = ACTIVE_JOBS.remove(player.getUuid());
		if (removed == null) {
			return "No active construction right now.";
		}
		if (!removed.recordedPrevious.isEmpty()) {
			pushUndoSnapshot(player.getUuid(), new UndoSnapshot(
					removed.world.getRegistryKey(),
					removed.entry.nameEn + " (Partial)",
					removed.recordedPrevious,
					removed.consumedItems
			));
		}
		return "Stopped active construction (use Undo to restore terrain).";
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
				// Pause until player is online if inventory blocks are needed
				continue;
			}

			if (job.tickWait > 0) {
				job.tickWait--;
				continue;
			}

			int blockBudget = switch (job.speed) {
				case 1 -> 240;
				case 2 -> 480;
				case 3 -> 900;
				case 4 -> 1800;
				default -> 3600;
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
							? ("✦ Built " + job.entry.nameEn + ": " + job.placedCount + " blocks (" + job.skippedMissingCount + " missing in bag)")
							: ("✦ Build Complete: " + job.entry.nameEn + "!");
					HardcoreNetworking.sendSyncState(player, msg, job.placedCount > 0 || job.skippedMissingCount == 0);
				}
			} else if (finishedLayer && player != null && job.currentLayer != job.lastSyncedLayer) {
				job.lastSyncedLayer = job.currentLayer;
				HardcoreNetworking.sendSyncState(player, "", true);
			}
		}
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

		if (!job.recordedPrevious.isEmpty()) {
			pushUndoSnapshot(job.playerUuid, new UndoSnapshot(
					job.world.getRegistryKey(),
					job.entry.nameEn,
					job.recordedPrevious,
					job.consumedItems
			));
			// Clear preview once successfully built so the finished real house shines cleanly!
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
		BlockPos pos = BlockPos.fromLong(op.posLong());
		if (!job.world.isInBuildLimit(pos)) {
			return;
		}
		BlockState existing = job.world.getBlockState(pos);
		if (isUnbreakableOrProtected(job.world, pos, existing)) {
			return;
		}

		BlockState target = HouseBuilderCatalog.getRotatedState(op.stateId(), job.rotation);
		if (existing.equals(target)) {
			if (isLowerOrFootHalf(target)) {
				job.paidLowerOrFootPositions.add(op.posLong());
			}
			return;
		}

		// Inventory Mode consumption & multi-block partner check
		if (job.consumeInventory && op.stateId() > 0) {
			if (isUpperOrHeadHalf(target)) {
				long partnerLong = resolvePartnerPosLong(pos, target);
				if (!job.paidLowerOrFootPositions.contains(partnerLong)) {
					job.skippedMissingCount++;
					return;
				}
			} else {
				Item reqItem = HouseBuilderCatalog.getRequiredItem(op.stateId());
				int mult = HouseBuilderCatalog.getRequiredItemMultiplier(op.stateId());
				if (reqItem != null && reqItem != Items.AIR && mult > 0) {
					if (player == null || !tryConsumeFromInventory(player.getInventory(), reqItem, mult)) {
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

		job.recordedPrevious.putIfAbsent(op.posLong(), existing);
		job.world.setBlockState(pos, target, PLACE_FLAGS);
		if (!target.isAir()) {
			job.placedCount++;
		}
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
		// Never wipe a non-empty storage container in the player's world!
		if (existing.hasBlockEntity()) {
			BlockEntity be = world.getBlockEntity(pos);
			if (be instanceof Inventory inv && !inv.isEmpty()) {
				return true;
			}
		}
		return false;
	}

	private static boolean tryConsumeFromInventory(PlayerInventory inv, Item targetItem, int count) {
		int available = 0;
		for (int i = 0; i <= PlayerInventory.OFF_HAND_SLOT; i++) {
			if (i >= 36 && i < PlayerInventory.OFF_HAND_SLOT) continue;
			ItemStack s = inv.getStack(i);
			if (!s.isEmpty() && s.isOf(targetItem)) {
				available += s.getCount();
				if (available >= count) break;
			}
		}
		if (available < count) {
			return false;
		}
		int rem = count;
		for (int i = 0; i <= PlayerInventory.OFF_HAND_SLOT && rem > 0; i++) {
			if (i >= 36 && i < PlayerInventory.OFF_HAND_SLOT) continue;
			ItemStack s = inv.getStack(i);
			if (!s.isEmpty() && s.isOf(targetItem)) {
				int take = Math.min(rem, s.getCount());
				s.decrement(take);
				rem -= take;
			}
		}
		return true;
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

		// Restore in reverse placement order so attachments/upper blocks clear before ground/walls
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

		// Refund any items consumed from Player Inventory!
		int refundedTotal = 0;
		for (Map.Entry<Item, Integer> ce : snap.consumedItems.entrySet()) {
			Item item = ce.getKey();
			int rem = ce.getValue();
			if (item == null || item == Items.AIR || rem <= 0) continue;
			refundedTotal += rem;
			int maxStack = Math.max(1, item.getMaxCount());
			while (rem > 0) {
				int batch = Math.min(rem, maxStack);
				ItemStack refund = new ItemStack(item, batch);
				if (!player.getInventory().insertStack(refund)) {
					player.dropItem(refund, false);
				}
				rem -= batch;
			}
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
		o.addProperty("speed", profile.builderSpeed);
		o.addProperty("particles", profile.builderParticles);
		o.addProperty("clearAir", profile.builderClearAir);
		o.addProperty("rotation", profile.builderRotation);
		o.addProperty("hasWand", hasBuilderWand(player));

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
