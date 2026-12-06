/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 */

package com.axell.voidclient.client.compat;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.extensibility.IMixinConfig;

import java.util.Set;
import java.util.TreeSet;

/**
 * TEMPORARY (audit workflow, -Dvoid.mixinAudit=true): once the client has started, loads every target class of the Void
 * mixin configs so each mixin is applied (with defaultRequire 1 a missing injection target fails the class), prints one
 * line per class and exits.
 */
public final class MixinAuditTemp {
	private MixinAuditTemp() {
	}

	public static void install() {
		if (!Boolean.getBoolean("void.mixinAudit")) return;
		ClientLifecycleEvents.CLIENT_STARTED.register(client -> run());
	}

	private static void run() {
		Set<String> targets = new TreeSet<>();
		for (org.spongepowered.asm.mixin.transformer.Config config : Mixins.getConfigs()) {
			IMixinConfig mixinConfig = config.getConfig();
			if (!mixinConfig.getName().startsWith("void_client")) continue;
			for (String target : mixinConfig.getTargets()) targets.add(target.replace('/', '.'));
		}

		int failed = 0;
		System.out.println("VOID-AUDIT targets " + targets.size() + " sodium=" + OptionalMods.SODIUM + " indigo=" + OptionalMods.INDIGO);
		for (String target : targets) {
			try {
				Class.forName(target, false, MixinAuditTemp.class.getClassLoader());
				System.out.println("VOID-AUDIT ok " + target);
			} catch (Throwable t) {
				failed++;
				System.out.println("VOID-AUDIT FAIL " + target);
				for (Throwable c = t; c != null; c = c.getCause()) System.out.println("VOID-AUDIT   " + c);
			}
		}
		System.out.println("VOID-AUDIT done failed=" + failed);
		System.out.flush();
		Runtime.getRuntime().halt(0);
	}
}
