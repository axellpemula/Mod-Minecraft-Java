package com.axell.voidclient.client.gui.dashboard;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

import com.axell.voidclient.VoidMod;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Client-only dashboard preferences: favourite pages and the last category.
 * Module favourites live on the module itself (saved with the module system).
 */
final class DashboardPrefs {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("void_client").resolve("dashboard.json");

	static final Set<String> favoritePages = new LinkedHashSet<>();
	static NavCategory category = NavCategory.COMBAT;
	private static boolean loaded;

	private DashboardPrefs() {
	}

	static void load() {
		if (loaded) return;
		loaded = true;
		if (!Files.isRegularFile(FILE)) return;
		try (Reader r = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
			JsonObject o = GSON.fromJson(r, JsonObject.class);
			if (o == null) return;
			if (o.has("favorites") && o.get("favorites").isJsonArray()) {
				for (JsonElement e : o.getAsJsonArray("favorites")) favoritePages.add(e.getAsString());
			}
			if (o.has("category")) category = NavCategory.byName(o.get("category").getAsString());
		} catch (Exception e) {
			VoidMod.LOGGER.warn("Could not read {}", FILE, e);
		}
	}

	static void save() {
		JsonObject o = new JsonObject();
		JsonArray favs = new JsonArray();
		favoritePages.forEach(favs::add);
		o.add("favorites", favs);
		o.addProperty("category", category.name().toLowerCase(java.util.Locale.ROOT));
		try {
			Files.createDirectories(FILE.getParent());
			try (Writer w = Files.newBufferedWriter(FILE, StandardCharsets.UTF_8)) {
				GSON.toJson(o, w);
			}
		} catch (Exception e) {
			VoidMod.LOGGER.warn("Could not write {}", FILE, e);
		}
	}

	static boolean isFavorite(String pageKey) {
		return favoritePages.contains(pageKey);
	}

	static void toggleFavorite(String pageKey) {
		if (!favoritePages.remove(pageKey)) favoritePages.add(pageKey);
		save();
	}
}
