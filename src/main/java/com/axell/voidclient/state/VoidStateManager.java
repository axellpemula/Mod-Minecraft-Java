package com.axell.voidclient.state;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.axell.voidclient.VoidMod;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import net.minecraft.command.DefaultPermissions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.WorldSavePath;

public final class VoidStateManager {
	// Compact (non-pretty) JSON: the state file is machine-read only, pretty-printing
	// only wasted disk I/O on every save. Gson reads both formats identically.
	private static final Gson GSON = new GsonBuilder().create();
	/** Minimum gap between two physical disk writes; mutations inside the window are coalesced. */
	private static final long SAVE_DEBOUNCE_MS = 2000L;
	public static final List<String> ALL_ORE_KEYS = List.of(
			"coal", "copper", "iron", "gold", "redstone", "lapis",
			"diamond", "emerald", "quartz", "nether_gold", "ancient_debris", "amethyst"
	);

	public static class WorldData {
		public boolean allowAllPlayers = true;
		public Boolean instantSmelt = null;
		public boolean orePlusEnabled = false;
		public int orePlusMultiplier = 2;
		public Map<String, Boolean> oreToggles = new LinkedHashMap<>();
		public boolean weaponStudioEnabled = true;
		public double globalWeaponMultiplier = 1.0;
		public Map<String, Double> weaponDamageOverrides = new LinkedHashMap<>();
		public Map<String, Double> weaponSpeedOverrides = new LinkedHashMap<>();
		public Map<String, PlayerProfile> players = new LinkedHashMap<>();

		public void sanitize() {
			if (orePlusMultiplier < 2) orePlusMultiplier = 2;
			if (orePlusMultiplier > 4) orePlusMultiplier = 4;
			if (oreToggles == null) oreToggles = new LinkedHashMap<>();
			for (String key : ALL_ORE_KEYS) {
				oreToggles.putIfAbsent(key, true);
			}
			if (Double.isNaN(globalWeaponMultiplier) || Double.isInfinite(globalWeaponMultiplier) || globalWeaponMultiplier < 0.0) {
				globalWeaponMultiplier = 1.0;
			}
			if (Double.isNaN(globalWeaponMultiplier) || globalWeaponMultiplier > 10000.0) {
				globalWeaponMultiplier = 10000.0;
			}
			if (weaponDamageOverrides == null) weaponDamageOverrides = new LinkedHashMap<>();
			weaponDamageOverrides.entrySet().removeIf(e ->
					e.getKey() == null || e.getValue() == null
					|| Double.isNaN(e.getValue()) || Double.isInfinite(e.getValue()) || e.getValue() < 0.0);
			if (weaponSpeedOverrides == null) weaponSpeedOverrides = new LinkedHashMap<>();
			weaponSpeedOverrides.entrySet().removeIf(e ->
					e.getKey() == null || e.getValue() == null
					|| Double.isNaN(e.getValue()) || Double.isInfinite(e.getValue()) || e.getValue() <= 0.0);
			if (players == null) players = new LinkedHashMap<>();
			boolean migratedSmelt = false;
			for (PlayerProfile profile : players.values()) {
				if (profile != null) {
					if (profile.veinAutoSmelt) {
						migratedSmelt = true;
						profile.veinAutoSmelt = false;
					}
					profile.sanitize();
				}
			}
			if (instantSmelt == null) {
				instantSmelt = migratedSmelt;
			}
		}
	}

	private static volatile MinecraftServer activeServer;
	private static volatile WorldData activeData;
	private static long lastSaveMs = 0L;
	private static boolean savePending = false;

	private VoidStateManager() {
	}

	public static synchronized WorldData get(MinecraftServer server) {
		if (activeServer != server || activeData == null) {
			activeServer = server;
			activeData = load(server);
		}
		return activeData;
	}

	public static synchronized PlayerProfile getProfile(ServerPlayerEntity player) {
		WorldData data = get(player.getEntityWorld().getServer());
		String uuid = player.getUuidAsString();
		PlayerProfile profile = data.players.computeIfAbsent(uuid, k -> {
			PlayerProfile created = new PlayerProfile();
			created.sanitize();
			return created;
		});
		// sanitize() is a no-op unless a mutation re-armed needsSanitize (see PlayerProfile).
		if (profile.needsSanitize) {
			profile.sanitize();
		}
		return profile;
	}

	public static synchronized boolean isOreBoosted(MinecraftServer server, String oreKey) {
		WorldData data = get(server);
		return data.orePlusEnabled && Boolean.TRUE.equals(data.oreToggles.getOrDefault(oreKey, true));
	}

	public static boolean isInstantSmeltEnabled(MinecraftServer server) {
		if (server == null) {
			return false;
		}
		WorldData fast = (activeServer == server) ? activeData : null;
		if (fast != null) {
			return Boolean.TRUE.equals(fast.instantSmelt);
		}
		synchronized (VoidStateManager.class) {
			return Boolean.TRUE.equals(get(server).instantSmelt);
		}
	}

	public static synchronized boolean canUseTools(ServerPlayerEntity player) {
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null) return false;
		if (server.isSingleplayer()
				|| server.isHost(player.getPlayerConfigEntry())
				|| player.getPermissions().hasPermission(DefaultPermissions.GAMEMASTERS)) {
			return true;
		}
		return get(server).allowAllPlayers;
	}

	private static Path getStateFile(MinecraftServer server) {
		return server.getSavePath(WorldSavePath.ROOT).resolve("void_client_state.json");
	}

	private static WorldData load(MinecraftServer server) {
		Path path = getStateFile(server);
		com.axell.voidclient.compat.LegacyMigration.migrateStateFile(path);
		if (Files.exists(path)) {
			try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
				WorldData loaded = GSON.fromJson(reader, WorldData.class);
				if (loaded != null) {
					loaded.sanitize();
					return loaded;
				}
			} catch (Exception e) {
				VoidMod.LOGGER.warn("Failed to read void_client_state.json, creating fresh state", e);
			}
		}
		WorldData fresh = new WorldData();
		fresh.sanitize();
		return fresh;
	}

	/**
	 * Marks state dirty and writes at most once per {@link #SAVE_DEBOUNCE_MS}.
	 * Bursts of toggles (Dashboard clicks, per-second Adaptation ticks, System Quest
	 * progress) previously rewrote the whole JSON file synchronously on the server
	 * thread for every single mutation. Call {@link #flushPendingSave} on server
	 * stopping (and periodically from a tick) so no mutation is ever lost.
	 */
	public static synchronized void save(MinecraftServer server) {
		if (server == null || activeData == null) return;
		long now = System.currentTimeMillis();
		if (savePending || (lastSaveMs != 0L && now - lastSaveMs < SAVE_DEBOUNCE_MS)) {
			savePending = true;
			return;
		}
		writeNow(server);
	}

	/** Writes immediately if a debounced mutation is still pending. */
	public static synchronized void flushPendingSave(MinecraftServer server) {
		if (server == null || activeData == null || !savePending) return;
		writeNow(server);
	}

	private static void writeNow(MinecraftServer server) {
		Path path = getStateFile(server);
		try {
			Files.createDirectories(path.getParent());
			// Atomic replace via temp file: a crash mid-write can no longer corrupt the state.
			Path tmp = path.resolveSibling("void_client_state.json.tmp");
			try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
				GSON.toJson(activeData, writer);
			}
			Files.move(tmp, path, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			lastSaveMs = System.currentTimeMillis();
			savePending = false;
		} catch (IOException e) {
			VoidMod.LOGGER.error("Failed to save void_client_state.json", e);
		}
	}

	public static synchronized void clearCache() {
		activeServer = null;
		activeData = null;
		savePending = false;
		lastSaveMs = 0L;
	}
}
