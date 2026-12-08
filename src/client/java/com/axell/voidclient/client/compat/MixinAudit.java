/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 */

package com.axell.voidclient.client.compat;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * CI mixin audit (.github/workflows/audit.yml, only with -Dvoid.mixinAudit=true): once the client has started, loads
 * every target class of the Void mixin configs (read from the {@code @Mixin} annotations, including the per-version and
 * Sodium / Indigo mixins of VoidMixinPlugin) so each mixin is applied. With defaultRequire 1 a missing injection target
 * fails its class, which would otherwise only show up as a crash in game. Prints one line per class, then walks
 * through the menus (ScreenTour) to catch black screens and hangs, and exits.
 */
public final class MixinAudit {
	private MixinAudit() {
	}

	public static void install() {
		if (!Boolean.getBoolean("void.mixinAudit")) return;
		ClientLifecycleEvents.CLIENT_STARTED.register(client -> run());
	}

	private static void run() {
		Set<String> targets = new TreeSet<>();
		List<String> mixins = new ArrayList<>();
		for (String config : new String[] {"void_client.mixins.json", "void_client.client.mixins.json"}) {
			try (InputStream in = MixinAudit.class.getClassLoader().getResourceAsStream(config)) {
				JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
				String pkg = json.get("package").getAsString();
				for (String side : new String[] {"mixins", "client", "server"}) {
					if (!json.has(side)) continue;
					for (JsonElement e : json.getAsJsonArray(side)) mixins.add(pkg + "." + e.getAsString());
				}
				if (config.equals("void_client.client.mixins.json")) for (String late : new VoidMixinPlugin().getMixins()) mixins.add(pkg + "." + late);
			} catch (Throwable t) {
				System.out.println("VOID-AUDIT FAIL config " + config + " " + t);
			}
		}
		for (String mixin : mixins) {
			try (InputStream in = MixinAudit.class.getClassLoader().getResourceAsStream(mixin.replace('.', '/') + ".class")) {
				ClassNode node = new ClassNode();
				new ClassReader(in.readAllBytes()).accept(node, ClassReader.SKIP_CODE);
				List<AnnotationNode> annotations = new ArrayList<>();
				if (node.invisibleAnnotations != null) annotations.addAll(node.invisibleAnnotations);
				if (node.visibleAnnotations != null) annotations.addAll(node.visibleAnnotations);
				for (AnnotationNode a : annotations) {
					if (!a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;") || a.values == null) continue;
					for (int i = 0; i < a.values.size(); i += 2) {
						Object v = a.values.get(i + 1);
						if (!(v instanceof List<?> list)) continue;
						for (Object o : list) {
							if (o instanceof Type type) targets.add(type.getClassName());
							else if (o instanceof String str) targets.add(str.replace('/', '.'));
						}
					}
				}
			} catch (Throwable t) {
				System.out.println("VOID-AUDIT FAIL mixin " + mixin + " " + t);
			}
		}
		System.out.println("VOID-AUDIT mixins " + mixins.size());

		int failed = 0;
		System.out.println("VOID-AUDIT targets " + targets.size() + " sodium=" + OptionalMods.SODIUM + " indigo=" + OptionalMods.INDIGO);
		for (String target : targets) {
			try {
				Class.forName(target, false, MixinAudit.class.getClassLoader());
				System.out.println("VOID-AUDIT ok " + target);
			} catch (Throwable t) {
				failed++;
				System.out.println("VOID-AUDIT FAIL " + target);
				for (Throwable c = t; c != null; c = c.getCause()) System.out.println("VOID-AUDIT   " + c);
			}
		}
		mixinFailures = failed;
		ScreenTour.start();
	}

	static int mixinFailures;

	/** Final line the workflow checks; ends the client. */
	static void finish(int extraFailures) {
		System.out.println("VOID-AUDIT done failed=" + (mixinFailures + extraFailures));
		System.out.flush();
		Runtime.getRuntime().halt(0);
	}
}
