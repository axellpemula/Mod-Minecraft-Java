package com.axell.voidclient.compat;

import com.axell.voidclient.VoidMod;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.stream.Stream;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/**
 * Backwards compatibility for worlds and configs created before the rebrand
 * from "hardcore_tools" (Void Sovereign) to "void_client" (Void Client).
 *
 * <ul>
 *   <li>Old item IDs ({@code hardcore_tools:*}) are aliased to the new namespace, so
 *       items in existing inventories, chests and backpacks keep working.</li>
 *   <li>The per-world state file is renamed on first load.</li>
 *   <li>The custom blueprint folder in the config directory is moved over.</li>
 * </ul>
 *
 * Internal NBT / command-tag keys ({@code hc_custom_weapon}, {@code hc_shadow_soldier}, ...)
 * are intentionally left unchanged so data already stored on entities and items stays valid.
 */
public final class LegacyMigration {
	public static final String LEGACY_MOD_ID = "hardcore_tools";
	public static final String LEGACY_STATE_FILE = "hardcore_tools_state.json";

	private static final String[] LEGACY_ITEMS = {"wheel_of_adaptation", "builder_wand", "blueprint_scanner"};

	private LegacyMigration() {
	}

	/** Must run after the items have been registered. */
	public static void registerItemAliases() {
		for (String path : LEGACY_ITEMS) {
			try {
				BuiltInRegistries.ITEM.addAlias(Identifier.fromNamespaceAndPath(LEGACY_MOD_ID, path), Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, path));
			} catch (RuntimeException e) {
				VoidMod.LOGGER.warn("Could not alias legacy item {}:{}", LEGACY_MOD_ID, path, e);
			}
		}
	}

	/**
	 * Renames {@code hardcore_tools_state.json} to the new state file name when the new one
	 * does not exist yet. Returns {@code true} if a migration happened.
	 */
	public static boolean migrateStateFile(Path newStateFile) {
		if (newStateFile == null || Files.exists(newStateFile)) {
			return false;
		}
		Path legacy = newStateFile.resolveSibling(LEGACY_STATE_FILE);
		if (!Files.isRegularFile(legacy)) {
			return false;
		}
		try {
			Files.move(legacy, newStateFile, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException atomicFailed) {
			try {
				Files.copy(legacy, newStateFile);
			} catch (IOException e) {
				VoidMod.LOGGER.warn("Failed to migrate {} -> {}", legacy, newStateFile, e);
				return false;
			}
		}
		VoidMod.LOGGER.info("Migrated legacy world state {} -> {}", legacy.getFileName(), newStateFile.getFileName());
		return true;
	}

	/** Moves {@code config/hardcore_tools/*} into {@code config/void_client/} (no overwrite). */
	public static void migrateConfigDir() {
		Path configDir = FabricLoader.getInstance().getConfigDir();
		Path legacy = configDir.resolve(LEGACY_MOD_ID);
		if (!Files.isDirectory(legacy)) {
			return;
		}
		Path target = configDir.resolve(VoidMod.MOD_ID);
		try {
			if (!Files.exists(target)) {
				Files.move(legacy, target);
				VoidMod.LOGGER.info("Migrated legacy config folder {} -> {}", legacy, target);
				return;
			}
			// Target already exists: merge file by file, never overwriting newer data.
			try (Stream<Path> walk = Files.walk(legacy)) {
				for (Path src : (Iterable<Path>) walk::iterator) {
					Path dst = target.resolve(legacy.relativize(src).toString());
					if (Files.isDirectory(src)) {
						Files.createDirectories(dst);
					} else if (!Files.exists(dst)) {
						Files.copy(src, dst);
					}
				}
			}
			VoidMod.LOGGER.info("Merged legacy config folder {} into {}", legacy, target);
		} catch (IOException e) {
			VoidMod.LOGGER.warn("Failed to migrate legacy config folder {}", legacy, e);
		}
	}
}
