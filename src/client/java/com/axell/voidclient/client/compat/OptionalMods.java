// Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
package com.axell.voidclient.client.compat;

import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Method;

/** Optional mods detected at runtime (Sodium, Iris, Fabric Indigo, Baritone). Iris is reached by reflection only. */
public final class OptionalMods {
	public static final boolean SODIUM = FabricLoader.getInstance().isModLoaded("sodium");
	public static final boolean IRIS = FabricLoader.getInstance().isModLoaded("iris");
	public static final boolean INDIGO = FabricLoader.getInstance().isModLoaded("fabric-renderer-indigo");
	/** Baritone (Meteor's fork, mod id "baritone"): Excavator, pathing commands, click-to-path, #come with Freecam. */
	public static final boolean BARITONE = FabricLoader.getInstance().isModLoaded("baritone");

	private static Object irisApi;
	private static Method shaderPackInUse;
	private static boolean irisFailed;

	private OptionalMods() {
	}

	/** True when Iris is installed and a shader pack is active (Xray / WallHack then fall back to opacity 0). */
	public static boolean irisShadersInUse() {
		if (!IRIS || irisFailed) return false;
		try {
			if (shaderPackInUse == null) {
				Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
				irisApi = api.getMethod("getInstance").invoke(null);
				shaderPackInUse = api.getMethod("isShaderPackInUse");
			}
			return (boolean) shaderPackInUse.invoke(irisApi);
		} catch (ReflectiveOperationException | RuntimeException e) {
			irisFailed = true;
			return false;
		}
	}
}
