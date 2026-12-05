package com.axell.voidclient.client;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

import com.axell.voidclient.VoidMod;
import com.axell.voidclient.state.settings.SettingsRegistry;
import com.google.gson.JsonObject;

/**
 * Client half of {@link SettingsRegistry}: copies every registered setting from the
 * sync JSON into the {@link ClientStateSnapshot} field of the same name.
 *
 * <p>Fields are resolved once (by name, via reflection) so the Dashboard keeps reading
 * plain fields such as {@code s.veinMiner}. A missing or mistyped field is logged and
 * skipped instead of crashing; CI ({@code check-settings.sh}) catches it before release.
 */
final class ClientSettings {
	private ClientSettings() {}

	private record Binding(SettingsRegistry.Setting setting, Field field) {}

	private static final List<Binding> BINDINGS = bind();

	private static List<Binding> bind() {
		List<Binding> out = new ArrayList<>();
		for (SettingsRegistry.Setting s : SettingsRegistry.ALL) {
			Class<?> want = (s instanceof SettingsRegistry.BoolSetting) ? boolean.class : int.class;
			try {
				Field f = ClientStateSnapshot.class.getField(s.key);
				if (f.getType() != want || Modifier.isStatic(f.getModifiers()) || Modifier.isFinal(f.getModifiers())) {
					VoidMod.LOGGER.error("[settings] ClientStateSnapshot.{} must be a public non-final {} field", s.key, want);
					continue;
				}
				out.add(new Binding(s, f));
			} catch (NoSuchFieldException e) {
				VoidMod.LOGGER.error("[settings] ClientStateSnapshot is missing public field '{}' for setting {}", s.key, s.action);
			}
		}
		return List.copyOf(out);
	}

	/** Applies every registered setting present in {@code json} to {@code snap}. */
	static void applyAll(JsonObject json, ClientStateSnapshot snap) {
		for (Binding b : BINDINGS) {
			try {
				if (b.setting instanceof SettingsRegistry.BoolSetting bool) {
					b.field.setBoolean(snap, bool.read(json, b.field.getBoolean(snap)));
				} else if (b.setting instanceof SettingsRegistry.IntSetting num) {
					b.field.setInt(snap, num.read(json, b.field.getInt(snap)));
				}
			} catch (IllegalAccessException e) {
				VoidMod.LOGGER.error("[settings] cannot write ClientStateSnapshot.{}", b.setting.key, e);
			}
		}
	}
}
