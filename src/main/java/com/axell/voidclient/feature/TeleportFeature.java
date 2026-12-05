package com.axell.voidclient.feature;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.network.VoidNetworking;
import com.axell.voidclient.state.PlayerProfile;
import com.axell.voidclient.state.VoidStateManager;
import com.axell.voidclient.state.WaypointEntry;
import com.mojang.datafixers.util.Pair;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

public final class TeleportFeature {
	// Structures that generate underground or as enclosed dungeons where landing INSIDE the structure is preferred
	private static final Set<String> INTERIOR_STRUCTURES = Set.of(
			"trial_chambers",
			"ancient_city",
			"stronghold",
			"mineshaft",
			"mineshaft_mesa",
			"fortress",
			"bastion_remnant",
			"end_city",
			"mansion"
	);

	private TeleportFeature() {
	}

	private static MinecraftServer getServer(ServerPlayer player) {
		return McCompat.server(player);
	}

	private static void teleportPlayer(ServerPlayer player, ServerLevel world, double x, double y, double z, float yaw, float pitch) {
		player.fallDistance = 0.0;
		player.teleportTo(world, x, y, z, Set.of(), yaw, pitch, false);
	}

	public static void recordBackLocation(ServerPlayer player, String label) {
		PlayerProfile profile = VoidStateManager.getProfile(player);
		String dim = McCompat.world(player).dimension().identifier().toString();
		profile.lastTeleportOrigin = new WaypointEntry(
				"back",
				label == null || label.isBlank() ? "Previous Position" : label,
				dim,
				Math.round(player.getX() * 10.0) / 10.0,
				Math.round(player.getY() * 10.0) / 10.0,
				Math.round(player.getZ() * 10.0) / 10.0,
				player.getYRot(),
				player.getXRot(),
				0xFFFFBC3B
		);
		VoidStateManager.save(getServer(player));
	}

	public static WaypointEntry teleportBack(ServerPlayer player) {
		PlayerProfile profile = VoidStateManager.getProfile(player);
		WaypointEntry target = profile.lastTeleportOrigin;
		if (target == null) {
			return null;
		}
		MinecraftServer server = getServer(player);
		ServerLevel targetWorld = resolveWorld(server, target.dimension);
		if (targetWorld == null) {
			return null;
		}

		// Swap current position into lastTeleportOrigin so player can ping-pong Base <-> Dungeon effortlessly
		String curDim = McCompat.world(player).dimension().identifier().toString();
		WaypointEntry previousCurrent = new WaypointEntry(
				"back",
				"Before /back",
				curDim,
				Math.round(player.getX() * 10.0) / 10.0,
				Math.round(player.getY() * 10.0) / 10.0,
				Math.round(player.getZ() * 10.0) / 10.0,
				player.getYRot(),
				player.getXRot(),
				0xFFFFBC3B
		);
		profile.lastTeleportOrigin = previousCurrent;
		VoidStateManager.save(server);

		teleportPlayer(player, targetWorld, target.x, target.y, target.z, target.yaw, target.pitch);
		playTeleportSound(player);
		return target;
	}

	public static String teleportToPlayer(ServerPlayer player, String targetName) {
		MinecraftServer server = getServer(player);
		if (server == null) return null;
		ServerPlayer target = server.getPlayerList().getPlayerByName(targetName);
		if (target == null) {
			return null;
		}
		recordBackLocation(player, "Before TP to " + target.getName().getString());
		teleportPlayer(
				player,
				McCompat.world(target),
				target.getX(),
				target.getY(),
				target.getZ(),
				target.getYRot(),
				target.getXRot()
		);
		playTeleportSound(player);
		return target.getName().getString();
	}

	public static boolean teleportToCoords(ServerPlayer player, String dimensionId, double x, double y, double z) {
		ServerLevel targetWorld = resolveWorld(getServer(player), dimensionId);
		if (targetWorld == null) {
			targetWorld = McCompat.world(player);
		}
		recordBackLocation(player, "Before Coords TP");
		teleportPlayer(player, targetWorld, x, y, z, player.getYRot(), player.getXRot());
		playTeleportSound(player);
		return true;
	}

	public static BlockPos locateAndTeleportBiome(ServerPlayer player, String biomeId, boolean autoTeleport) {
		Identifier id = Identifier.tryParse(biomeId);
		if (id == null) return null;

		ServerLevel targetWorld = pickDimensionForTarget(player, id.getPath());
		BlockPos searchOrigin = getScaledOrigin(player, targetWorld);

		Pair<BlockPos, Holder<Biome>> found = targetWorld.findClosestBiome3d(
				entry -> entry.is(id),
				searchOrigin,
				6400,
				32,
				64
		);
		if (found == null) {
			return null;
		}
		BlockPos foundPos = found.getFirst();
		BlockPos safePos = findSafeLandingPos(targetWorld, foundPos.getX(), foundPos.getZ());
		if (autoTeleport) {
			recordBackLocation(player, "Before " + id.getPath());
			teleportPlayer(player, targetWorld, safePos.getX() + 0.5, safePos.getY(), safePos.getZ() + 0.5, player.getYRot(), player.getXRot());
			playTeleportSound(player);
		}
		return safePos;
	}

	public static BlockPos locateAndTeleportStructure(ServerPlayer player, String structureId, boolean autoTeleport) {
		Identifier id = Identifier.tryParse(structureId);
		if (id == null) return null;

		ServerLevel targetWorld = pickDimensionForStructure(player, id.getPath());
		Registry<Structure> structureRegistry = getServer(player).registryAccess().lookupOrThrow(Registries.STRUCTURE);
		Holder.Reference<Structure> entry = structureRegistry.get(id).orElse(null);
		if (entry == null) {
			return null;
		}

		BlockPos searchOrigin = getScaledOrigin(player, targetWorld);
		Pair<BlockPos, Holder<Structure>> found = targetWorld.getChunkSource().getGenerator().findNearestMapStructure(
				targetWorld,
				HolderSet.direct(entry),
				searchOrigin,
				100,
				false
		);
		if (found == null) {
			return null;
		}

		BlockPos foundPos = found.getFirst();
		StructureLanding landing = findSmartStructureLanding(targetWorld, entry.value(), id.getPath(), foundPos);
		BlockPos safePos = landing.feetPos();
		if (autoTeleport) {
			recordBackLocation(player, "Before " + id.getPath());
			float targetYaw = player.getYRot();
			float targetPitch = player.getXRot();
			if (landing.focalPos() != null && !landing.focalPos().equals(safePos)) {
				double dx = (landing.focalPos().getX() + 0.5D) - (safePos.getX() + 0.5D);
				double dz = (landing.focalPos().getZ() + 0.5D) - (safePos.getZ() + 0.5D);
				if (Math.abs(dx) > 0.01D || Math.abs(dz) > 0.01D) {
					targetYaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
					targetPitch = 8.0F;
				}
			}
			teleportPlayer(player, targetWorld, safePos.getX() + 0.5, safePos.getY(), safePos.getZ() + 0.5, targetYaw, targetPitch);
			playTeleportSound(player);
		}
		return safePos;
	}

	private record StructureLanding(BlockPos feetPos, BlockPos focalPos) {
	}

	private static StructureLanding findSmartStructureLanding(ServerLevel world, Structure structure, String path, BlockPos locatedPos) {
		ChunkAccess originChunk = world.getChunk(locatedPos.getX() >> 4, locatedPos.getZ() >> 4);
		StructureStart start = originChunk.getAllStarts().get(structure);
		if (start == null || !start.isValid()) {
			start = world.structureManager().getStructureAt(locatedPos, structure);
		}

		// Special case: Buried Treasure -> pinpoint exact buried Chest X/Z so digging straight down hits it immediately
		if (path.equals("buried_treasure")) {
			BoundingBox treasureArea = (start != null && start.isValid())
					? start.getBoundingBox()
					: new BoundingBox(locatedPos.getX() - 12, world.getMinY() + 8, locatedPos.getZ() - 12,
							locatedPos.getX() + 12, world.getMaxY() - 4, locatedPos.getZ() + 12);
			BlockPos chestPos = findAnchorBlockInBox(world, treasureArea, List.of(Blocks.CHEST));
			if (chestPos != null) {
				BlockPos surface = findSafeLandingPos(world, chestPos.getX(), chestPos.getZ());
				return new StructureLanding(surface, chestPos);
			}
		}

		List<Block> primaryCoreBlocks = getPrimaryCoreBlocks(path);
		List<Block> secondaryCoreBlocks = getSecondaryCoreBlocks(path);

		if (start != null && start.isValid()) {
			List<StructurePiece> orderedPieces = prioritizePiecesForCore(start.getPieces(), path);
			int scanLimit = path.equals("stronghold") || path.equals("fortress") || path.equals("end_city")
					? orderedPieces.size()
					: Math.min(orderedPieces.size(), 18);

			if (!primaryCoreBlocks.isEmpty()) {
				int checkedChunksPieces = 0;
				for (int i = 0; i < scanLimit && checkedChunksPieces < 14; i++) {
					StructurePiece piece = orderedPieces.get(i);
					checkedChunksPieces++;
					StructureLanding hit = scanPieceForCoreAnchor(world, piece.getBoundingBox(), primaryCoreBlocks);
					if (hit != null) {
						return hit;
					}
				}
			}

			if (!secondaryCoreBlocks.isEmpty()) {
				for (int i = 0; i < Math.min(scanLimit, 12); i++) {
					StructureLanding hit = scanPieceForCoreAnchor(world, orderedPieces.get(i).getBoundingBox(), secondaryCoreBlocks);
					if (hit != null) {
						return hit;
					}
				}
			}

			boolean preferInterior = INTERIOR_STRUCTURES.contains(path)
					|| path.equals("desert_pyramid")
					|| path.equals("jungle_pyramid")
					|| path.equals("igloo")
					|| path.equals("swamp_hut")
					|| path.equals("pillager_outpost")
					|| world.dimensionType().hasCeiling()
					|| world.dimension().equals(Level.NETHER);

			if (preferInterior) {
				for (int i = 0; i < Math.min(orderedPieces.size(), 10); i++) {
					BlockPos inside = scanPieceForDryRoom(world, orderedPieces.get(i).getBoundingBox());
					if (inside != null) {
						return new StructureLanding(inside, orderedPieces.get(i).getBoundingBox().getCenter());
					}
				}
				BlockPos fallbackInside = scanPieceForDryRoom(world, start.getBoundingBox());
				if (fallbackInside != null) {
					return new StructureLanding(fallbackInside, start.getBoundingBox().getCenter());
				}
			} else {
				BoundingBox firstBox = orderedPieces.get(0).getBoundingBox();
				BlockPos center = firstBox.getCenter();
				if (path.equals("monument")) {
					for (int i = 0; i < Math.min(orderedPieces.size(), 6); i++) {
						BlockPos dryRoom = scanPieceForDryRoom(world, orderedPieces.get(i).getBoundingBox());
						if (dryRoom != null) return new StructureLanding(dryRoom, center);
					}
				}
				return new StructureLanding(findSafeLandingPos(world, center.getX(), center.getZ()), center);
			}
		}

		if (path.equals("ancient_city")) {
			BlockPos underground = scanColumnBandForDryRoom(world, locatedPos.getX(), locatedPos.getZ(), -52, -20);
			if (underground != null) return new StructureLanding(underground, null);
		} else if (path.equals("trial_chambers")) {
			BlockPos underground = scanColumnBandForDryRoom(world, locatedPos.getX(), locatedPos.getZ(), -42, -5);
			if (underground != null) return new StructureLanding(underground, null);
		} else if (path.equals("stronghold")) {
			BlockPos underground = scanColumnBandForDryRoom(world, locatedPos.getX(), locatedPos.getZ(), -32, 48);
			if (underground != null) return new StructureLanding(underground, null);
		}

		return new StructureLanding(findSafeLandingPos(world, locatedPos.getX(), locatedPos.getZ()), null);
	}

	private static List<StructurePiece> prioritizePiecesForCore(List<StructurePiece> rawPieces, String path) {
		List<StructurePiece> sorted = new ArrayList<>(rawPieces);
		sorted.sort(Comparator.comparingInt((StructurePiece p) -> piecePriorityScore(p, path)).reversed());
		return sorted;
	}

	private static int piecePriorityScore(StructurePiece piece, String path) {
		Identifier typeId = BuiltInRegistries.STRUCTURE_PIECE.getKey(piece.getType());
		String typePath = typeId == null ? "" : typeId.getPath();
		BoundingBox b = piece.getBoundingBox();
		int area = Math.max(1, (b.maxX() - b.minX() + 1) * (b.maxZ() - b.minZ() + 1));
		int height = Math.max(1, b.maxY() - b.minY() + 1);

		if (path.equals("stronghold")) {
			if (typePath.equals("shpr")) return 1_000_000;
			if (typePath.equals("shli")) return 50_000;
			return area;
		}
		if (path.equals("fortress")) {
			if (typePath.equals("nebs")) return 1_000_000;
			if (typePath.equals("nesc")) return 500_000;
			return area;
		}
		if (path.equals("end_city")) {
			return (b.minY() * 200) + area;
		}
		if (path.equals("igloo")) {
			return -b.minY() * 1000 + height * 20;
		}
		if (path.equals("pillager_outpost")) {
			return b.maxY() * 500 + area;
		}
		return area * Math.min(24, height);
	}

	private static List<Block> getPrimaryCoreBlocks(String path) {
		if (path.equals("stronghold")) return List.of(Blocks.END_PORTAL_FRAME);
		if (path.equals("end_city")) return List.of(Blocks.BREWING_STAND);
		if (path.equals("trial_chambers")) return List.of(Blocks.VAULT);
		if (path.equals("ancient_city")) return List.of(Blocks.REINFORCED_DEEPSLATE);
		if (path.equals("fortress")) return List.of(Blocks.SPAWNER);
		if (path.equals("bastion_remnant")) return List.of(Blocks.GOLD_BLOCK);
		if (path.equals("mansion")) return List.of(Blocks.CHEST, Blocks.DIAMOND_BLOCK, Blocks.LAPIS_BLOCK);
		if (path.equals("desert_pyramid")) return List.of(Blocks.BLUE_TERRACOTTA);
		if (path.equals("jungle_pyramid")) return List.of(Blocks.CHEST, Blocks.LEVER);
		if (path.equals("igloo")) return List.of(Blocks.BREWING_STAND, Blocks.CAULDRON);
		if (path.equals("pillager_outpost")) return List.of(Blocks.CHEST);
		if (path.startsWith("village_")) return List.of(Blocks.BELL);
		if (path.equals("swamp_hut")) return List.of(Blocks.CAULDRON, Blocks.CRAFTING_TABLE);
		if (path.equals("shipwreck")) return List.of(Blocks.CHEST);
		return List.of();
	}

	private static List<Block> getSecondaryCoreBlocks(String path) {
		if (path.equals("end_city")) return List.of(Blocks.ENDER_CHEST, Blocks.CHEST);
		if (path.equals("trial_chambers")) return List.of(Blocks.TRIAL_SPAWNER);
		if (path.equals("fortress")) return List.of(Blocks.NETHER_WART, Blocks.CHEST);
		if (path.equals("bastion_remnant")) return List.of(Blocks.CHEST, Blocks.GILDED_BLACKSTONE);
		if (path.equals("ancient_city")) return List.of(Blocks.CHEST);
		return List.of();
	}

	private static StructureLanding scanPieceForCoreAnchor(ServerLevel world, BoundingBox box, List<Block> targetBlocks) {
		BlockPos anchor = findAnchorBlockInBox(world, box, targetBlocks);
		if (anchor == null) {
			return null;
		}
		for (int r = 1; r <= 5; r++) {
			for (int dy = 0; dy >= -2; dy--) {
				for (int dx = -r; dx <= r; dx++) {
					for (int dz = -r; dz <= r; dz++) {
						if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
						BlockPos candidate = anchor.offset(dx, dy, dz);
						world.getChunk(candidate.getX() >> 4, candidate.getZ() >> 4);
						if (isDryBreathableRoom(world, candidate)) {
							return new StructureLanding(candidate, anchor);
						}
					}
				}
			}
			for (int dy = 1; dy <= 2; dy++) {
				for (int dx = -r; dx <= r; dx++) {
					for (int dz = -r; dz <= r; dz++) {
						if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
						BlockPos candidate = anchor.offset(dx, dy, dz);
						world.getChunk(candidate.getX() >> 4, candidate.getZ() >> 4);
						if (isDryBreathableRoom(world, candidate)) {
							return new StructureLanding(candidate, anchor);
						}
					}
				}
			}
		}
		if (isDryBreathableRoom(world, anchor.above())) {
			return new StructureLanding(anchor.above(), anchor);
		}
		return null;
	}

	private static BlockPos findAnchorBlockInBox(ServerLevel world, BoundingBox box, List<Block> targets) {
		int minX = box.minX();
		int maxX = box.maxX();
		int minZ = box.minZ();
		int maxZ = box.maxZ();
		int minY = Math.max(world.getMinY() + 1, box.minY());
		int maxY = Math.min(world.getMaxY() - 1, box.maxY());

		for (int cx = (minX >> 4); cx <= (maxX >> 4); cx++) {
			for (int cz = (minZ >> 4); cz <= (maxZ >> 4); cz++) {
				world.getChunk(cx, cz);
			}
		}

		for (Block preferred : targets) {
			for (int y = maxY; y >= minY; y--) {
				for (int x = minX; x <= maxX; x++) {
					for (int z = minZ; z <= maxZ; z++) {
						if (world.getBlockState(new BlockPos(x, y, z)).is(preferred)) {
							return new BlockPos(x, y, z);
						}
					}
				}
			}
		}
		return null;
	}

	private static BlockPos scanPieceForDryRoom(ServerLevel world, BoundingBox box) {
		BlockPos center = box.getCenter();
		int cx = center.getX();
		int cz = center.getZ();
		int minY = Math.max(world.getMinY() + 1, box.minY());
		int maxY = Math.min(world.getMaxY() - 2, box.maxY());

		world.getChunk(cx >> 4, cz >> 4);

		int maxRadius = Math.min(10, Math.max(box.maxX() - cx, box.maxZ() - cz));
		for (int r = 0; r <= maxRadius; r++) {
			for (int dx = -r; dx <= r; dx++) {
				for (int dz = -r; dz <= r; dz++) {
					if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
					int x = cx + dx;
					int z = cz + dz;
					if (x < box.minX() || x > box.maxX() || z < box.minZ() || z > box.maxZ()) continue;
					world.getChunk(x >> 4, z >> 4);

					for (int y = minY + 1; y <= maxY; y++) {
						BlockPos feet = new BlockPos(x, y, z);
						if (isDryBreathableRoom(world, feet)) {
							return feet;
						}
					}
				}
			}
		}
		return null;
	}

	private static BlockPos scanColumnBandForDryRoom(ServerLevel world, int cx, int cz, int minY, int maxY) {
		for (int r = 0; r <= 12; r += 2) {
			for (int dx = -r; dx <= r; dx += 2) {
				for (int dz = -r; dz <= r; dz += 2) {
					if (r > 0 && Math.abs(dx) != r && Math.abs(dz) != r) continue;
					int x = cx + dx;
					int z = cz + dz;
					world.getChunk(x >> 4, z >> 4);
					for (int y = minY; y <= maxY; y++) {
						BlockPos feet = new BlockPos(x, y, z);
						if (isDryBreathableRoom(world, feet)) {
							return feet;
						}
					}
				}
			}
		}
		return null;
	}

	private static boolean isDryBreathableRoom(ServerLevel world, BlockPos feet) {
		BlockState floor = world.getBlockState(feet.below());
		BlockState lower = world.getBlockState(feet);
		BlockState upper = world.getBlockState(feet.above());
		if (!isSafeFloor(floor) || floor.is(Blocks.BEDROCK) || floor.is(Blocks.SCULK_SHRIEKER)
				|| floor.is(Blocks.SCULK_SENSOR) || floor.is(Blocks.TNT) || floor.is(Blocks.SPAWNER)) {
			return false;
		}
		if (lower.is(Blocks.STONE_PRESSURE_PLATE) || lower.is(Blocks.OAK_PRESSURE_PLATE) || lower.is(Blocks.TRIPWIRE)) {
			return false;
		}
		if (!lower.getFluidState().isEmpty() || !upper.getFluidState().isEmpty()) {
			return false;
		}
		return isPassableSafe(lower) && isPassableSafe(upper);
	}

	public static void register() {
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
			if (entity instanceof ServerPlayer player) {
				recordDeathLocationAndWaypoint(player);
			}
		});
	}

	public static void recordDeathLocationAndWaypoint(ServerPlayer player) {
		MinecraftServer server = getServer(player);
		if (server == null) return;
		PlayerProfile profile = VoidStateManager.getProfile(player);
		String dim = McCompat.world(player).dimension().identifier().toString();
		double dx = Math.round(player.getX() * 10.0) / 10.0;
		double dy = Math.round(player.getY() * 10.0) / 10.0;
		double dz = Math.round(player.getZ() * 10.0) / 10.0;

		profile.lastTeleportOrigin = new WaypointEntry(
				"back",
				"Death Site",
				dim,
				dx,
				dy,
				dz,
				player.getYRot(),
				player.getXRot(),
				0xFFFF3B5C
		);

		if (profile.autoDeathWaypoint) {
			profile.waypoints.removeIf(wp -> wp != null && "last_death".equals(wp.id));
			if (profile.waypoints.size() >= 64) {
				profile.waypoints.remove(profile.waypoints.size() - 1);
			}
			WaypointEntry deathPin = new WaypointEntry(
					"last_death",
					"☠ Last Death",
					dim,
					dx,
					dy,
					dz,
					player.getYRot(),
					player.getXRot(),
					0xFFFF3B5C
			);
			profile.waypoints.add(0, deathPin);
		}

		profile.needsSanitize = true;
		VoidStateManager.save(server);
		VoidNetworking.sendSyncState(player, "", true);
	}

	public static WaypointEntry createWaypoint(ServerPlayer player, String name, int color) {
		PlayerProfile profile = VoidStateManager.getProfile(player);
		if (profile.waypoints.size() >= 64) {
			return null;
		}
		String cleanName = (name == null || name.isBlank()) ? ("Waypoint #" + (profile.waypoints.size() + 1)) : name.trim();
		if (cleanName.length() > 36) {
			cleanName = cleanName.substring(0, 36);
		}
		String dim = McCompat.world(player).dimension().identifier().toString();
		WaypointEntry wp = new WaypointEntry(
				UUID.randomUUID().toString().substring(0, 8),
				cleanName,
				dim,
				Math.round(player.getX() * 10.0) / 10.0,
				Math.round(player.getY() * 10.0) / 10.0,
				Math.round(player.getZ() * 10.0) / 10.0,
				player.getYRot(),
				player.getXRot(),
				color
		);
		profile.waypoints.add(wp);
		VoidStateManager.save(getServer(player));
		playTeleportSound(player);
		return wp;
	}

	public static boolean teleportToWaypoint(ServerPlayer player, String waypointId) {
		PlayerProfile profile = VoidStateManager.getProfile(player);
		for (WaypointEntry wp : profile.waypoints) {
			if (wp.id.equals(waypointId)) {
				ServerLevel world = resolveWorld(getServer(player), wp.dimension);
				if (world == null) return false;
				recordBackLocation(player, "Before WP: " + wp.name);
				teleportPlayer(player, world, wp.x, wp.y, wp.z, wp.yaw, wp.pitch);
				playTeleportSound(player);
				return true;
			}
		}
		return false;
	}

	public static boolean deleteWaypoint(ServerPlayer player, String waypointId) {
		PlayerProfile profile = VoidStateManager.getProfile(player);
		boolean removed = profile.waypoints.removeIf(wp -> wp.id.equals(waypointId));
		if (removed) {
			VoidStateManager.save(getServer(player));
		}
		return removed;
	}

	private static BlockPos getScaledOrigin(ServerPlayer player, ServerLevel targetWorld) {
		ServerLevel cur = McCompat.world(player);
		if (cur == targetWorld) {
			return player.blockPosition();
		}
		double scale = DimensionType.getTeleportationScale(cur.dimensionType(), targetWorld.dimensionType());
		return BlockPos.containing(player.getX() * scale, 64, player.getZ() * scale);
	}

	private static ServerLevel pickDimensionForTarget(ServerPlayer player, String path) {
		MinecraftServer server = getServer(player);
		if (path.contains("nether") || path.contains("crimson") || path.contains("warped") || path.contains("soul_sand") || path.contains("basalt")) {
			ServerLevel nether = server.getLevel(Level.NETHER);
			if (nether != null) return nether;
		}
		if (path.startsWith("end_") || path.equals("the_end") || path.contains("small_end")) {
			ServerLevel end = server.getLevel(Level.END);
			if (end != null) return end;
		}
		ServerLevel overworld = server.getLevel(Level.OVERWORLD);
		return overworld != null ? overworld : McCompat.world(player);
	}

	private static ServerLevel pickDimensionForStructure(ServerPlayer player, String path) {
		MinecraftServer server = getServer(player);
		if (path.equals("fortress") || path.equals("bastion_remnant") || path.equals("nether_fossil") || path.equals("ruined_portal_nether")) {
			ServerLevel nether = server.getLevel(Level.NETHER);
			if (nether != null) return nether;
		}
		if (path.equals("end_city")) {
			ServerLevel end = server.getLevel(Level.END);
			if (end != null) return end;
		}
		ServerLevel overworld = server.getLevel(Level.OVERWORLD);
		return overworld != null ? overworld : McCompat.world(player);
	}

	public static ServerLevel resolveWorld(MinecraftServer server, String dimensionId) {
		if (server == null || dimensionId == null) return null;
		Identifier id = Identifier.tryParse(dimensionId);
		if (id == null) return null;
		ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, id);
		return server.getLevel(key);
	}

	public static BlockPos findSafeLandingPos(ServerLevel world, int x, int z) {
		world.getChunk(x >> 4, z >> 4);

		if (world.dimensionType().hasCeiling() || world.dimension().equals(Level.NETHER)) {
			for (int y = 118; y >= 32; y--) {
				BlockPos floor = new BlockPos(x, y - 1, z);
				BlockPos feet = new BlockPos(x, y, z);
				BlockPos head = new BlockPos(x, y + 1, z);
				BlockState floorState = world.getBlockState(floor);
				if (isSafeFloor(floorState) && isPassableSafe(world.getBlockState(feet)) && isPassableSafe(world.getBlockState(head))) {
					return feet;
				}
			}
			BlockPos safePad = new BlockPos(x, 63, z);
			world.setBlock(safePad, Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_ALL);
			world.setBlock(safePad.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			world.setBlock(safePad.above(2), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			return safePad.above();
		}

		int topY = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		if (topY <= world.getMinY() + 1) {
			BlockPos pad = new BlockPos(x, 64, z);
			world.setBlock(pad, Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_ALL);
			return pad.above();
		}
		BlockPos floor = new BlockPos(x, topY - 1, z);
		BlockState floorState = world.getBlockState(floor);
		if (floorState.is(Blocks.LAVA) || floorState.is(Blocks.MAGMA_BLOCK) || floorState.is(Blocks.POWDER_SNOW)) {
			world.setBlock(floor, Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_ALL);
		}
		return new BlockPos(x, topY, z);
	}

	private static boolean isSafeFloor(BlockState state) {
		if (state.isAir() || state.is(Blocks.LAVA) || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE)
				|| state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CACTUS) || state.is(Blocks.POWDER_SNOW)
				|| state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.WITHER_ROSE)) {
			return false;
		}
		return state.getFluidState().isEmpty() && state.blocksMotion();
	}

	private static boolean isPassableSafe(BlockState state) {
		if (state.is(Blocks.LAVA) || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE)
				|| state.is(Blocks.POWDER_SNOW) || state.is(Blocks.COBWEB) || state.is(Blocks.SWEET_BERRY_BUSH)) {
			return false;
		}
		return state.isAir() || (!state.blocksMotion() && state.getFluidState().isEmpty());
	}

	private static void playTeleportSound(ServerPlayer player) {
		McCompat.world(player).playSound(
				null,
				player.getX(),
				player.getY(),
				player.getZ(),
				SoundEvents.ENDERMAN_TELEPORT,
				SoundSource.PLAYERS,
				0.9F,
				1.05F
		);
	}
}
