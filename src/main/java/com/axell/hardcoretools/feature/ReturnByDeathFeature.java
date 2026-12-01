package com.axell.hardcoretools.feature;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.axell.hardcoretools.HardcoreToolsMod;
import com.axell.hardcoretools.mixin.HungerManagerAccessor;
import com.axell.hardcoretools.network.HardcoreNetworking;
import com.axell.hardcoretools.state.HardcoreStateManager;
import com.axell.hardcoretools.state.PlayerProfile;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.boss.dragon.EnderDragonPart;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.HungerManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.storage.NbtReadView;
import net.minecraft.storage.NbtWriteView;
import net.minecraft.util.Clearable;
import net.minecraft.util.ErrorReporter;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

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
			RegistryKey<World> dimension,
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
			RegistryKey<World> dimension,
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
			RegistryKey<World> dimension,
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
			List<StatusEffectInstance> statusEffects,
			long overworldTimeOfDay,
			boolean raining,
			boolean thundering
	) {
	}

	private record BlockUndoEntry(
			long tick,
			RegistryKey<World> dimension,
			BlockPos pos,
			BlockState oldState,
			NbtCompound oldBlockEntityNbt
	) {
	}

	private record EntityTrackSample(
			long tick,
			RegistryKey<World> dimension,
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
			RegistryKey<World> dimension,
			double x,
			double y,
			double z,
			NbtCompound entityNbt
	) {
	}

	private record GhostScatteredDrop(
			UUID entityUuid,
			RegistryKey<World> dimension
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
		final RegistryKey<World> deathDimension;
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
							double rewoundSeconds, RegistryKey<World> deathDimension,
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

	private ReturnByDeathFeature() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(ReturnByDeathFeature::onServerTick);
		ServerLivingEntityEvents.AFTER_DEATH.register(ReturnByDeathFeature::onLivingEntityDied);
	}

	public static void clearAll() {
		PLAYER_HISTORIES.clear();
		ACTIVE_REWINDS.clear();
		BLOCK_JOURNAL.clear();
		ENTITY_TRACKS.clear();
		LAST_KNOWN_ENTITY_HP.clear();
		ENTITY_DEATHS.clear();
		restoringWorld = false;
	}

	public static void onPlayerDisconnect(MinecraftServer server, ServerPlayerEntity player) {
		if (server == null || player == null) return;
		ActiveRewindSession session = ACTIVE_REWINDS.remove(player.getUuid());
		if (session != null) {
			discardGhostDrops(server, session);
			player.setNoGravity(false);
			if (!session.restoredFinalState) {
				session.restoredFinalState = true;
				player.setPose(EntityPose.STANDING);
				restorePlayerFullCheckpoint(server, player, session.targetCheckpoint);
			}
		}
	}

	public static void abortAllActiveSessions(MinecraftServer server) {
		if (server != null && !ACTIVE_REWINDS.isEmpty()) {
			for (ActiveRewindSession session : new ArrayList<>(ACTIVE_REWINDS.values())) {
				discardGhostDrops(server, session);
				ServerPlayerEntity player = server.getPlayerManager().getPlayer(session.playerUuid);
				if (player != null && !session.restoredFinalState) {
					session.restoredFinalState = true;
					player.setPose(EntityPose.STANDING);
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

	public static boolean isProtectedOrRewinding(ServerPlayerEntity player) {
		if (player == null) return false;
		if (ACTIVE_REWINDS.containsKey(player.getUuid())) {
			return true;
		}
		PlayerHistory hist = PLAYER_HISTORIES.get(player.getUuid());
		MinecraftServer server = player.getEntityWorld().getServer();
		return hist != null && server != null && server.getTicks() < hist.graceUntilTick;
	}

	public static void captureImmediateBaseline(ServerPlayerEntity player) {
		if (player == null || !player.isAlive()) return;
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null) return;
		long tick = server.getTicks();
		PlayerHistory hist = PLAYER_HISTORIES.computeIfAbsent(player.getUuid(), k -> new PlayerHistory());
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
		for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
			PlayerProfile profile = HardcoreStateManager.getProfile(player);
			if (!profile.returnByDeath) continue;

			ActiveRewindSession session = ACTIVE_REWINDS.get(player.getUuid());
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
					player.getEntityWorld().getRegistryKey(),
					player.getX(),
					player.getY(),
					player.getZ(),
					BLOCK_TRACK_RADIUS_SQ
			));
		}
		cachedObservers = built == null ? List.of() : built;
	}

	public static void recordBlockChange(ServerWorld world, BlockPos pos, BlockState newState) {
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

		NbtCompound oldBeNbt = null;
		if (oldState.hasBlockEntity()) {
			BlockEntity be = world.getBlockEntity(pos);
			if (be != null) {
				try {
					oldBeNbt = be.createNbtWithIdentifyingData(world.getRegistryManager());
				} catch (Exception ignored) {
				}
			}
		}

		if (BLOCK_JOURNAL.size() >= MAX_BLOCK_JOURNAL) {
			BLOCK_JOURNAL.pollFirst();
		}
		BLOCK_JOURNAL.addLast(new BlockUndoEntry(
				server.getTicks(),
				world.getRegistryKey(),
				pos.toImmutable(),
				oldState,
				oldBeNbt
		));
	}

	public static void recordExplosionBlocks(World world, List<BlockPos> positions) {
		if (restoringWorld || !(world instanceof ServerWorld serverWorld) || positions == null || positions.isEmpty()) {
			return;
		}
		MinecraftServer server = serverWorld.getServer();
		if (server == null) {
			return;
		}
		long tick = server.getTicks();
		for (BlockPos rawPos : positions) {
			if (rawPos == null) continue;
			BlockPos pos = rawPos.toImmutable();
			BlockState oldState = serverWorld.getBlockState(pos);
			if (oldState.isAir()) {
				continue;
			}
			if (!hasActiveRbdObserverNear(serverWorld, pos)) {
				continue;
			}
			NbtCompound oldBeNbt = null;
			if (oldState.hasBlockEntity()) {
				BlockEntity be = serverWorld.getBlockEntity(pos);
				if (be != null) {
					try {
						oldBeNbt = be.createNbtWithIdentifyingData(serverWorld.getRegistryManager());
					} catch (Exception ignored) {
					}
				}
			}
			if (BLOCK_JOURNAL.size() >= MAX_BLOCK_JOURNAL) {
				BLOCK_JOURNAL.pollFirst();
			}
			BLOCK_JOURNAL.addLast(new BlockUndoEntry(
					tick,
					serverWorld.getRegistryKey(),
					pos,
					oldState,
					oldBeNbt
			));
		}
	}

	public static void recordCreeperPreExplosion(CreeperEntity creeper) {
		if (restoringWorld || creeper == null || !(creeper.getEntityWorld() instanceof ServerWorld serverWorld)) {
			return;
		}
		if (!hasActiveRbdObserverNear(serverWorld, creeper.getBlockPos())) {
			return;
		}
		try {
			NbtWriteView writeView = NbtWriteView.create(ErrorReporter.EMPTY, serverWorld.getRegistryManager());
			if (creeper.saveSelfData(writeView)) {
				NbtCompound nbt = writeView.getNbt();
				nbt.putFloat("Health", creeper.getMaxHealth());
				nbt.putShort("DeathTime", (short) 0);
				nbt.putShort("HurtTime", (short) 0);
				nbt.putShort("Fuse", (short) 30);
				nbt.putByte("ignited", (byte) 0);
				pushEntityDeathRecord(new EntityDeathRecord(
						serverWorld.getServer().getTicks(),
						creeper.getUuid(),
						serverWorld.getRegistryKey(),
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
		if (restoringWorld || entity == null || entity instanceof PlayerEntity || !(entity.getEntityWorld() instanceof ServerWorld serverWorld)) {
			return;
		}
		if (!hasActiveRbdObserverNear(serverWorld, entity.getBlockPos())) {
			return;
		}
		try {
			NbtWriteView writeView = NbtWriteView.create(ErrorReporter.EMPTY, serverWorld.getRegistryManager());
			if (entity.saveSelfData(writeView)) {
				NbtCompound nbt = writeView.getNbt();
				float restoreHp = LAST_KNOWN_ENTITY_HP.getOrDefault(entity.getUuid(), entity.getMaxHealth());
				if (restoreHp <= 0.5F) {
					restoreHp = entity.getMaxHealth();
				}
				nbt.putFloat("Health", Math.min(entity.getMaxHealth(), restoreHp));
				nbt.putShort("DeathTime", (short) 0);
				nbt.putShort("HurtTime", (short) 0);
				nbt.putShort("Fire", (short) 0);
				pushEntityDeathRecord(new EntityDeathRecord(
						serverWorld.getServer().getTicks(),
						entity.getUuid(),
						serverWorld.getRegistryKey(),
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

	public static boolean tryTriggerReturnByDeath(ServerPlayerEntity player, DamageSource source) {
		if (player == null) {
			return false;
		}
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null) {
			return false;
		}
		PlayerProfile profile = HardcoreStateManager.getProfile(player);
		if (!profile.returnByDeath) {
			return false;
		}
		if (ACTIVE_REWINDS.containsKey(player.getUuid())) {
			player.setHealth(1.0F);
			return true;
		}

		long nowTick = server.getTicks();
		if (nowTick < profile.returnByDeathReadyTick) {
			return false;
		}

		PlayerHistory hist = PLAYER_HISTORIES.computeIfAbsent(player.getUuid(), k -> new PlayerHistory());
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

		ServerWorld deathWorld = player.getEntityWorld();
		double deathX = player.getX();
		double deathY = player.getY();
		double deathZ = player.getZ();

		ServerWorld overworld = server.getOverworld();
		long skyDeath = overworld != null ? overworld.getTimeOfDay() : 0L;
		List<TrajectorySample> reversePath = new ArrayList<>();
		reversePath.add(new TrajectorySample(
				nowTick,
				deathWorld.getRegistryKey(),
				deathX,
				deathY,
				deathZ,
				player.getYaw(),
				player.getPitch(),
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
		player.closeHandledScreen();
		List<GhostScatteredDrop> ghostDrops = scatterPlayerInventoryDramatically(player, deathWorld, deathX, deathY, deathZ);

		// Collapse body prone onto ground with white death-poof cloud & death sound (while keeping 1.0F HP so Hardcore never locks!)
		player.setHealth(1.0F);
		player.setPos(deathX, deathY, deathZ);
		player.setPose(EntityPose.SWIMMING);
		player.setPitch(Math.max(-18.0F, Math.min(18.0F, player.getPitch())));
		player.setNoGravity(true);
		player.hurtTime = 10;
		player.maxHurtTime = 10;
		player.setVelocity(0.0D, 0.0D, 0.0D);
		player.knockedBack = true;
		player.fallDistance = 0.0;
		player.setFireTicks(0);

		deathWorld.spawnParticles(ParticleTypes.POOF, deathX, deathY + 0.5D, deathZ, 28, 0.45D, 0.25D, 0.45D, 0.04D);
		deathWorld.playSound(null, deathX, deathY, deathZ, SoundEvents.ENTITY_PLAYER_DEATH, SoundCategory.PLAYERS, 1.0F, 0.92F);

		ActiveRewindSession session = new ActiveRewindSession(
				player.getUuid(),
				nowTick,
				nowTick,
				actualTargetTick,
				rewoundSec,
				deathWorld.getRegistryKey(),
				deathX,
				deathY,
				deathZ,
				player.getPitch(),
				chosenCheckpoint,
				reversePath,
				ghostDrops,
				skyDeath,
				chosenCheckpoint.overworldTimeOfDay
		);
		ACTIVE_REWINDS.put(player.getUuid(), session);
		refreshObserverSnapshot(server);

		String deathMsg;
		try {
			deathMsg = source.getDeathMessage(player).getString();
		} catch (Exception e) {
			deathMsg = player.getName().getString() + " met a fatal end";
		}

		String payloadJson = buildRewindPayloadJson(
				true,
				deathMsg,
				player.getScore(),
				server.getSaveProperties().isHardcore(),
				rewoundSec,
				reversePath
		);
		HardcoreNetworking.sendRewindEvent(player, payloadJson);
		HardcoreToolsMod.LOGGER.info("Return by Death triggered for {} (rewinding {}s over 20s)", player.getName().getString(), rewoundSec);
		return true;
	}

	private static List<GhostScatteredDrop> scatterPlayerInventoryDramatically(ServerPlayerEntity player, ServerWorld world,
																			  double x, double y, double z) {
		List<GhostScatteredDrop> spawned = new ArrayList<>();
		PlayerInventory inv = player.getInventory();
		Random rng = world.getRandom();

		List<ItemStack> allStacks = new ArrayList<>();
		DefaultedList<ItemStack> main = inv.getMainStacks();
		for (int i = 0; i < main.size(); i++) {
			ItemStack s = main.get(i);
			if (!s.isEmpty()) {
				allStacks.add(s.copy());
				main.set(i, ItemStack.EMPTY);
			}
		}
		for (int slot = 36; slot < 40; slot++) {
			ItemStack s = inv.getStack(slot);
			if (!s.isEmpty()) {
				allStacks.add(s.copy());
				inv.setStack(slot, ItemStack.EMPTY);
			}
		}
		ItemStack off = inv.getStack(PlayerInventory.OFF_HAND_SLOT);
		if (!off.isEmpty()) {
			allStacks.add(off.copy());
			inv.setStack(PlayerInventory.OFF_HAND_SLOT, ItemStack.EMPTY);
		}
		player.playerScreenHandler.sendContentUpdates();

		for (ItemStack stack : allStacks) {
			float speed = rng.nextFloat() * 0.36F + 0.08F;
			float yawRad = rng.nextFloat() * ((float) Math.PI * 2.0F);
			double vx = -MathHelper.sin(yawRad) * speed;
			double vz = MathHelper.cos(yawRad) * speed;
			double vy = 0.22D + rng.nextDouble() * 0.14D;

			ItemEntity drop = new ItemEntity(world, x, y + 0.55D, z, stack, vx, vy, vz);
			drop.setPickupDelayInfinite();
			drop.setNeverDespawn();
			drop.setInvulnerable(true);
			drop.addCommandTag(GHOST_DROP_TAG);
			if (world.spawnEntity(drop)) {
				spawned.add(new GhostScatteredDrop(drop.getUuid(), world.getRegistryKey()));
			}
		}
		return spawned;
	}

	private static void tickScatteredDropsReverseSuction(MinecraftServer server, ServerPlayerEntity player,
														 ActiveRewindSession session, long elapsed) {
		if (session.ghostDrops.isEmpty()) {
			return;
		}
		ServerWorld w = server.getWorld(session.deathDimension);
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
					item.setVelocity(item.getVelocity().x * 0.82D, 0.026D, item.getVelocity().z * 0.82D);
					item.knockedBack = true;
					item.velocityDirty = true;
					if (spawnMotes) {
						w.spawnParticles(ParticleTypes.REVERSE_PORTAL, item.getX(), item.getY() + 0.18D, item.getZ(),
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
			boolean sameDim = player != null && player.getEntityWorld().getRegistryKey().equals(session.deathDimension);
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
					w.spawnParticles(ParticleTypes.REVERSE_PORTAL, item.getX(), item.getY() + 0.15D, item.getZ(),
							4, 0.12D, 0.12D, 0.12D, 0.02D);
					item.discard();
					it.remove();
				} else {
					item.setVelocity(dx * pullFactor, dy * pullFactor + 0.03D, dz * pullFactor);
					item.knockedBack = true;
					item.velocityDirty = true;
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
			ServerWorld w = server.getWorld(gd.dimension);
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
		fo.addProperty("dim", s.dimension.getValue().toString());
		fo.addProperty("x", Math.round(s.x * 1000.0D) / 1000.0D);
		fo.addProperty("y", Math.round(s.y * 1000.0D) / 1000.0D);
		fo.addProperty("z", Math.round(s.z * 1000.0D) / 1000.0D);
		fo.addProperty("yaw", Math.round(s.yaw * 100.0F) / 100.0F);
		fo.addProperty("pitch", Math.round(s.pitch * 100.0F) / 100.0F);
		fo.addProperty("sky", s.timeOfDay);
		return fo;
	}

	private static void onServerTick(MinecraftServer server) {
		long tick = server.getTicks();

		if (!ACTIVE_REWINDS.isEmpty()) {
			tickActiveRewinds(server, tick);
		}

		List<ServerPlayerEntity> activeObservers = new ArrayList<>();
		List<CachedRbdObserver> builtSnapshot = null;
		for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
			PlayerProfile profile = HardcoreStateManager.getProfile(player);
			if (profile.returnByDeath) {
				ActiveRewindSession rew = ACTIVE_REWINDS.get(player.getUuid());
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
							player.getEntityWorld().getRegistryKey(),
							player.getX(),
							player.getY(),
							player.getZ(),
							BLOCK_TRACK_RADIUS_SQ
					));
				}
			}

			if (!player.isAlive() || player.isSpectator()) continue;
			PlayerHistory hist = PLAYER_HISTORIES.computeIfAbsent(player.getUuid(), k -> new PlayerHistory());

			if (tick < hist.graceUntilTick) {
				player.setFireTicks(0);
				player.fallDistance = 0.0;
			}

			if (!profile.returnByDeath || ACTIVE_REWINDS.containsKey(player.getUuid())) {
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
			ServerPlayerEntity player = server.getPlayerManager().getPlayer(session.playerUuid);
			if (player == null) {
				discardGhostDrops(server, session);
				it.remove();
				continue;
			}

			long elapsed = nowTick - session.startServerTick;
			player.setFireTicks(0);
			player.fallDistance = 0.0;

			if (elapsed <= ACT1_TICKS) {
				player.setHealth(1.0F);
				player.setPose(EntityPose.SWIMMING);
				player.setVelocity(0.0D, 0.0D, 0.0D);
				player.knockedBack = true;
				player.setNoGravity(true);
				player.fallDistance = 0.0;
				if (session.deathDimension.equals(player.getEntityWorld().getRegistryKey())) {
					player.setPosition(session.deathX, session.deathY, session.deathZ);
				}
				player.setPose(EntityPose.SWIMMING);
				player.setPitch(Math.max(-18.0F, Math.min(18.0F, session.deathPitch)));
				player.hurtTime = elapsed < 14L ? 10 : 0;
				if (elapsed >= 16L && elapsed % 8L == 0L && session.deathDimension.equals(player.getEntityWorld().getRegistryKey())) {
					ServerWorld dw = player.getEntityWorld();
					dw.spawnParticles(ParticleTypes.REVERSE_PORTAL, session.deathX, session.deathY + 0.25D, session.deathZ,
							3, 0.32D, 0.12D, 0.32D, 0.015D);
					if (elapsed % 16L == 0L) {
						dw.spawnParticles(ParticleTypes.POOF, session.deathX, session.deathY + 0.22D, session.deathZ,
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
						player.setPose(EntityPose.STANDING);
						player.setNoGravity(false);
					}
					player.setVelocity(0.0D, 0.0D, 0.0D);
					player.knockedBack = true;
					if (elapsed % 2L == 0L) {
						freezeNearbyHostiles(player, 36.0D);
					}
					continue;
				}

				player.setPose(EntityPose.STANDING);
				player.setNoGravity(false);
				double rawP = (elapsed - rewindStartTick) / (double) REWIND_FLIGHT_TICKS;
				double easedP = easeInOutSine(rawP);
				long span = Math.max(1L, session.deathTick - session.targetTick);
				long currentVirtualTick = Math.round(session.deathTick - easedP * span);

				ServerWorld overworld = server.getOverworld();
				if (overworld != null) {
					long interpSky = Math.round(session.skyTimeAtDeath + (session.skyTimeAtTarget - session.skyTimeAtDeath) * easedP);
					if (interpSky >= 0L) {
						overworld.setTimeOfDay(interpSky);
					}
				}

				rewindWorldSlice(server, player, currentVirtualTick);

				TrajectorySample sample = sampleReversePath(session.reversePath, currentVirtualTick);
				if (sample != null) {
					boolean crossDim = !player.getEntityWorld().getRegistryKey().equals(sample.dimension);
					if (crossDim || elapsed % 8L == 0L) {
						ServerWorld destWorld = server.getWorld(sample.dimension);
						if (destWorld != null) {
							player.teleport(destWorld, sample.x, sample.y, sample.z, Set.of(), sample.yaw, sample.pitch, false);
							player.setVelocity(0.0D, 0.0D, 0.0D);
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
					player.setPose(EntityPose.STANDING);
					player.setNoGravity(false);
					rewindWorldSlice(server, player, session.targetTick);
					restorePlayerFullCheckpoint(server, player, session.targetCheckpoint);

					PlayerProfile profile = HardcoreStateManager.getProfile(player);
					if (profile.returnByDeathCooldown > 0) {
						profile.returnByDeathReadyTick = nowTick + (profile.returnByDeathCooldown * 20L);
					} else {
						profile.returnByDeathReadyTick = 0L;
					}

					PlayerHistory hist = PLAYER_HISTORIES.computeIfAbsent(player.getUuid(), k -> new PlayerHistory());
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
					HardcoreNetworking.sendSyncState(
							player,
							"⏪ Returned by Death (-" + session.rewoundSeconds + "s)",
							true
					);
				}
			}
		}
	}

	private static void rewindWorldSlice(MinecraftServer server, ServerPlayerEntity player, long virtualTick) {
		restoringWorld = true;
		try {
			int particlesSpawned = 0;
			while (!BLOCK_JOURNAL.isEmpty() && BLOCK_JOURNAL.peekLast().tick > virtualTick) {
				BlockUndoEntry b = BLOCK_JOURNAL.pollLast();
				ServerWorld w = server.getWorld(b.dimension);
				if (w == null) continue;

				BlockEntity currentBe = w.getBlockEntity(b.pos);
				if (currentBe != null) {
					if (currentBe instanceof Clearable clearable) {
						clearable.clear();
					}
					w.removeBlockEntity(b.pos);
				}
				w.setBlockState(b.pos, b.oldState, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
				if (b.oldBlockEntityNbt != null && b.oldState.hasBlockEntity()) {
					BlockEntity restoredBe = w.getBlockEntity(b.pos);
					if (restoredBe != null) {
						try {
							restoredBe.read(NbtReadView.create(ErrorReporter.EMPTY, w.getRegistryManager(), b.oldBlockEntityNbt));
							restoredBe.markDirty();
						} catch (Exception ignored) {
						}
					}
				}
				if (particlesSpawned < 16 && w == player.getEntityWorld()) {
					particlesSpawned++;
					w.spawnParticles(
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

			while (!ENTITY_DEATHS.isEmpty() && ENTITY_DEATHS.peekLast().deathTick > virtualTick) {
				EntityDeathRecord rec = ENTITY_DEATHS.pollLast();
				ServerWorld w = server.getWorld(rec.dimension);
				if (w == null) continue;
				Entity existing = w.getEntity(rec.uuid);
				if (existing != null && !(existing instanceof PlayerEntity)) {
					existing.discard();
				}
				try {
					Entity loaded = EntityType.loadEntityWithPassengers(rec.entityNbt, w, SpawnReason.LOAD, e -> {
						e.refreshPositionAndAngles(rec.x, rec.y, rec.z, e.getYaw(), e.getPitch());
						return e;
					});
					if (loaded != null) {
						if (loaded instanceof CreeperEntity creeper) {
							creeper.setFuseSpeed(-1);
						}
						if (loaded instanceof MobEntity mob) {
							mob.setTarget(null);
						}
						w.spawnEntity(loaded);
						w.spawnParticles(ParticleTypes.PORTAL, rec.x, rec.y + 0.8D, rec.z, 12, 0.3D, 0.4D, 0.3D, 0.05D);
					}
				} catch (Exception ignored) {
				}
			}

			ServerWorld pw = player.getEntityWorld();
			long serverNow = server.getTicks();
			Box area = player.getBoundingBox().expand(72.0D);
			for (Entity ent : pw.getOtherEntities(player, area, e -> e != null && !(e instanceof PlayerEntity) && !(e instanceof EnderDragonPart))) {
				if (ent.getCommandTags().contains(GHOST_DROP_TAG)) {
					continue;
				}
				long birthTick = serverNow - ent.age;
				boolean transientType = (ent instanceof ItemEntity)
						|| (ent instanceof ExperienceOrbEntity)
						|| (ent instanceof ProjectileEntity)
						|| (ent instanceof TntEntity);
				if (birthTick > virtualTick && (transientType || !ENTITY_TRACKS.containsKey(ent.getUuid()))) {
					ent.discard();
					continue;
				}

				Deque<EntityTrackSample> track = ENTITY_TRACKS.get(ent.getUuid());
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
					if (targetSample != null && targetSample.dimension.equals(pw.getRegistryKey())) {
						ent.setPosition(targetSample.x, targetSample.y, targetSample.z);
						ent.setYaw(targetSample.yaw);
						ent.setPitch(targetSample.pitch);
						ent.setVelocity(0.0D, 0.0D, 0.0D);
						if (ent instanceof LivingEntity le && le.isAlive()) {
							le.setHealth(Math.min(le.getMaxHealth(), Math.max(1.0F, targetSample.health)));
						}
						if (ent instanceof CreeperEntity cr) {
							cr.setFuseSpeed(-1);
						}
					}
				}
			}
		} finally {
			restoringWorld = false;
		}
	}

	private static void restorePlayerFullCheckpoint(MinecraftServer server, ServerPlayerEntity player, StateCheckpoint cp) {
		restoringWorld = true;
		try {
			ServerWorld destWorld = server.getWorld(cp.dimension);
			if (destWorld == null) {
				destWorld = server.getOverworld();
			}

			double safeX = cp.x;
			double safeY = cp.y;
			double safeZ = cp.z;
			if (safeY < destWorld.getBottomY() + 1) {
				safeY = Math.max(destWorld.getBottomY() + 8, 64.0D);
				BlockPos platCenter = BlockPos.ofFloored(safeX, safeY - 1, safeZ);
				for (int dx = -1; dx <= 1; dx++) {
					for (int dz = -1; dz <= 1; dz++) {
						BlockPos padPos = platCenter.add(dx, 0, dz);
						if (destWorld.getBlockState(padPos).isAir()) {
							destWorld.setBlockState(padPos, Blocks.OBSIDIAN.getDefaultState());
						}
					}
				}
			}

			player.setPose(EntityPose.STANDING);
			player.teleport(destWorld, safeX, safeY, safeZ, Set.of(), cp.yaw, cp.pitch, false);
			player.setVelocity(0.0D, 0.0D, 0.0D);
			player.knockedBack = true;
			player.setFireTicks(0);
			player.fallDistance = 0.0;

			// Restore exact Inventory (Main 36 + Armor 4 + Offhand 1 + Selected Hotbar Slot)
			PlayerInventory inv = player.getInventory();
			DefaultedList<ItemStack> main = inv.getMainStacks();
			for (int i = 0; i < main.size(); i++) {
				main.set(i, i < cp.mainInv.size() ? cp.mainInv.get(i).copy() : ItemStack.EMPTY);
			}
			for (int i = 0; i < 4; i++) {
				inv.setStack(36 + i, i < cp.armorInv.size() ? cp.armorInv.get(i).copy() : ItemStack.EMPTY);
			}
			inv.setStack(PlayerInventory.OFF_HAND_SLOT, !cp.offHandInv.isEmpty() ? cp.offHandInv.get(0).copy() : ItemStack.EMPTY);
			if (cp.selectedSlot >= 0 && cp.selectedSlot < 9) {
				inv.setSelectedSlot(cp.selectedSlot);
			}
			player.playerScreenHandler.sendContentUpdates();

			// Restore Vitals, Hunger & Air
			player.setHealth(Math.min(player.getMaxHealth(), Math.max(4.0F, cp.health)));
			HungerManager hm = player.getHungerManager();
			hm.setFoodLevel(cp.foodLevel);
			hm.setSaturationLevel(cp.saturation);
			((HungerManagerAccessor) hm).hardcoreTools$setExhaustion(cp.exhaustion);
			player.setAir(Math.max(60, cp.air));

			// Restore XP accurately
			player.setExperienceLevel(cp.xpLevel);
			player.experienceProgress = cp.xpProgress;
			player.totalExperience = cp.totalXp;

			// Restore Status Effects + Chrono Grace Resistance
			player.clearStatusEffects();
			for (StatusEffectInstance inst : cp.statusEffects) {
				player.addStatusEffect(new StatusEffectInstance(inst));
			}
			player.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, GRACE_TICKS, 3, false, false, true));
			player.addStatusEffect(new StatusEffectInstance(StatusEffects.FIRE_RESISTANCE, GRACE_TICKS, 0, false, false, false));

			// Restore Overworld Sky Time & Weather
			ServerWorld overworld = server.getOverworld();
			if (overworld != null) {
				if (cp.overworldTimeOfDay >= 0L) {
					overworld.setTimeOfDay(cp.overworldTimeOfDay);
				}
				if (!cp.raining && !cp.thundering) {
					overworld.setWeather(6000, 0, false, false);
				} else {
					overworld.setWeather(0, 6000, cp.raining, cp.thundering);
				}
			}

			destWorld.spawnParticles(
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
			destWorld.spawnParticles(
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
			destWorld.playSound(null, safeX, safeY, safeZ, SoundEvents.ITEM_TOTEM_USE, SoundCategory.PLAYERS, 0.42F, 1.28F);
		} finally {
			restoringWorld = false;
		}
	}

	private static void recordTrajectorySample(ServerPlayerEntity player, PlayerHistory hist, long tick) {
		ServerWorld overworld = player.getEntityWorld().getServer().getOverworld();
		long sky = overworld != null ? overworld.getTimeOfDay() : 0L;
		hist.trajectory.addLast(new TrajectorySample(
				tick,
				player.getEntityWorld().getRegistryKey(),
				player.getX(),
				player.getY(),
				player.getZ(),
				player.getYaw(),
				player.getPitch(),
				sky
		));
	}

	private static void recordStateCheckpoint(ServerPlayerEntity player, PlayerHistory hist, long tick) {
		PlayerInventory inv = player.getInventory();
		DefaultedList<ItemStack> main = inv.getMainStacks();
		List<ItemStack> mainCopy = new ArrayList<>(main.size());
		for (ItemStack s : main) {
			mainCopy.add(s.isEmpty() ? ItemStack.EMPTY : s.copy());
		}
		List<ItemStack> armorCopy = new ArrayList<>(4);
		for (int i = 0; i < 4; i++) {
			ItemStack s = inv.getStack(36 + i);
			armorCopy.add(s.isEmpty() ? ItemStack.EMPTY : s.copy());
		}
		ItemStack off = inv.getStack(PlayerInventory.OFF_HAND_SLOT);
		List<ItemStack> offCopy = List.of(off.isEmpty() ? ItemStack.EMPTY : off.copy());

		List<StatusEffectInstance> effectsCopy = new ArrayList<>();
		for (StatusEffectInstance inst : player.getStatusEffects()) {
			effectsCopy.add(new StatusEffectInstance(inst));
		}

		ServerWorld overworld = player.getEntityWorld().getServer().getOverworld();
		long sky = overworld != null ? overworld.getTimeOfDay() : 0L;
		boolean rain = overworld != null && overworld.isRaining();
		boolean thunder = overworld != null && overworld.isThundering();
		HungerManager hm = player.getHungerManager();

		hist.checkpoints.addLast(new StateCheckpoint(
				tick,
				player.getEntityWorld().getRegistryKey(),
				player.getX(),
				player.getY(),
				player.getZ(),
				player.getYaw(),
				player.getPitch(),
				player.getHealth(),
				hm.getFoodLevel(),
				hm.getSaturationLevel(),
				((HungerManagerAccessor) hm).hardcoreTools$getExhaustion(),
				player.getAir(),
				player.experienceLevel,
				player.experienceProgress,
				player.totalExperience,
				inv.getSelectedSlot(),
				mainCopy,
				armorCopy,
				offCopy,
				effectsCopy,
				sky,
				rain,
				thunder
		));
	}

	private static void recordNearbyEntities(List<ServerPlayerEntity> observers, long tick) {
		for (ServerPlayerEntity player : observers) {
			ServerWorld w = player.getEntityWorld();
			Box box = player.getBoundingBox().expand(ENTITY_TRACK_RADIUS);
			for (LivingEntity le : w.getEntitiesByClass(LivingEntity.class, box, e -> e != null && e.isAlive() && !(e instanceof PlayerEntity))) {
				LAST_KNOWN_ENTITY_HP.put(le.getUuid(), le.getHealth());
				Deque<EntityTrackSample> dq = ENTITY_TRACKS.computeIfAbsent(le.getUuid(), k -> new ArrayDeque<>());
				dq.addLast(new EntityTrackSample(
						tick,
						w.getRegistryKey(),
						le.getX(),
						le.getY(),
						le.getZ(),
						le.getYaw(),
						le.getPitch(),
						le.getHealth()
				));
				while (dq.size() > 220) {
					dq.pollFirst();
				}
			}
		}
	}

	private static void pruneWorldJournals(long minKeepTick) {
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

	private static void freezeNearbyHostiles(ServerPlayerEntity player, double radius) {
		ServerWorld w = player.getEntityWorld();
		Box box = player.getBoundingBox().expand(radius);
		for (MobEntity mob : w.getEntitiesByClass(MobEntity.class, box, Entity::isAlive)) {
			mob.getNavigation().stop();
			mob.setTarget(null);
			mob.setVelocity(0.0D, Math.min(0.0D, mob.getVelocity().y), 0.0D);
			if (mob instanceof CreeperEntity creeper) {
				creeper.setFuseSpeed(-1);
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

	private static boolean hasActiveRbdObserverNear(ServerWorld world, BlockPos pos) {
		List<CachedRbdObserver> obs = cachedObservers;
		if (obs.isEmpty()) {
			return false;
		}
		RegistryKey<World> dim = world.getRegistryKey();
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
