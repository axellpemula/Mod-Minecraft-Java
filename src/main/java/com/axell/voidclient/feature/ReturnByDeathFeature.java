package com.axell.voidclient.feature;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.axell.voidclient.VoidMod;
import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.mixin.HungerManagerAccessor;
import com.axell.voidclient.network.VoidNetworking;
import com.axell.voidclient.state.PlayerProfile;
import com.axell.voidclient.state.VoidStateManager;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Clearable;
import net.minecraft.world.Container;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;

public final class ReturnByDeathFeature {
	public static final String GHOST_DROP_TAG = "hc_rbd_ghost_drop";

	// 20-Second Extended 3-Act Choreography (400 ticks @ 20 TPS)
	public static final int ACT1_TICKS = 110;            // 0.0s - 5.5s: Death Collapse, Scattered Gear & Chained Screen
	public static final int CRACK_SHATTER_TICKS = 42;    // 5.5s - 7.6s: Slow Full-Screen Cracks -> Glass Shatter -> Expanding Grayscale Dome
	public static final int REWIND_FLIGHT_TICKS = 188;   // 7.6s - 17.0s: 9.4s Ultra-Smooth World & Camera Fast-Reverse
	public static final int ACT2_TICKS = CRACK_SHATTER_TICKS + REWIND_FLIGHT_TICKS; // 230 ticks (5.5s - 17.0s)
	public static final int ACT3_TICKS = 60;             // 17.0s - 20.0s: Shrinking Grayscale Dome & World Color Return
	public static final int TOTAL_SEQUENCE_TICKS = ACT1_TICKS + ACT2_TICKS + ACT3_TICKS; // 400 ticks (20.0s)
	public static final int GRACE_TICKS = 130;           // Covers 3.0s Act 3 awakening + 3.5s post-awakening safety

	private static final long MAX_HISTORY_TICKS = 1280L; // ~64s buffer for 60s max window
	private static final int MAX_BLOCK_JOURNAL = 24000;
	private static final int MAX_ENTITY_DEATHS = 160;
	private static final double BLOCK_TRACK_RADIUS_SQ = 88.0D * 88.0D;
	private static final double REWIND_TRACK_RADIUS_SQ = 160.0D * 160.0D;
	private static final double ENTITY_TRACK_RADIUS = 56.0D;

	private static boolean restoringWorld = false;

	private record CachedRbdObserver(
			ResourceKey<Level> dimension,
			double x,
			double y,
			double z,
			double radiusSq
	) {
	}

	/**
	 * Lock-free per-tick snapshot of active Return-by-Death observers.
	 * Eliminates synchronized getProfile() + world.getPlayers() iteration on EVERY
	 * World#setBlockState call across the entire server.
	 */
	private static volatile List<CachedRbdObserver> cachedObservers = List.of();

	public static boolean hasAnyActiveObserver() {
		return !restoringWorld && !cachedObservers.isEmpty();
	}

	public record TrajectorySample(
			long tick,
			ResourceKey<Level> dimension,
			double x,
			double y,
			double z,
			float yaw,
			float pitch,
			long timeOfDay
	) {
	}

	public record StateCheckpoint(
			long tick,
			ResourceKey<Level> dimension,
			double x,
			double y,
			double z,
			float yaw,
			float pitch,
			float health,
			int foodLevel,
			float saturation,
			float exhaustion,
			int air,
			int xpLevel,
			float xpProgress,
			int totalXp,
			int selectedSlot,
			List<ItemStack> mainInv,
			List<ItemStack> armorInv,
			List<ItemStack> offHandInv,
			List<ItemStack> enderInv,
			List<MobEffectInstance> statusEffects,
			long overworldTimeOfDay,
			boolean raining,
			boolean thundering
	) {
	}

	private record BlockUndoEntry(
			long tick,
			ResourceKey<Level> dimension,
			BlockPos pos,
			BlockState oldState,
			CompoundTag oldBlockEntityNbt
	) {
	}

	private record EntityTrackSample(
			long tick,
			ResourceKey<Level> dimension,
			double x,
			double y,
			double z,
			float yaw,
			float pitch,
			float health
	) {
	}

	private record EntityDeathRecord(
			long deathTick,
			UUID uuid,
			ResourceKey<Level> dimension,
			double x,
			double y,
			double z,
			CompoundTag entityNbt
	) {
	}

	/** An entity added to the world (not loaded from disk) while a Return-by-Death observer was near. */
	private record SpawnRecord(long tick, ResourceKey<Level> dimension) {
	}

	/** An item entity a player picked up (fully or partly): the stack it held before. */
	private record ItemPickupRecord(long tick, UUID uuid, ResourceKey<Level> dimension, double x, double y, double z, ItemStack before) {
	}

	private record GhostScatteredDrop(
			UUID entityUuid,
			ResourceKey<Level> dimension
	) {
	}

	private static final class PlayerHistory {
		final Deque<TrajectorySample> trajectory = new ArrayDeque<>();
		final Deque<StateCheckpoint> checkpoints = new ArrayDeque<>();
		long graceUntilTick = 0L;
	}

	private static final class ActiveRewindSession {
		final UUID playerUuid;
		final long startServerTick;
		final long deathTick;
		final long targetTick;
		final double rewoundSeconds;
		final ResourceKey<Level> deathDimension;
		final double deathX;
		final double deathY;
		final double deathZ;
		final float deathPitch;
		final StateCheckpoint targetCheckpoint;
		final List<TrajectorySample> reversePath;
		final List<GhostScatteredDrop> ghostDrops;
		final long skyTimeAtDeath;
		final long skyTimeAtTarget;
		boolean restoredFinalState = false;

		ActiveRewindSession(UUID playerUuid, long startServerTick, long deathTick, long targetTick,
							double rewoundSeconds, ResourceKey<Level> deathDimension,
							double deathX, double deathY, double deathZ, float deathPitch,
							StateCheckpoint targetCheckpoint, List<TrajectorySample> reversePath,
							List<GhostScatteredDrop> ghostDrops,
							long skyTimeAtDeath, long skyTimeAtTarget) {
			this.playerUuid = playerUuid;
			this.startServerTick = startServerTick;
			this.deathTick = deathTick;
			this.targetTick = targetTick;
			this.rewoundSeconds = rewoundSeconds;
			this.deathDimension = deathDimension;
			this.deathX = deathX;
			this.deathY = deathY;
			this.deathZ = deathZ;
			this.deathPitch = deathPitch;
			this.targetCheckpoint = targetCheckpoint;
			this.reversePath = reversePath;
			this.ghostDrops = ghostDrops;
			this.skyTimeAtDeath = skyTimeAtDeath;
			this.skyTimeAtTarget = skyTimeAtTarget;
		}
	}

	private static final Map<UUID, PlayerHistory> PLAYER_HISTORIES = new HashMap<>();
	private static final Map<UUID, ActiveRewindSession> ACTIVE_REWINDS = new HashMap<>();
	private static final Deque<BlockUndoEntry> BLOCK_JOURNAL = new ArrayDeque<>();
	private static final Map<UUID, Deque<EntityTrackSample>> ENTITY_TRACKS = new HashMap<>();
	private static final Map<UUID, Float> LAST_KNOWN_ENTITY_HP = new HashMap<>();
	private static final Deque<EntityDeathRecord> ENTITY_DEATHS = new ArrayDeque<>();
	/** Spawn order of entities added during the history window (insertion order = tick order). */
	private static final LinkedHashMap<UUID, SpawnRecord> SPAWNED = new LinkedHashMap<>();
	private static final Deque<ItemPickupRecord> ITEM_PICKUPS = new ArrayDeque<>();
	/** Entities rewound away while their chunk was unloaded: discarded when they load again. */
	private static final Set<UUID> PENDING_DISCARD = new HashSet<>();
	private static final int MAX_SPAWNED = 20000;
	private static final int MAX_ITEM_PICKUPS = 4000;
	private static final int CONTAINER_SNAPSHOT_RADIUS = 8;

	private ReturnByDeathFeature() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(ReturnByDeathFeature::onServerTick);
		ServerLivingEntityEvents.AFTER_DEATH.register(ReturnByDeathFeature::onLivingEntityDied);
		ServerEntityEvents.ENTITY_LOAD.register(ReturnByDeathFeature::onEntityLoad);
	}

	/**
	 * Entities removed by a rewind while unloaded, and ghost drops left over from a session that ended while their
	 * chunk was unloaded (they are only a visual copy of the inventory the rewind gives back: keeping them dupes).
	 */
	private static void onEntityLoad(Entity entity, ServerLevel level) {
		boolean ghost = entity instanceof ItemEntity && entity.getTags().contains(GHOST_DROP_TAG);
		boolean pending = PENDING_DISCARD.remove(entity.getUUID());
		if (!ghost && !pending) return;
		// later (not while the entity manager is adding it; a fresh ghost drop's session is registered by then)
		level.getServer().execute(() -> {
			if (!entity.isRemoved() && (pending || !isActiveGhostDrop(entity.getUUID()))) entity.discard();
		});
	}

	private static boolean isActiveGhostDrop(UUID uuid) {
		for (ActiveRewindSession session : ACTIVE_REWINDS.values()) {
			for (GhostScatteredDrop gd : session.ghostDrops) {
				if (gd.entityUuid.equals(uuid)) return true;
			}
		}
		return false;
	}

	/** WorldMixin-style hook (ServerLevel#addFreshEntity): remembers entities that did not exist before. */
	public static void recordEntitySpawn(ServerLevel level, Entity entity) {
		if (restoringWorld || entity == null || entity instanceof Player || entity.getTags().contains(GHOST_DROP_TAG)) return;
		if (!hasActiveRbdObserverNear(level, entity.blockPosition())) return;
		if (SPAWNED.size() >= MAX_SPAWNED) {
			Iterator<UUID> it = SPAWNED.keySet().iterator();
			it.next();
			it.remove();
		}
		SPAWNED.put(entity.getUUID(), new SpawnRecord(level.getServer().getTickCount(), level.dimension()));
	}

	/** ItemEntity#playerTouch hook: the stack before a pickup, given back to the ground by a rewind. */
	public static void recordItemPickup(ItemEntity item, ItemStack before) {
		if (restoringWorld || !(McCompat.world(item) instanceof ServerLevel level)) return;
		if (item.getTags().contains(GHOST_DROP_TAG) || !hasActiveRbdObserverNear(level, item.blockPosition())) return;
		if (ITEM_PICKUPS.size() >= MAX_ITEM_PICKUPS) ITEM_PICKUPS.pollFirst();
		ITEM_PICKUPS.addLast(new ItemPickupRecord(level.getServer().getTickCount(), item.getUUID(), level.dimension(),
				item.getX(), item.getY(), item.getZ(), before.copy()));
	}

	/**
	 * ServerPlayer#openMenu hook: snapshots the containers around the player (chests, barrels, furnaces, shulker
	 * boxes, ...) before their contents change, so a rewind puts the items back where they were at the checkpoint.
	 */
	public static void recordContainersNear(ServerPlayer player) {
		if (restoringWorld || player == null || !(McCompat.world(player) instanceof ServerLevel level)) return;
		BlockPos center = player.blockPosition();
		if (!hasActiveRbdObserverNear(level, center)) return;
		long tick = level.getServer().getTickCount();
		int r = CONTAINER_SNAPSHOT_RADIUS;
		for (int cx = (center.getX() - r) >> 4; cx <= (center.getX() + r) >> 4; cx++) {
			for (int cz = (center.getZ() - r) >> 4; cz <= (center.getZ() + r) >> 4; cz++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
				if (chunk == null) continue;
				for (BlockEntity be : new ArrayList<>(chunk.getBlockEntities().values())) {
					if (!(be instanceof Container) || be.getBlockPos().distSqr(center) > (double) r * r * 3) continue;
					try {
						CompoundTag nbt = be.saveWithFullMetadata(level.registryAccess());
						if (BLOCK_JOURNAL.size() >= MAX_BLOCK_JOURNAL) BLOCK_JOURNAL.pollFirst();
						BLOCK_JOURNAL.addLast(new BlockUndoEntry(tick, level.dimension(), be.getBlockPos().immutable(), be.getBlockState(), nbt));
					} catch (Exception ignored) {
					}
				}
			}
		}
	}

	public static void clearAll() {
		SPAWNED.clear();
		ITEM_PICKUPS.clear();
		PENDING_DISCARD.clear();
		PLAYER_HISTORIES.clear();
		ACTIVE_REWINDS.clear();
		BLOCK_JOURNAL.clear();
		ENTITY_TRACKS.clear();
		LAST_KNOWN_ENTITY_HP.clear();
		ENTITY_DEATHS.clear();
		restoringWorld = false;
	}

	public static void onPlayerDisconnect(MinecraftServer server, ServerPlayer player) {
		if (server == null || player == null) return;
		ActiveRewindSession session = ACTIVE_REWINDS.remove(player.getUUID());
		if (session != null) {
			discardGhostDrops(server, session);
			player.setNoGravity(false);
			if (!session.restoredFinalState) {
				session.restoredFinalState = true;
				player.setPose(Pose.STANDING);
				// the world too, not only the inventory: placed blocks / stored items would be duplicated otherwise
				rewindWorldSlice(server, player, session.targetTick);
				restorePlayerFullCheckpoint(server, player, session.targetCheckpoint);
			}
		}
	}

	public static void abortAllActiveSessions(MinecraftServer server) {
		if (server != null && !ACTIVE_REWINDS.isEmpty()) {
			for (ActiveRewindSession session : new ArrayList<>(ACTIVE_REWINDS.values())) {
				discardGhostDrops(server, session);
				ServerPlayer player = server.getPlayerList().getPlayer(session.playerUuid);
				if (player != null && !session.restoredFinalState) {
					session.restoredFinalState = true;
					player.setPose(Pose.STANDING);
					rewindWorldSlice(server, player, session.targetTick);
					restorePlayerFullCheckpoint(server, player, session.targetCheckpoint);
				}
			}
			ACTIVE_REWINDS.clear();
		}
		cachedObservers = List.of();
		BLOCK_JOURNAL.clear();
		ENTITY_DEATHS.clear();
		ENTITY_TRACKS.clear();
		LAST_KNOWN_ENTITY_HP.clear();
		PLAYER_HISTORIES.clear();
	}

	public static boolean isRestoringWorld() {
		return restoringWorld;
	}

	public static boolean isRewinding(UUID playerUuid) {
		return ACTIVE_REWINDS.containsKey(playerUuid);
	}

	public static boolean isProtectedOrRewinding(ServerPlayer player) {
		if (player == null) return false;
		if (ACTIVE_REWINDS.containsKey(player.getUUID())) {
			return true;
		}
		PlayerHistory hist = PLAYER_HISTORIES.get(player.getUUID());
		MinecraftServer server = McCompat.server(player);
		return hist != null && server != null && server.getTickCount() < hist.graceUntilTick;
	}

	public static void captureImmediateBaseline(ServerPlayer player) {
		if (player == null || !player.isAlive()) return;
		MinecraftServer server = McCompat.server(player);
		if (server == null) return;
		long tick = server.getTickCount();
		PlayerHistory hist = PLAYER_HISTORIES.computeIfAbsent(player.getUUID(), k -> new PlayerHistory());
		recordTrajectorySample(player, hist, tick);
		recordStateCheckpoint(player, hist, tick);
		refreshObserverSnapshot(server);
	}

	public static void refreshObserverSnapshot(MinecraftServer server) {
		if (server == null) {
			cachedObservers = List.of();
			return;
		}
		List<CachedRbdObserver> built = null;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			PlayerProfile profile = VoidStateManager.getProfile(player);
			if (!profile.returnByDeath) continue;

			ActiveRewindSession session = ACTIVE_REWINDS.get(player.getUUID());
			if (session != null) {
				if (built == null) built = new ArrayList<>(4);
				built.add(new CachedRbdObserver(
						session.deathDimension,
						session.deathX,
						session.deathY,
						session.deathZ,
						REWIND_TRACK_RADIUS_SQ
				));
				continue;
			}

			if (!player.isAlive() || player.isSpectator()) continue;
			if (built == null) built = new ArrayList<>(4);
			built.add(new CachedRbdObserver(
					McCompat.world(player).dimension(),
					player.getX(),
					player.getY(),
					player.getZ(),
					BLOCK_TRACK_RADIUS_SQ
			));
		}
		cachedObservers = built == null ? List.of() : built;
	}

	public static void recordBlockChange(ServerLevel world, BlockPos pos, BlockState newState) {
		if (restoringWorld || world == null || pos == null || newState == null) {
			return;
		}
		MinecraftServer server = world.getServer();
		if (server == null) {
			return;
		}
		if (!hasActiveRbdObserverNear(world, pos)) {
			return;
		}
		BlockState oldState = world.getBlockState(pos);
		if (oldState == newState) {
			return;
		}

		CompoundTag oldBeNbt = null;
		if (oldState.hasBlockEntity()) {
			BlockEntity be = world.getBlockEntity(pos);
			if (be != null) {
				try {
					oldBeNbt = be.saveWithFullMetadata(world.registryAccess());
				} catch (Exception ignored) {
				}
			}
		}

		if (BLOCK_JOURNAL.size() >= MAX_BLOCK_JOURNAL) {
			BLOCK_JOURNAL.pollFirst();
		}
		BLOCK_JOURNAL.addLast(new BlockUndoEntry(
				server.getTickCount(),
				world.dimension(),
				pos.immutable(),
				oldState,
				oldBeNbt
		));
	}

	public static void recordExplosionBlocks(Level world, List<BlockPos> positions) {
		if (restoringWorld || !(world instanceof ServerLevel serverWorld) || positions == null || positions.isEmpty()) {
			return;
		}
		MinecraftServer server = serverWorld.getServer();
		if (server == null) {
			return;
		}
		long tick = server.getTickCount();
		for (BlockPos rawPos : positions) {
			if (rawPos == null) continue;
			BlockPos pos = rawPos.immutable();
			BlockState oldState = serverWorld.getBlockState(pos);
			if (oldState.isAir()) {
				continue;
			}
			if (!hasActiveRbdObserverNear(serverWorld, pos)) {
				continue;
			}
			CompoundTag oldBeNbt = null;
			if (oldState.hasBlockEntity()) {
				BlockEntity be = serverWorld.getBlockEntity(pos);
				if (be != null) {
					try {
						oldBeNbt = be.saveWithFullMetadata(serverWorld.registryAccess());
					} catch (Exception ignored) {
					}
				}
			}
			if (BLOCK_JOURNAL.size() >= MAX_BLOCK_JOURNAL) {
				BLOCK_JOURNAL.pollFirst();
			}
			BLOCK_JOURNAL.addLast(new BlockUndoEntry(
					tick,
					serverWorld.dimension(),
					pos,
					oldState,
					oldBeNbt
			));
		}
	}

	public static void recordCreeperPreExplosion(Creeper creeper) {
		if (restoringWorld || creeper == null || !(McCompat.world(creeper) instanceof ServerLevel serverWorld)) {
			return;
		}
		if (!hasActiveRbdObserverNear(serverWorld, creeper.blockPosition())) {
			return;
		}
		try {
			TagValueOutput writeView = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, serverWorld.registryAccess());
			if (creeper.saveAsPassenger(writeView)) {
				CompoundTag nbt = writeView.buildResult();
				nbt.putFloat("Health", creeper.getMaxHealth());
				nbt.putShort("DeathTime", (short) 0);
				nbt.putShort("HurtTime", (short) 0);
				nbt.putShort("Fuse", (short) 30);
				nbt.putByte("ignited", (byte) 0);
				pushEntityDeathRecord(new EntityDeathRecord(
						serverWorld.getServer().getTickCount(),
						creeper.getUUID(),
						serverWorld.dimension(),
						creeper.getX(),
						creeper.getY(),
						creeper.getZ(),
						nbt
				));
			}
		} catch (Exception ignored) {
		}
	}

	private static void onLivingEntityDied(LivingEntity entity, DamageSource source) {
		if (restoringWorld || entity == null || entity instanceof Player || !(McCompat.world(entity) instanceof ServerLevel serverWorld)) {
			return;
		}
		if (!hasActiveRbdObserverNear(serverWorld, entity.blockPosition())) {
			return;
		}
		try {
			TagValueOutput writeView = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, serverWorld.registryAccess());
			if (entity.saveAsPassenger(writeView)) {
				CompoundTag nbt = writeView.buildResult();
				float restoreHp = LAST_KNOWN_ENTITY_HP.getOrDefault(entity.getUUID(), entity.getMaxHealth());
				if (restoreHp <= 0.5F) {
					restoreHp = entity.getMaxHealth();
				}
				nbt.putFloat("Health", Math.min(entity.getMaxHealth(), restoreHp));
				nbt.putShort("DeathTime", (short) 0);
				nbt.putShort("HurtTime", (short) 0);
				nbt.putShort("Fire", (short) 0);
				pushEntityDeathRecord(new EntityDeathRecord(
						serverWorld.getServer().getTickCount(),
						entity.getUUID(),
						serverWorld.dimension(),
						entity.getX(),
						entity.getY(),
						entity.getZ(),
						nbt
				));
			}
		} catch (Exception ignored) {
		}
	}

	private static void pushEntityDeathRecord(EntityDeathRecord rec) {
		for (EntityDeathRecord existing : ENTITY_DEATHS) {
			if (existing.uuid.equals(rec.uuid) && Math.abs(existing.deathTick - rec.deathTick) <= 5L) {
				return;
			}
		}
		if (ENTITY_DEATHS.size() >= MAX_ENTITY_DEATHS) {
			ENTITY_DEATHS.pollFirst();
		}
		ENTITY_DEATHS.addLast(rec);
	}

	public static boolean tryTriggerReturnByDeath(ServerPlayer player, DamageSource source) {
		if (player == null) {
			return false;
		}
		MinecraftServer server = McCompat.server(player);
		if (server == null) {
			return false;
		}
		PlayerProfile profile = VoidStateManager.getProfile(player);
		if (!profile.returnByDeath) {
			return false;
		}
		if (ACTIVE_REWINDS.containsKey(player.getUUID())) {
			player.setHealth(1.0F);
			return true;
		}

		long nowTick = server.getTickCount();
		if (nowTick < profile.returnByDeathReadyTick) {
			return false;
		}

		PlayerHistory hist = PLAYER_HISTORIES.computeIfAbsent(player.getUUID(), k -> new PlayerHistory());
		if (hist.checkpoints.isEmpty()) {
			return false;
		}

		long desiredBackTicks = Math.max(20L, profile.returnByDeathSeconds * 20L);
		long desiredTargetTick = nowTick - desiredBackTicks;

		StateCheckpoint chosenCheckpoint = hist.checkpoints.peekFirst();
		for (StateCheckpoint cp : hist.checkpoints) {
			if (cp.tick <= desiredTargetTick) {
				chosenCheckpoint = cp;
			} else {
				break;
			}
		}
		if (chosenCheckpoint == null) {
			return false;
		}

		// Ensure Time Stop never leaves ServerTickManager frozen during a 20s Return by Death rewind!
		TimeStopFeature.forceResumeOnEmergency(server);

		long actualTargetTick = chosenCheckpoint.tick;
		double rewoundSec = Math.max(0.5D, Math.round(((nowTick - actualTargetTick) / 20.0D) * 10.0D) / 10.0D);

		ServerLevel deathWorld = McCompat.world(player);
		double deathX = player.getX();
		double deathY = player.getY();
		double deathZ = player.getZ();

		ServerLevel overworld = server.overworld();
		long skyDeath = overworld != null ? McCompat.dayTime(overworld) : 0L;
		List<TrajectorySample> reversePath = new ArrayList<>();
		reversePath.add(new TrajectorySample(
				nowTick,
				deathWorld.dimension(),
				deathX,
				deathY,
				deathZ,
				player.getYRot(),
				player.getXRot(),
				skyDeath
		));

		Iterator<TrajectorySample> descIter = hist.trajectory.descendingIterator();
		while (descIter.hasNext()) {
			TrajectorySample s = descIter.next();
			if (s.tick >= actualTargetTick && s.tick < nowTick) {
				reversePath.add(s);
			}
		}
		reversePath.add(new TrajectorySample(
				actualTargetTick,
				chosenCheckpoint.dimension,
				chosenCheckpoint.x,
				chosenCheckpoint.y,
				chosenCheckpoint.z,
				chosenCheckpoint.yaw,
				chosenCheckpoint.pitch,
				chosenCheckpoint.overworldTimeOfDay
		));

		// Authentic Death Collapse: scatter real invulnerable un-pickupable 3D gear onto the ground & empty bag!
		player.closeContainer();
		List<GhostScatteredDrop> ghostDrops = scatterPlayerInventoryDramatically(player, deathWorld, deathX, deathY, deathZ);

		// Collapse body prone onto ground with white death-poof cloud & death sound (while keeping 1.0F HP so Hardcore never locks!)
		player.setHealth(1.0F);
		player.setPosRaw(deathX, deathY, deathZ);
		player.setPose(Pose.SWIMMING);
		player.setXRot(Math.max(-18.0F, Math.min(18.0F, player.getXRot())));
		player.setNoGravity(true);
		player.hurtTime = 10;
		player.hurtDuration = 10;
		player.setDeltaMovement(0.0D, 0.0D, 0.0D);
		player.hurtMarked = true;
		player.fallDistance = 0.0;
		player.setRemainingFireTicks(0);

		deathWorld.sendParticles(ParticleTypes.POOF, deathX, deathY + 0.5D, deathZ, 28, 0.45D, 0.25D, 0.45D, 0.04D);
		deathWorld.playSound(null, deathX, deathY, deathZ, SoundEvents.PLAYER_DEATH, SoundSource.PLAYERS, 1.0F, 0.92F);

		ActiveRewindSession session = new ActiveRewindSession(
				player.getUUID(),
				nowTick,
				nowTick,
				actualTargetTick,
				rewoundSec,
				deathWorld.dimension(),
				deathX,
				deathY,
				deathZ,
				player.getXRot(),
				chosenCheckpoint,
				reversePath,
				ghostDrops,
				skyDeath,
				chosenCheckpoint.overworldTimeOfDay
		);
		ACTIVE_REWINDS.put(player.getUUID(), session);
		refreshObserverSnapshot(server);

		String deathMsg;
		try {
			deathMsg = source.getLocalizedDeathMessage(player).getString();
		} catch (Exception e) {
			deathMsg = player.getName().getString() + " met a fatal end";
		}

		String payloadJson = buildRewindPayloadJson(
				true,
				deathMsg,
				player.getScore(),
				server.getWorldData().isHardcore(),
				rewoundSec,
				reversePath
		);
		VoidNetworking.sendRewindEvent(player, payloadJson);
		VoidMod.LOGGER.info("Return by Death triggered for {} (rewinding {}s over 20s)", player.getName().getString(), rewoundSec);
		return true;
	}

	private static List<GhostScatteredDrop> scatterPlayerInventoryDramatically(ServerPlayer player, ServerLevel world,
																			  double x, double y, double z) {
		List<GhostScatteredDrop> spawned = new ArrayList<>();
		Inventory inv = player.getInventory();
		RandomSource rng = world.getRandom();

		List<ItemStack> allStacks = new ArrayList<>();
		NonNullList<ItemStack> main = inv.getNonEquipmentItems();
		for (int i = 0; i < main.size(); i++) {
			ItemStack s = main.get(i);
			if (!s.isEmpty()) {
				allStacks.add(s.copy());
				main.set(i, ItemStack.EMPTY);
			}
		}
		for (int slot = 36; slot < 40; slot++) {
			ItemStack s = inv.getItem(slot);
			if (!s.isEmpty()) {
				allStacks.add(s.copy());
				inv.setItem(slot, ItemStack.EMPTY);
			}
		}
		ItemStack off = inv.getItem(Inventory.SLOT_OFFHAND);
		if (!off.isEmpty()) {
			allStacks.add(off.copy());
			inv.setItem(Inventory.SLOT_OFFHAND, ItemStack.EMPTY);
		}
		player.inventoryMenu.broadcastChanges();

		for (ItemStack stack : allStacks) {
			float speed = rng.nextFloat() * 0.36F + 0.08F;
			float yawRad = rng.nextFloat() * ((float) Math.PI * 2.0F);
			double vx = -Mth.sin(yawRad) * speed;
			double vz = Mth.cos(yawRad) * speed;
			double vy = 0.22D + rng.nextDouble() * 0.14D;

			ItemEntity drop = new ItemEntity(world, x, y + 0.55D, z, stack, vx, vy, vz);
			drop.setNeverPickUp();
			drop.setUnlimitedLifetime();
			drop.setInvulnerable(true);
			drop.addTag(GHOST_DROP_TAG);
			if (world.addFreshEntity(drop)) {
				spawned.add(new GhostScatteredDrop(drop.getUUID(), world.dimension()));
			}
		}
		return spawned;
	}

	private static void tickScatteredDropsReverseSuction(MinecraftServer server, ServerPlayer player,
														 ActiveRewindSession session, long elapsed) {
		if (session.ghostDrops.isEmpty()) {
			return;
		}
		ServerLevel w = server.getLevel(session.deathDimension);
		if (w == null) {
			return;
		}

		// Phase A (110..139 ticks = 5.5s..7.0s): Zero-gravity eerie levitation as screen fractures!
		if (elapsed >= ACT1_TICKS && elapsed < ACT1_TICKS + 30) {
			boolean spawnMotes = (elapsed % 5L == 0L);
			for (GhostScatteredDrop gd : session.ghostDrops) {
				Entity ent = w.getEntity(gd.entityUuid);
				if (ent instanceof ItemEntity item && item.isAlive()) {
					item.setNoGravity(true);
					item.setDeltaMovement(item.getDeltaMovement().x * 0.82D, 0.026D, item.getDeltaMovement().z * 0.82D);
					item.hurtMarked = true;
					McCompat.markNeedsSync(item);
					if (spawnMotes) {
						w.sendParticles(ParticleTypes.REVERSE_PORTAL, item.getX(), item.getY() + 0.18D, item.getZ(),
								1, 0.08D, 0.08D, 0.08D, 0.01D);
					}
				}
			}
			return;
		}

		// Phase B (140..167 ticks = 7.0s..8.35s): Fast magnetic reverse-suction back into the player's body!
		if (elapsed >= ACT1_TICKS + 30 && elapsed < ACT1_TICKS + 58) {
			double pullProgress = (elapsed - (ACT1_TICKS + 30)) / 28.0D;
			double pullFactor = 0.24D + pullProgress * 0.50D;
			boolean sameDim = player != null && McCompat.world(player).dimension().equals(session.deathDimension);
			double targetX = sameDim ? player.getX() : session.deathX;
			double targetY = (sameDim ? player.getY() : session.deathY) + 0.78D;
			double targetZ = sameDim ? player.getZ() : session.deathZ;

			Iterator<GhostScatteredDrop> it = session.ghostDrops.iterator();
			while (it.hasNext()) {
				GhostScatteredDrop gd = it.next();
				Entity ent = w.getEntity(gd.entityUuid);
				if (!(ent instanceof ItemEntity item) || !item.isAlive()) {
					it.remove();
					continue;
				}
				item.setNoGravity(true);
				double dx = targetX - item.getX();
				double dy = targetY - item.getY();
				double dz = targetZ - item.getZ();
				double distSq = dx * dx + dy * dy + dz * dz;
				if (distSq < 0.45D || pullProgress >= 0.96D) {
					w.sendParticles(ParticleTypes.REVERSE_PORTAL, item.getX(), item.getY() + 0.15D, item.getZ(),
							4, 0.12D, 0.12D, 0.12D, 0.02D);
					item.discard();
					it.remove();
				} else {
					item.setDeltaMovement(dx * pullFactor, dy * pullFactor + 0.03D, dz * pullFactor);
					item.hurtMarked = true;
					McCompat.markNeedsSync(item);
				}
			}
			return;
		}

		if (elapsed >= ACT1_TICKS + 58) {
			discardGhostDrops(server, session);
		}
	}

	private static void discardGhostDrops(MinecraftServer server, ActiveRewindSession session) {
		for (GhostScatteredDrop gd : session.ghostDrops) {
			ServerLevel w = server.getLevel(gd.dimension);
			if (w != null) {
				Entity ent = w.getEntity(gd.entityUuid);
				if (ent != null) {
					ent.discard();
				}
			}
		}
		session.ghostDrops.clear();
	}

	private static String buildRewindPayloadJson(boolean active, String deathMessage, int score, boolean hardcore,
												 double rewoundSec, List<TrajectorySample> reversePath) {
		JsonObject root = new JsonObject();
		root.addProperty("active", active);
		root.addProperty("durationMs", TOTAL_SEQUENCE_TICKS * 50L);
		root.addProperty("act1Ms", ACT1_TICKS * 50L);
		root.addProperty("shatterMs", (ACT1_TICKS + 30) * 50L);
		root.addProperty("rewindStartMs", (ACT1_TICKS + CRACK_SHATTER_TICKS) * 50L);
		root.addProperty("act2Ms", (ACT1_TICKS + ACT2_TICKS) * 50L);
		root.addProperty("deathMessage", deathMessage);
		root.addProperty("score", score);
		root.addProperty("worldHardcore", hardcore);
		root.addProperty("rewoundSeconds", rewoundSec);

		JsonArray framesArr = new JsonArray();
		if (reversePath != null && !reversePath.isEmpty()) {
			long startTick = reversePath.get(0).tick;
			long endTick = reversePath.get(reversePath.size() - 1).tick;
			long span = Math.max(1L, startTick - endTick);

			int total = reversePath.size();
			int step = Math.max(1, total / 145);
			for (int i = 0; i < total; i += step) {
				TrajectorySample s = reversePath.get(i);
				framesArr.add(serializeFrame(s, startTick, span));
			}
			if ((total - 1) % step != 0) {
				framesArr.add(serializeFrame(reversePath.get(total - 1), startTick, span));
			}
		}
		root.add("frames", framesArr);
		return root.toString();
	}

	private static JsonObject serializeFrame(TrajectorySample s, long startTick, long span) {
		JsonObject fo = new JsonObject();
		double rel = Math.max(0.0D, Math.min(1.0D, (startTick - s.tick) / (double) span));
		fo.addProperty("p", Math.round(rel * 10000.0D) / 10000.0D);
		fo.addProperty("dim", s.dimension.identifier().toString());
		fo.addProperty("x", Math.round(s.x * 1000.0D) / 1000.0D);
		fo.addProperty("y", Math.round(s.y * 1000.0D) / 1000.0D);
		fo.addProperty("z", Math.round(s.z * 1000.0D) / 1000.0D);
		fo.addProperty("yaw", Math.round(s.yaw * 100.0F) / 100.0F);
		fo.addProperty("pitch", Math.round(s.pitch * 100.0F) / 100.0F);
		fo.addProperty("sky", s.timeOfDay);
		return fo;
	}

	private static void onServerTick(MinecraftServer server) {
		long tick = server.getTickCount();

		if (!ACTIVE_REWINDS.isEmpty()) {
			tickActiveRewinds(server, tick);
		}

		List<ServerPlayer> activeObservers = new ArrayList<>();
		List<CachedRbdObserver> builtSnapshot = null;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			PlayerProfile profile = VoidStateManager.getProfile(player);
			if (profile.returnByDeath) {
				ActiveRewindSession rew = ACTIVE_REWINDS.get(player.getUUID());
				if (rew != null) {
					if (builtSnapshot == null) builtSnapshot = new ArrayList<>(4);
					builtSnapshot.add(new CachedRbdObserver(
							rew.deathDimension,
							rew.deathX,
							rew.deathY,
							rew.deathZ,
							REWIND_TRACK_RADIUS_SQ
					));
				} else if (player.isAlive() && !player.isSpectator()) {
					if (builtSnapshot == null) builtSnapshot = new ArrayList<>(4);
					builtSnapshot.add(new CachedRbdObserver(
							McCompat.world(player).dimension(),
							player.getX(),
							player.getY(),
							player.getZ(),
							BLOCK_TRACK_RADIUS_SQ
					));
				}
			}

			if (!player.isAlive() || player.isSpectator()) continue;
			PlayerHistory hist = PLAYER_HISTORIES.computeIfAbsent(player.getUUID(), k -> new PlayerHistory());

			if (tick < hist.graceUntilTick) {
				player.setRemainingFireTicks(0);
				player.fallDistance = 0.0;
			}

			if (!profile.returnByDeath || ACTIVE_REWINDS.containsKey(player.getUUID())) {
				continue;
			}
			activeObservers.add(player);

			if (tick % 2L == 0L || hist.trajectory.isEmpty()) {
				recordTrajectorySample(player, hist, tick);
			}
			if (tick % 10L == 0L || hist.checkpoints.isEmpty()) {
				recordStateCheckpoint(player, hist, tick);
			}

			long minKeepTick = tick - MAX_HISTORY_TICKS;
			while (hist.trajectory.size() > 2 && hist.trajectory.peekFirst().tick < minKeepTick) {
				hist.trajectory.pollFirst();
			}
			while (hist.checkpoints.size() > 2 && hist.checkpoints.peekFirst().tick < minKeepTick) {
				hist.checkpoints.pollFirst();
			}
		}
		cachedObservers = builtSnapshot == null ? List.of() : builtSnapshot;

		if (!activeObservers.isEmpty() && tick % 6L == 0L) {
			recordNearbyEntities(activeObservers, tick);
		}
		if (tick % 20L == 0L) {
			pruneWorldJournals(tick - MAX_HISTORY_TICKS);
		}
	}

	private static void tickActiveRewinds(MinecraftServer server, long nowTick) {
		Iterator<Map.Entry<UUID, ActiveRewindSession>> it = ACTIVE_REWINDS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, ActiveRewindSession> entry = it.next();
			ActiveRewindSession session = entry.getValue();
			ServerPlayer player = server.getPlayerList().getPlayer(session.playerUuid);
			if (player == null) {
				discardGhostDrops(server, session);
				it.remove();
				continue;
			}

			long elapsed = nowTick - session.startServerTick;
			player.setRemainingFireTicks(0);
			player.fallDistance = 0.0;

			if (elapsed <= ACT1_TICKS) {
				player.setHealth(1.0F);
				player.setPose(Pose.SWIMMING);
				player.setDeltaMovement(0.0D, 0.0D, 0.0D);
				player.hurtMarked = true;
				player.setNoGravity(true);
				player.fallDistance = 0.0;
				if (session.deathDimension.equals(McCompat.world(player).dimension())) {
					player.setPos(session.deathX, session.deathY, session.deathZ);
				}
				player.setPose(Pose.SWIMMING);
				player.setXRot(Math.max(-18.0F, Math.min(18.0F, session.deathPitch)));
				player.hurtTime = elapsed < 14L ? 10 : 0;
				if (elapsed >= 16L && elapsed % 8L == 0L && session.deathDimension.equals(McCompat.world(player).dimension())) {
					ServerLevel dw = McCompat.world(player);
					dw.sendParticles(ParticleTypes.REVERSE_PORTAL, session.deathX, session.deathY + 0.25D, session.deathZ,
							3, 0.32D, 0.12D, 0.32D, 0.015D);
					if (elapsed % 16L == 0L) {
						dw.sendParticles(ParticleTypes.POOF, session.deathX, session.deathY + 0.22D, session.deathZ,
								1, 0.25D, 0.08D, 0.25D, 0.008D);
					}
				}
				if (elapsed % 2L == 0L) {
					freezeNearbyHostiles(player, 36.0D);
				}
			} else if (elapsed < ACT1_TICKS + ACT2_TICKS) {
				player.setHealth(Math.max(1.0F, player.getHealth()));
				tickScatteredDropsReverseSuction(server, player, session, elapsed);

				int rewindStartTick = ACT1_TICKS + CRACK_SHATTER_TICKS;
				if (elapsed < rewindStartTick) {
					if (elapsed >= ACT1_TICKS + 30) {
						player.setPose(Pose.STANDING);
						player.setNoGravity(false);
					}
					player.setDeltaMovement(0.0D, 0.0D, 0.0D);
					player.hurtMarked = true;
					if (elapsed % 2L == 0L) {
						freezeNearbyHostiles(player, 36.0D);
					}
					continue;
				}

				player.setPose(Pose.STANDING);
				player.setNoGravity(false);
				double rawP = (elapsed - rewindStartTick) / (double) REWIND_FLIGHT_TICKS;
				double easedP = easeInOutSine(rawP);
				long span = Math.max(1L, session.deathTick - session.targetTick);
				long currentVirtualTick = Math.round(session.deathTick - easedP * span);

				ServerLevel overworld = server.overworld();
				if (overworld != null) {
					long interpSky = Math.round(session.skyTimeAtDeath + (session.skyTimeAtTarget - session.skyTimeAtDeath) * easedP);
					if (interpSky >= 0L) {
						McCompat.setDayTime(overworld, interpSky);
					}
				}

				rewindWorldSlice(server, player, currentVirtualTick);

				TrajectorySample sample = sampleReversePath(session.reversePath, currentVirtualTick);
				if (sample != null) {
					boolean crossDim = !McCompat.world(player).dimension().equals(sample.dimension);
					if (crossDim || elapsed % 8L == 0L) {
						ServerLevel destWorld = server.getLevel(sample.dimension);
						if (destWorld != null) {
							player.teleportTo(destWorld, sample.x, sample.y, sample.z, Set.of(), sample.yaw, sample.pitch, false);
							player.setDeltaMovement(0.0D, 0.0D, 0.0D);
						}
					}
				}
				if (elapsed % 2L == 0L) {
					freezeNearbyHostiles(player, 38.0D);
				}
			} else {
				if (!session.restoredFinalState) {
					session.restoredFinalState = true;
					discardGhostDrops(server, session);
					player.setPose(Pose.STANDING);
					player.setNoGravity(false);
					rewindWorldSlice(server, player, session.targetTick);
					restorePlayerFullCheckpoint(server, player, session.targetCheckpoint);

					PlayerProfile profile = VoidStateManager.getProfile(player);
					if (profile.returnByDeathCooldown > 0) {
						profile.returnByDeathReadyTick = nowTick + (profile.returnByDeathCooldown * 20L);
					} else {
						profile.returnByDeathReadyTick = 0L;
					}

					PlayerHistory hist = PLAYER_HISTORIES.computeIfAbsent(player.getUUID(), k -> new PlayerHistory());
					hist.graceUntilTick = nowTick + GRACE_TICKS;
					while (!hist.trajectory.isEmpty() && hist.trajectory.peekLast().tick > session.targetTick) {
						hist.trajectory.pollLast();
					}
					while (!hist.checkpoints.isEmpty() && hist.checkpoints.peekLast().tick > session.targetTick) {
						hist.checkpoints.pollLast();
					}
					captureImmediateBaseline(player);
				}

				if (elapsed % 2L == 0L) {
					freezeNearbyHostiles(player, 24.0D);
				}

				if (elapsed >= TOTAL_SEQUENCE_TICKS) {
					it.remove();
					refreshObserverSnapshot(server);
					VoidNetworking.sendSyncState(
							player,
							"⏪ Returned by Death (-" + session.rewoundSeconds + "s)",
							true
					);
				}
			}
		}
	}

	private static void rewindWorldSlice(MinecraftServer server, ServerPlayer player, long virtualTick) {
		restoringWorld = true;
		try {
			int particlesSpawned = 0;
			while (!BLOCK_JOURNAL.isEmpty() && BLOCK_JOURNAL.peekLast().tick > virtualTick) {
				BlockUndoEntry b = BLOCK_JOURNAL.pollLast();
				ServerLevel w = server.getLevel(b.dimension);
				if (w == null) continue;

				BlockEntity currentBe = w.getBlockEntity(b.pos);
				// container snapshot (same block): put the contents back in place, the block entity stays
				if (currentBe != null && b.oldBlockEntityNbt != null && w.getBlockState(b.pos) == b.oldState) {
					try {
						if (currentBe instanceof Clearable clearable) {
							clearable.clearContent();
						}
						currentBe.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, w.registryAccess(), b.oldBlockEntityNbt));
						currentBe.setChanged();
						w.sendBlockUpdated(b.pos, b.oldState, b.oldState, Block.UPDATE_CLIENTS);
					} catch (Exception ignored) {
					}
					continue;
				}
				if (currentBe != null) {
					if (currentBe instanceof Clearable clearable) {
						clearable.clearContent();
					}
					w.removeBlockEntity(b.pos);
				}
				w.setBlock(b.pos, b.oldState, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				if (b.oldBlockEntityNbt != null && b.oldState.hasBlockEntity()) {
					BlockEntity restoredBe = w.getBlockEntity(b.pos);
					if (restoredBe != null) {
						try {
							restoredBe.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, w.registryAccess(), b.oldBlockEntityNbt));
							restoredBe.setChanged();
						} catch (Exception ignored) {
						}
					}
				}
				if (particlesSpawned < 16 && player != null && w == McCompat.world(player)) {
					particlesSpawned++;
					w.sendParticles(
							ParticleTypes.REVERSE_PORTAL,
							b.pos.getX() + 0.5D,
							b.pos.getY() + 0.5D,
							b.pos.getZ() + 0.5D,
							3,
							0.25D,
							0.25D,
							0.25D,
							0.02D
					);
				}
			}

			Set<UUID> bornAfter = new HashSet<>();
			if (!SPAWNED.isEmpty()) {
				List<Map.Entry<UUID, SpawnRecord>> spawned = new ArrayList<>(SPAWNED.entrySet());
				for (int i = spawned.size() - 1; i >= 0 && spawned.get(i).getValue().tick() > virtualTick; i--) {
					UUID uuid = spawned.get(i).getKey();
					SPAWNED.remove(uuid);
					bornAfter.add(uuid);
					ServerLevel w = server.getLevel(spawned.get(i).getValue().dimension());
					Entity ent = w == null ? null : w.getEntity(uuid);
					if (ent != null) {
						if (!(ent instanceof Player)) ent.discard();
					} else {
						PENDING_DISCARD.add(uuid);
					}
				}
			}

			// items picked up after the virtual tick go back to the ground (unless they did not exist yet)
			while (!ITEM_PICKUPS.isEmpty() && ITEM_PICKUPS.peekLast().tick() > virtualTick) {
				ItemPickupRecord rec = ITEM_PICKUPS.pollLast();
				if (bornAfter.contains(rec.uuid()) || PENDING_DISCARD.contains(rec.uuid())) continue;
				ServerLevel w = server.getLevel(rec.dimension());
				if (w == null) continue;
				Entity existing = w.getEntity(rec.uuid());
				if (existing instanceof ItemEntity item && item.isAlive()) {
					item.setItem(rec.before().copy());
				} else if (existing == null) {
					ItemEntity item = new ItemEntity(w, rec.x(), rec.y(), rec.z(), rec.before().copy(), 0.0D, 0.0D, 0.0D);
					item.setUUID(rec.uuid());
					item.setDefaultPickUpDelay();
					w.addFreshEntity(item);
				}
			}

			while (!ENTITY_DEATHS.isEmpty() && ENTITY_DEATHS.peekLast().deathTick > virtualTick) {
				EntityDeathRecord rec = ENTITY_DEATHS.pollLast();
				if (bornAfter.contains(rec.uuid)) continue; // did not exist at the virtual tick
				ServerLevel w = server.getLevel(rec.dimension);
				if (w == null) continue;
				Entity existing = w.getEntity(rec.uuid);
				if (existing != null && !(existing instanceof Player)) {
					existing.discard();
				}
				try {
					Entity loaded = EntityType.loadEntityRecursive(rec.entityNbt, w, EntitySpawnReason.LOAD, e -> {
						e.snapTo(rec.x, rec.y, rec.z, e.getYRot(), e.getXRot());
						return e;
					});
					if (loaded != null) {
						if (loaded instanceof Creeper creeper) {
							creeper.setSwellDir(-1);
						}
						if (loaded instanceof Mob mob) {
							mob.setTarget(null);
						}
						w.addFreshEntity(loaded);
						w.sendParticles(ParticleTypes.PORTAL, rec.x, rec.y + 0.8D, rec.z, 12, 0.3D, 0.4D, 0.3D, 0.05D);
					}
				} catch (Exception ignored) {
				}
			}

			if (player == null) return;
			ServerLevel pw = McCompat.world(player);
			AABB area = player.getBoundingBox().inflate(72.0D);
			for (Entity ent : pw.getEntities(player, area, e -> e != null && !(e instanceof Player) && !(e instanceof EnderDragonPart))) {
				if (ent.getTags().contains(GHOST_DROP_TAG)) {
					continue;
				}

				Deque<EntityTrackSample> track = ENTITY_TRACKS.get(ent.getUUID());
				if (track != null && !track.isEmpty()) {
					EntityTrackSample targetSample = null;
					Iterator<EntityTrackSample> desc = track.descendingIterator();
					while (desc.hasNext()) {
						EntityTrackSample s = desc.next();
						targetSample = s;
						if (s.tick <= virtualTick) {
							break;
						}
					}
					if (targetSample != null && targetSample.dimension.equals(pw.dimension())) {
						ent.setPos(targetSample.x, targetSample.y, targetSample.z);
						ent.setYRot(targetSample.yaw);
						ent.setXRot(targetSample.pitch);
						ent.setDeltaMovement(0.0D, 0.0D, 0.0D);
						if (ent instanceof LivingEntity le && le.isAlive()) {
							le.setHealth(Math.min(le.getMaxHealth(), Math.max(1.0F, targetSample.health)));
						}
						if (ent instanceof Creeper cr) {
							cr.setSwellDir(-1);
						}
					}
				}
			}
		} finally {
			restoringWorld = false;
		}
	}

	private static void restorePlayerFullCheckpoint(MinecraftServer server, ServerPlayer player, StateCheckpoint cp) {
		restoringWorld = true;
		try {
			ServerLevel destWorld = server.getLevel(cp.dimension);
			if (destWorld == null) {
				destWorld = server.overworld();
			}

			double safeX = cp.x;
			double safeY = cp.y;
			double safeZ = cp.z;
			if (safeY < destWorld.getMinY() + 1) {
				safeY = Math.max(destWorld.getMinY() + 8, 64.0D);
				BlockPos platCenter = BlockPos.containing(safeX, safeY - 1, safeZ);
				for (int dx = -1; dx <= 1; dx++) {
					for (int dz = -1; dz <= 1; dz++) {
						BlockPos padPos = platCenter.offset(dx, 0, dz);
						if (destWorld.getBlockState(padPos).isAir()) {
							destWorld.setBlockAndUpdate(padPos, Blocks.OBSIDIAN.defaultBlockState());
						}
					}
				}
			}

			player.setPose(Pose.STANDING);
			player.teleportTo(destWorld, safeX, safeY, safeZ, Set.of(), cp.yaw, cp.pitch, false);
			player.setDeltaMovement(0.0D, 0.0D, 0.0D);
			player.hurtMarked = true;
			player.setRemainingFireTicks(0);
			player.fallDistance = 0.0;

			// Restore exact Inventory (Main 36 + Armor 4 + Offhand 1 + Selected Hotbar Slot)
			Inventory inv = player.getInventory();
			NonNullList<ItemStack> main = inv.getNonEquipmentItems();
			for (int i = 0; i < main.size(); i++) {
				main.set(i, i < cp.mainInv.size() ? cp.mainInv.get(i).copy() : ItemStack.EMPTY);
			}
			for (int i = 0; i < 4; i++) {
				inv.setItem(36 + i, i < cp.armorInv.size() ? cp.armorInv.get(i).copy() : ItemStack.EMPTY);
			}
			inv.setItem(Inventory.SLOT_OFFHAND, !cp.offHandInv.isEmpty() ? cp.offHandInv.get(0).copy() : ItemStack.EMPTY);
			if (cp.selectedSlot >= 0 && cp.selectedSlot < 9) {
				McCompat.setSelectedSlot(inv, cp.selectedSlot);
			}
			Container ender = player.getEnderChestInventory();
			for (int i = 0; i < ender.getContainerSize(); i++) {
				ender.setItem(i, i < cp.enderInv.size() ? cp.enderInv.get(i).copy() : ItemStack.EMPTY);
			}
			player.inventoryMenu.broadcastChanges();

			// Restore Vitals, Hunger & Air
			player.setHealth(Math.min(player.getMaxHealth(), Math.max(4.0F, cp.health)));
			FoodData hm = player.getFoodData();
			hm.setFoodLevel(cp.foodLevel);
			hm.setSaturation(cp.saturation);
			((HungerManagerAccessor) hm).void$setExhaustion(cp.exhaustion);
			player.setAirSupply(Math.max(60, cp.air));

			// Restore XP accurately
			player.setExperienceLevels(cp.xpLevel);
			player.experienceProgress = cp.xpProgress;
			player.totalExperience = cp.totalXp;

			// Restore Status Effects + Chrono Grace Resistance
			player.removeAllEffects();
			for (MobEffectInstance inst : cp.statusEffects) {
				player.addEffect(new MobEffectInstance(inst));
			}
			player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, GRACE_TICKS, 3, false, false, true));
			player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, GRACE_TICKS, 0, false, false, false));

			// Restore Overworld Sky Time & Weather
			ServerLevel overworld = server.overworld();
			if (overworld != null) {
				if (cp.overworldTimeOfDay >= 0L) {
					McCompat.setDayTime(overworld, cp.overworldTimeOfDay);
				}
				if (!cp.raining && !cp.thundering) {
					McCompat.setWeather(overworld, 6000, 0, false, false);
				} else {
					McCompat.setWeather(overworld, 0, 6000, cp.raining, cp.thundering);
				}
			}

			destWorld.sendParticles(
					ParticleTypes.REVERSE_PORTAL,
					safeX,
					safeY + 1.0D,
					safeZ,
					48,
					0.48D,
					0.78D,
					0.48D,
					0.12D
			);
			destWorld.sendParticles(
					ParticleTypes.TOTEM_OF_UNDYING,
					safeX,
					safeY + 1.05D,
					safeZ,
					24,
					0.42D,
					0.65D,
					0.42D,
					0.14D
			);
			destWorld.playSound(null, safeX, safeY, safeZ, SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.42F, 1.28F);
		} finally {
			restoringWorld = false;
		}
	}

	private static void recordTrajectorySample(ServerPlayer player, PlayerHistory hist, long tick) {
		ServerLevel overworld = McCompat.server(player).overworld();
		long sky = overworld != null ? McCompat.dayTime(overworld) : 0L;
		hist.trajectory.addLast(new TrajectorySample(
				tick,
				McCompat.world(player).dimension(),
				player.getX(),
				player.getY(),
				player.getZ(),
				player.getYRot(),
				player.getXRot(),
				sky
		));
	}

	private static void recordStateCheckpoint(ServerPlayer player, PlayerHistory hist, long tick) {
		Inventory inv = player.getInventory();
		NonNullList<ItemStack> main = inv.getNonEquipmentItems();
		List<ItemStack> mainCopy = new ArrayList<>(main.size());
		for (ItemStack s : main) {
			mainCopy.add(s.isEmpty() ? ItemStack.EMPTY : s.copy());
		}
		List<ItemStack> armorCopy = new ArrayList<>(4);
		for (int i = 0; i < 4; i++) {
			ItemStack s = inv.getItem(36 + i);
			armorCopy.add(s.isEmpty() ? ItemStack.EMPTY : s.copy());
		}
		ItemStack off = inv.getItem(Inventory.SLOT_OFFHAND);
		List<ItemStack> offCopy = List.of(off.isEmpty() ? ItemStack.EMPTY : off.copy());
		// ender chest too: items moved into it after the checkpoint would otherwise be duplicated by the rewind
		Container ender = player.getEnderChestInventory();
		List<ItemStack> enderCopy = new ArrayList<>(ender.getContainerSize());
		for (int i = 0; i < ender.getContainerSize(); i++) {
			ItemStack s = ender.getItem(i);
			enderCopy.add(s.isEmpty() ? ItemStack.EMPTY : s.copy());
		}

		List<MobEffectInstance> effectsCopy = new ArrayList<>();
		for (MobEffectInstance inst : player.getActiveEffects()) {
			effectsCopy.add(new MobEffectInstance(inst));
		}

		ServerLevel overworld = McCompat.server(player).overworld();
		long sky = overworld != null ? McCompat.dayTime(overworld) : 0L;
		boolean rain = overworld != null && overworld.isRaining();
		boolean thunder = overworld != null && overworld.isThundering();
		FoodData hm = player.getFoodData();

		hist.checkpoints.addLast(new StateCheckpoint(
				tick,
				McCompat.world(player).dimension(),
				player.getX(),
				player.getY(),
				player.getZ(),
				player.getYRot(),
				player.getXRot(),
				player.getHealth(),
				hm.getFoodLevel(),
				hm.getSaturationLevel(),
				((HungerManagerAccessor) hm).void$getExhaustion(),
				player.getAirSupply(),
				player.experienceLevel,
				player.experienceProgress,
				player.totalExperience,
				McCompat.selectedSlot(inv),
				mainCopy,
				armorCopy,
				offCopy,
				enderCopy,
				effectsCopy,
				sky,
				rain,
				thunder
		));
	}

	private static void recordNearbyEntities(List<ServerPlayer> observers, long tick) {
		for (ServerPlayer player : observers) {
			ServerLevel w = McCompat.world(player);
			AABB box = player.getBoundingBox().inflate(ENTITY_TRACK_RADIUS);
			for (LivingEntity le : w.getEntitiesOfClass(LivingEntity.class, box, e -> e != null && e.isAlive() && !(e instanceof Player))) {
				LAST_KNOWN_ENTITY_HP.put(le.getUUID(), le.getHealth());
				Deque<EntityTrackSample> dq = ENTITY_TRACKS.computeIfAbsent(le.getUUID(), k -> new ArrayDeque<>());
				dq.addLast(new EntityTrackSample(
						tick,
						w.dimension(),
						le.getX(),
						le.getY(),
						le.getZ(),
						le.getYRot(),
						le.getXRot(),
						le.getHealth()
				));
				while (dq.size() > 220) {
					dq.pollFirst();
				}
			}
		}
	}

	private static void pruneWorldJournals(long minKeepTick) {
		Iterator<SpawnRecord> spawnIt = SPAWNED.values().iterator();
		while (spawnIt.hasNext() && spawnIt.next().tick() < minKeepTick) {
			spawnIt.remove();
		}
		while (!ITEM_PICKUPS.isEmpty() && ITEM_PICKUPS.peekFirst().tick() < minKeepTick) {
			ITEM_PICKUPS.pollFirst();
		}
		while (!BLOCK_JOURNAL.isEmpty() && BLOCK_JOURNAL.peekFirst().tick < minKeepTick) {
			BLOCK_JOURNAL.pollFirst();
		}
		while (!ENTITY_DEATHS.isEmpty() && ENTITY_DEATHS.peekFirst().deathTick < minKeepTick) {
			EntityDeathRecord removed = ENTITY_DEATHS.pollFirst();
			if (removed != null) {
				LAST_KNOWN_ENTITY_HP.remove(removed.uuid);
			}
		}
		Iterator<Map.Entry<UUID, Deque<EntityTrackSample>>> it = ENTITY_TRACKS.entrySet().iterator();
		while (it.hasNext()) {
			Deque<EntityTrackSample> dq = it.next().getValue();
			while (!dq.isEmpty() && dq.peekFirst().tick < minKeepTick) {
				dq.pollFirst();
			}
			if (dq.isEmpty()) {
				it.remove();
			}
		}
	}

	private static void freezeNearbyHostiles(ServerPlayer player, double radius) {
		ServerLevel w = McCompat.world(player);
		AABB box = player.getBoundingBox().inflate(radius);
		for (Mob mob : w.getEntitiesOfClass(Mob.class, box, Entity::isAlive)) {
			mob.getNavigation().stop();
			mob.setTarget(null);
			mob.setDeltaMovement(0.0D, Math.min(0.0D, mob.getDeltaMovement().y), 0.0D);
			if (mob instanceof Creeper creeper) {
				creeper.setSwellDir(-1);
			}
		}
	}

	private static TrajectorySample sampleReversePath(List<TrajectorySample> reversePath, long virtualTick) {
		if (reversePath == null || reversePath.isEmpty()) return null;
		for (TrajectorySample s : reversePath) {
			if (s.tick <= virtualTick) {
				return s;
			}
		}
		return reversePath.get(reversePath.size() - 1);
	}

	private static boolean hasActiveRbdObserverNear(ServerLevel world, BlockPos pos) {
		List<CachedRbdObserver> obs = cachedObservers;
		if (obs.isEmpty()) {
			return false;
		}
		ResourceKey<Level> dim = world.dimension();
		double px = pos.getX() + 0.5D;
		double py = pos.getY() + 0.5D;
		double pz = pos.getZ() + 0.5D;
		for (int i = 0, n = obs.size(); i < n; i++) {
			CachedRbdObserver o = obs.get(i);
			if (!o.dimension().equals(dim)) continue;
			double dx = o.x() - px;
			double dy = o.y() - py;
			double dz = o.z() - pz;
			if (dx * dx + dy * dy + dz * dz <= o.radiusSq()) {
				return true;
			}
		}
		return false;
	}

	public static double easeInOutSine(double t) {
		double c = Math.max(0.0D, Math.min(1.0D, t));
		return -(Math.cos(Math.PI * c) - 1.0D) / 2.0D;
	}
}
