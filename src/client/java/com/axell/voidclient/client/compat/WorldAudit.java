/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 */

package com.axell.voidclient.client.compat;

import com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen;
import com.axell.voidclient.client.meteor.settings.BoolSetting;
import com.axell.voidclient.client.meteor.settings.DoubleSetting;
import com.axell.voidclient.client.meteor.settings.EnumSetting;
import com.axell.voidclient.client.meteor.settings.IntSetting;
import com.axell.voidclient.client.meteor.settings.Setting;
import com.axell.voidclient.client.meteor.settings.SettingGroup;
import com.axell.voidclient.client.meteor.systems.hud.Hud;
import com.axell.voidclient.client.meteor.systems.hud.HudElement;
import com.axell.voidclient.client.meteor.systems.hud.HudElementInfo;
import com.axell.voidclient.client.meteor.systems.hud.screens.HudEditorScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Third part of the CI audit (after ScreenTour): creates a flat singleplayer world and stresses the HUD in it. Every
 * HUD element and preset is added, then every bool / enum / number setting of each element is changed one value per
 * tick while the dashboard shows that element's settings, the HUD editor is opened and the HUD is drawn without a
 * screen. Each change is printed first, so a crash report ends right after the setting that caused it. The HUD is
 * saved at the end; the workflow then starts the client again ("relaunch") to load that HUD during client init.
 */
final class WorldAudit {
	private static final int WORLD_TIMEOUT_TICKS = 20 * 120;

	private static int failures;
	private static boolean started;
	private static boolean inTick;
	private static int phase;
	private static int ticks;
	private static int wait;
	private static final Deque<Step> steps = new ArrayDeque<>();
	/** A long audit part that runs every tick until it returns true (the step queue waits for it). */
	private static java.util.function.BooleanSupplier blocker;

	private record Step(String label, Runnable action, int waitTicks) {
	}

	private WorldAudit() {
	}

	/** Called by ScreenTour after the last screen, {@code previous} = its failure count. */
	static void start(Minecraft mc, int previous) {
		if (started) return;
		started = true;
		failures = previous;
		int loaded = Hud.get().getElements().size();
		if (loaded > 0) {
			// second start of the workflow: the HUD saved by the first run was loaded during client init
			System.out.println("VOID-AUDIT hud relaunch loaded " + loaded + " elements");
			MixinAudit.finish(failures);
			return;
		}
		// the world is created from the next client ticks (top level, like a click), not from inside a queued task:
		// on 1.21.x the create button blocks in a loading loop that never finishes when nested in a task
		phase = 0;
		ClientTickEvents.END_CLIENT_TICK.register(WorldAudit::tick);
	}

	private static void openCreateScreen(Minecraft mc) {
		ScreenTour.progress("world create screen");
		CreateWorldScreen.openFresh(mc, () -> mc.setScreen(new TitleScreen()));
	}

	private static void createWorld(Minecraft mc) {
		if (!(mc.screen instanceof CreateWorldScreen create)) throw new IllegalStateException("CreateWorldScreen not opened: " + mc.screen);
		ScreenTour.progress("world create");
		WorldCreationUiState ui = create.getUiState();
		try {
			ui.setWorldType(new WorldCreationUiState.WorldTypeEntry(
					ui.getSettings().worldgenLoadContext().lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)));
		} catch (Throwable t) {
			System.out.println("VOID-AUDIT world flat preset unavailable, default world: " + t);
		}
		ui.setSeed("1");
		ui.setGenerateStructures(false);
		String label = Component.translatable("selectWorld.create").getString();
		if (!press(create.children(), label)) throw new IllegalStateException("no '" + label + "' button");
	}

	private static boolean press(List<? extends GuiEventListener> widgets, String label) {
		for (GuiEventListener widget : widgets) {
			if (widget instanceof Button button && label.equals(button.getMessage().getString())) {
				button.onPress(new MouseButtonInfo(-1, 0));
				return true;
			}
		}
		return false;
	}

	private static void tick(Minecraft mc) {
		if (inTick) return; // nested client ticks while the world loads
		inTick = true;
		try {
			tickImpl(mc);
		} finally {
			inTick = false;
		}
	}

	private static void tickImpl(Minecraft mc) {
		if (phase == 0 || phase == -1) {
			try {
				if (phase == 0) {
					openCreateScreen(mc);
					phase = -1;
				} else {
					if (!(mc.screen instanceof CreateWorldScreen) && ++ticks < 200) return;
					ticks = 0;
					phase = 1;
					createWorld(mc);
				}
			} catch (Throwable t) {
				fail("world create " + t);
				t.printStackTrace(System.out);
				end();
			}
			return;
		}
		if (phase == 1) {
			if (mc.level != null && mc.player != null && mc.screen == null) {
				ScreenTour.progress("world loaded after " + ticks + " ticks");
				phase = 2;
				ticks = 0;
				buildSteps(mc);
				return;
			}
			if (++ticks % 100 == 0) ScreenTour.progress("world loading, screen=" + (mc.screen == null ? "null" : mc.screen.getClass().getName()));
			if (ticks > WORLD_TIMEOUT_TICKS) {
				fail("world did not load in " + WORLD_TIMEOUT_TICKS + " ticks");
				end();
			}
			return;
		}
		if (phase != 2) return;
		if (mc.player == null) {
			fail("left the world during the HUD audit");
			end();
			return;
		}
		if (blocker != null) {
			boolean done;
			try {
				done = blocker.getAsBoolean();
			} catch (Throwable t) {
				fail("blocking step: " + t);
				t.printStackTrace(System.out);
				done = true;
			}
			if (!done) return;
			blocker = null;
		}
		if (wait > 0) {
			wait--;
			return;
		}
		Step step = steps.poll();
		if (step == null) {
			end();
			return;
		}
		System.out.println("VOID-AUDIT hud " + step.label());
		try {
			step.action().run();
		} catch (Throwable t) {
			fail("hud " + step.label() + ": " + t);
			t.printStackTrace(System.out);
		}
		wait = step.waitTicks();
	}

	private static void buildSteps(Minecraft mc) {
		Hud hud = Hud.get();
		steps.add(new Step("activate", () -> hud.active = true, 2));

		// every element once (settings are changed on these) and every preset
		List<HudElementInfo<?>> infos = new ArrayList<>(hud.infos.values());
		steps.add(new Step("add " + infos.size() + " elements", () -> {
			int i = 0;
			for (HudElementInfo<?> info : infos) {
				hud.add(info, 10 + (i % 6) * 70, 10 + (i / 6) * 40);
				i++;
			}
		}, 5));
		steps.add(new Step("add presets", () -> {
			int i = 0;
			for (HudElementInfo<?> info : infos) {
				for (HudElementInfo<?>.Preset preset : info.presets) {
					hud.add(preset, 20 + (i % 8) * 50, 200 + (i / 8) * 12);
					i++;
				}
			}
		}, 10));
		steps.add(new Step("editor", () -> mc.setScreen(new HudEditorScreen(null)), 20));
		steps.add(new Step("close editor", () -> mc.setScreen(null), 5));

		// settings of one element per type (the presets reuse the same settings)
		steps.add(new Step("settings", () -> {
			List<HudElement> seen = new ArrayList<>();
			for (HudElement e : new ArrayList<>(hud.getElements())) {
				if (seen.stream().anyMatch(o -> o.info == e.info)) continue;
				seen.add(e);
				queueElement(mc, e);
			}
			steps.add(new Step("close dashboard", () -> mc.setScreen(null), 10));
			steps.add(new Step("save", hud::save, 1));
			RbdAudit.queue(mc, WorldAudit::queueRbd);
			steps.add(new Step("combat", () -> blocker = CombatAudit.start(mc), 1));
			steps.add(new Step("move", () -> blocker = MoveAudit.start(mc), 1));
		}, 1));
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void queueElement(Minecraft mc, HudElement e) {
		String name = e.info.name;
		List<Step> list = new ArrayList<>();
		list.add(new Step(name + " dashboard", () -> mc.setScreen(VoidDashboardScreen.forHudElement(e)), 3));
		for (SettingGroup group : e.settings) {
			for (Setting<?> s : group) {
				Setting raw = s;
				String id = name + "." + s.name;
				if (s instanceof BoolSetting b) {
					list.add(new Step("set " + id + "=" + !b.get(), () -> raw.set(!b.get()), 1));
				} else if (s instanceof EnumSetting<?>) {
					for (Object v : ((Enum<?>) s.getDefaultValue()).getDeclaringClass().getEnumConstants()) {
						list.add(new Step("set " + id + "=" + v, () -> raw.set(v), 1));
					}
				} else if (s instanceof IntSetting is) {
					list.add(new Step("set " + id + "=" + is.sliderMin, () -> raw.set(is.sliderMin), 1));
					list.add(new Step("set " + id + "=" + is.sliderMax, () -> raw.set(is.sliderMax), 1));
				} else if (s instanceof DoubleSetting ds) {
					list.add(new Step("set " + id + "=" + ds.sliderMin, () -> raw.set(ds.sliderMin), 1));
					list.add(new Step("set " + id + "=" + ds.sliderMax, () -> raw.set(ds.sliderMax), 1));
				} else {
					continue;
				}
				list.add(new Step("reset " + id, raw::reset, 1));
			}
		}
		list.add(new Step(name + " without screen", () -> mc.setScreen(null), 3));
		list.add(new Step(name + " done", () -> ScreenTour.progress("hud " + name), 0));
		steps.addAll(list);
	}

	/** RbdAudit adds its steps through this (label, action, ticks to wait after it). */
	private static void queueRbd(String label, Runnable action, int waitTicks) {
		steps.add(new Step("rbd " + label, () -> {
			ScreenTour.progress("rbd " + label);
			action.run();
		}, waitTicks));
	}

	static void fail(String what) {
		System.out.println("VOID-AUDIT FAIL " + what);
		failures++;
	}

	private static void end() {
		phase = 3;
		System.out.println("VOID-AUDIT hud elements " + Hud.get().getElements().size());
		MixinAudit.finish(failures);
	}
}
