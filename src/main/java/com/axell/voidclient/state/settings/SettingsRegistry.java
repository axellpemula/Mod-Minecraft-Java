package com.axell.voidclient.state.settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.ObjIntConsumer;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

import com.axell.voidclient.state.PlayerProfile;
import com.google.gson.JsonObject;

/**
 * Declarative registry for the "simple" Dashboard settings: a toggle or slider
 * whose whole server-side life is "flip/set a {@link PlayerProfile} field, save,
 * toast, sync".
 *
 * <p>One {@code toggle(...)}/{@code slider(...)} line here replaces what used to be
 * five hand-written places:
 * <ul>
 *   <li>the {@code case "action" -> {...}} in {@code ActionDispatcher} (handled by {@link #byAction}),</li>
 *   <li>the {@code root.addProperty(...)} in {@code VoidNetworking} sync (handled by {@link #writeAll}),</li>
 *   <li>the {@code this.x = bool(r, "x", x)} parse in {@code ClientStateSnapshot.applyJson}
 *       (handled by {@code ClientSettings.applyAll}, which binds by field name).</li>
 * </ul>
 *
 * <h2>Adding a setting</h2>
 * <ol>
 *   <li>Add the field to {@link PlayerProfile} (clamp ints in {@code sanitize()}).</li>
 *   <li>Add a public field <b>with the same name and type</b> to {@code ClientStateSnapshot}.</li>
 *   <li>Add one line below.</li>
 *   <li>Draw the card in the Dashboard tab and send the action id
 *       ({@code sendAction(id, new JsonObject())} for toggles, {@code sendIntAction(id, v)} for sliders).</li>
 * </ol>
 * The JSON sync key is the field name. CI ({@code .github/scripts/check-settings.sh}) verifies
 * that every key has matching fields in both classes.
 *
 * <p>Settings with side effects (Fullbright, Immortal, Return by Death, Time Stop, world-level
 * rules, ...) stay hand-written in {@code ActionDispatcher}.
 */
public final class SettingsRegistry {
	private SettingsRegistry() {}

	private static final List<Setting> ALL_MUTABLE = new ArrayList<>();
	private static final Map<String, Setting> BY_ACTION = new LinkedHashMap<>();
	public static final List<Setting> ALL = Collections.unmodifiableList(ALL_MUTABLE);

	static {
		// ── Protection ──
		toggle("toggle_autototem_offhand", "autoTotemOffhand", "Offhand Auto-Refill",
				p -> p.autoTotemOffhand, (p, v) -> p.autoTotemOffhand = v);
		toggle("toggle_panic_saver", "panicSaver", "Panic Low-HP Saver",
				p -> p.panicSaver, (p, v) -> p.panicSaver = v);
		slider("set_rbd_seconds", "returnByDeathSeconds", "Rewind Window", "s",
				p -> p.returnByDeathSeconds, (p, v) -> p.returnByDeathSeconds = v);

		// ── Vein & Tree ──
		toggle("toggle_vein", "veinMiner", "Vein Miner",
				p -> p.veinMiner, (p, v) -> p.veinMiner = v);
		toggle("toggle_tree", "treeCapitator", "Tree Capitator",
				p -> p.treeCapitator, (p, v) -> p.treeCapitator = v);
		toggle("toggle_autocollect", "veinAutoCollect", "Auto-Collect Drops",
				p -> p.veinAutoCollect, (p, v) -> p.veinAutoCollect = v);
		toggle("toggle_leafdecay", "fastLeafDecay", "Fast Leaf Decay",
				p -> p.fastLeafDecay, (p, v) -> p.fastLeafDecay = v);
		slider("set_vein_max", "veinMaxBlocks", "Max Chain Blocks", "",
				p -> p.veinMaxBlocks, (p, v) -> p.veinMaxBlocks = v);

		// ── Sneak Grow ──
		toggle("toggle_sneakgrow", "sneakGrow", "Sneak Grow",
				p -> p.sneakGrow, (p, v) -> p.sneakGrow = v);
		toggle("toggle_sneak_instant", "sneakGrowInstant", "Sneak Grow Mode", "Instant", "Stage",
				p -> p.sneakGrowInstant, (p, v) -> p.sneakGrowInstant = v);
		toggle("toggle_sneak_particles", "sneakGrowParticles", "Grow Particles",
				p -> p.sneakGrowParticles, (p, v) -> p.sneakGrowParticles = v);
		slider("set_sneak_radius", "sneakGrowRadius", "Sneak Grow Radius", " blocks",
				p -> p.sneakGrowRadius, (p, v) -> p.sneakGrowRadius = v);
		slider("set_sneak_speed", "sneakGrowSpeed", "Sneak Grow Speed", "",
				p -> p.sneakGrowSpeed, (p, v) -> p.sneakGrowSpeed = v);

		// ── Weapons / Aim ──
		toggle("toggle_aimbot", "aimbotEnabled", "🎯 Aimbot",
				p -> p.aimbotEnabled, (p, v) -> p.aimbotEnabled = v);
		toggle("toggle_aim_silent", "aimSilentEnabled", "🎯 Aim Silent",
				p -> p.aimSilentEnabled, (p, v) -> p.aimSilentEnabled = v);
		toggle("toggle_aim_fov_circle", "aimShowFovCircle", "HUD FOV Circle", "SHOWN", "HIDDEN",
				p -> p.aimShowFovCircle, (p, v) -> p.aimShowFovCircle = v);
		toggle("toggle_aim_visible", "aimVisibleOnly", "Visible Target Only",
				p -> p.aimVisibleOnly, (p, v) -> p.aimVisibleOnly = v);
		toggle("toggle_auto_crit", "autoCritEnabled", "⚡ Auto Critical",
				p -> p.autoCritEnabled, (p, v) -> p.autoCritEnabled = v);
		toggle("toggle_aim_weapon_only", "aimWeaponOnly", "Hold Weapon Only",
				p -> p.aimWeaponOnly, (p, v) -> p.aimWeaponOnly = v);
		slider("set_aim_fov", "aimFovDegrees", "FOV Circle Radius", "°",
				p -> p.aimFovDegrees, (p, v) -> p.aimFovDegrees = v);
		slider("set_aim_speed", "aimSmoothSpeed", "Aimbot Lock Speed", "%",
				p -> p.aimSmoothSpeed, (p, v) -> p.aimSmoothSpeed = v);
		slider("set_aim_reach", "aimMaxReach", "Melee Aim Reach", " blocks",
				p -> p.aimMaxReach, (p, v) -> p.aimMaxReach = v);

		// ── Enchant ──
		toggle("toggle_bypass_conflicts", "bypassEnchantConflicts", "God Stack (Bypass Conflicts)",
				p -> p.bypassEnchantConflicts, (p, v) -> p.bypassEnchantConflicts = v);
	}

	/** The registered setting for a Dashboard action id, or {@code null} if it is hand-written. */
	public static Setting byAction(String action) {
		return action == null ? null : BY_ACTION.get(action);
	}

	/** Writes every registered setting of {@code profile} into the sync JSON. */
	public static void writeAll(PlayerProfile profile, JsonObject out) {
		for (Setting s : ALL_MUTABLE) {
			s.write(profile, out);
		}
	}

	// ── Registration helpers ──────────────────────────────────────────────

	private static void toggle(String action, String key, String label,
			Predicate<PlayerProfile> get, BiConsumer<PlayerProfile, Boolean> set) {
		toggle(action, key, label, "ON", "OFF", get, set);
	}

	private static void toggle(String action, String key, String label, String onText, String offText,
			Predicate<PlayerProfile> get, BiConsumer<PlayerProfile, Boolean> set) {
		register(new BoolSetting(action, key, label, onText, offText, get, set));
	}

	private static void slider(String action, String key, String label, String suffix,
			ToIntFunction<PlayerProfile> get, ObjIntConsumer<PlayerProfile> set) {
		register(new IntSetting(action, key, label, suffix, get, set));
	}

	private static void register(Setting s) {
		if (BY_ACTION.putIfAbsent(s.action, s) != null) {
			throw new IllegalStateException("Duplicate setting action id: " + s.action);
		}
		for (Setting other : ALL_MUTABLE) {
			if (other.key.equals(s.key)) {
				throw new IllegalStateException("Duplicate setting key: " + s.key);
			}
		}
		ALL_MUTABLE.add(s);
	}

	// ── Setting types ──────────────────────────────────────────────────────

	public abstract static sealed class Setting permits BoolSetting, IntSetting {
		/** Dashboard action id sent by the client (e.g. {@code "toggle_vein"}). */
		public final String action;
		/** Sync JSON key; also the field name in PlayerProfile and ClientStateSnapshot. */
		public final String key;
		/** Toast label shown after a change. */
		public final String label;

		Setting(String action, String key, String label) {
			this.action = action;
			this.key = key;
			this.label = label;
		}

		/** Server: applies the Dashboard action to the profile and returns the toast text. Caller saves. */
		public abstract String apply(PlayerProfile profile, JsonObject payload);

		/** Server: writes the current value into the sync JSON. */
		public abstract void write(PlayerProfile profile, JsonObject out);
	}

	public static final class BoolSetting extends Setting {
		public final String onText;
		public final String offText;
		private final Predicate<PlayerProfile> get;
		private final BiConsumer<PlayerProfile, Boolean> set;

		BoolSetting(String action, String key, String label, String onText, String offText,
				Predicate<PlayerProfile> get, BiConsumer<PlayerProfile, Boolean> set) {
			super(action, key, label);
			this.onText = onText;
			this.offText = offText;
			this.get = get;
			this.set = set;
		}

		public boolean get(PlayerProfile profile) {
			return get.test(profile);
		}

		@Override
		public String apply(PlayerProfile profile, JsonObject payload) {
			boolean next = !get.test(profile);
			set.accept(profile, next);
			return label + ": " + (get.test(profile) ? onText : offText);
		}

		@Override
		public void write(PlayerProfile profile, JsonObject out) {
			out.addProperty(key, get.test(profile));
		}

		/** Reads this setting from a sync JSON object, falling back to {@code def}. */
		public boolean read(JsonObject in, boolean def) {
			try {
				return (in.has(key) && !in.get(key).isJsonNull()) ? in.get(key).getAsBoolean() : def;
			} catch (Exception e) {
				return def;
			}
		}
	}

	public static final class IntSetting extends Setting {
		/** Appended to the value in the toast (e.g. {@code "s"}, {@code " blocks"}). */
		public final String suffix;
		private final ToIntFunction<PlayerProfile> get;
		private final ObjIntConsumer<PlayerProfile> set;

		IntSetting(String action, String key, String label, String suffix,
				ToIntFunction<PlayerProfile> get, ObjIntConsumer<PlayerProfile> set) {
			super(action, key, label);
			this.suffix = suffix;
			this.get = get;
			this.set = set;
		}

		public int get(PlayerProfile profile) {
			return get.applyAsInt(profile);
		}

		@Override
		public String apply(PlayerProfile profile, JsonObject payload) {
			set.accept(profile, readInt(payload, "value", get.applyAsInt(profile)));
			profile.sanitize();
			return label + ": " + get.applyAsInt(profile) + suffix;
		}

		@Override
		public void write(PlayerProfile profile, JsonObject out) {
			out.addProperty(key, get.applyAsInt(profile));
		}

		/** Reads this setting from a sync JSON object, falling back to {@code def}. */
		public int read(JsonObject in, int def) {
			return readInt(in, key, def);
		}

		private static int readInt(JsonObject o, String k, int def) {
			try {
				return (o != null && o.has(k) && !o.get(k).isJsonNull()) ? o.get(k).getAsInt() : def;
			} catch (Exception e) {
				return def;
			}
		}
	}
}
