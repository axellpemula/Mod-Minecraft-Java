/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 */

package com.axell.voidclient.client.compat;

import com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Second part of the CI audit (MixinAudit): after the loading overlay, checks the screen the game opened by itself
 * (the workflow writes an options.txt without accessibility onboarding, like an existing install), then shows the
 * fading title screen, the multiplayer screen
 * and the dashboard's Accounts page for a few seconds each and reads back the frame to check that something was
 * drawn (a black screen without a crash would otherwise pass), then hands over to WorldAudit. A watchdog prints every thread's stack when the
 * tour stops moving (render thread stuck), then ends the client.
 */
final class ScreenTour {
	private static final int TICKS_PER_SCREEN = 60;
	private static final long HANG_MS = 90_000;

	private static final AtomicInteger FRAMES = new AtomicInteger();
	private static volatile long lastProgress = System.currentTimeMillis();
	private static volatile String state = "loading";
	private static volatile boolean capturing;
	private static int step;
	private static int ticks;
	private static int failures;
	private static boolean handedOff;

	private ScreenTour() {
	}

	static void start() {
		System.out.println("VOID-AUDIT screen tour start");
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) ->
				ScreenEvents.afterRender(screen).register((scr, ctx, mx, my, delta) -> FRAMES.incrementAndGet()));
		ClientTickEvents.END_CLIENT_TICK.register(ScreenTour::tick);

		Thread watchdog = new Thread(ScreenTour::watch, "Void audit watchdog");
		watchdog.setDaemon(true);
		watchdog.start();
	}

	private static void tick(Minecraft mc) {
		if (capturing || handedOff) return;
		if (step == 0) {
			if (mc.getOverlay() != null) return;
			progress("overlay gone, screen=" + name(mc.screen));
			next(); // step 1 looks at the screen the game opened itself
			return;
		}
		if (++ticks < TICKS_PER_SCREEN) return;

		String screen = name(mc.screen);
		int frames = FRAMES.getAndSet(0);
		System.out.println("VOID-AUDIT screen " + screen + " frames=" + frames + " ticks=" + ticks);
		if (mc.screen == null && mc.level == null) {
			System.out.println("VOID-AUDIT FAIL screen none: no screen and no world after loading (black screen)");
			failures++;
		}
		if (frames == 0) {
			System.out.println("VOID-AUDIT FAIL screen " + screen + " rendered no frames");
			failures++;
		}
		capture(mc, screen, () -> {
			switch (step) {
				case 1 -> mc.setScreen(new TitleScreen(true));
				case 2 -> mc.setScreen(new JoinMultiplayerScreen(new TitleScreen()));
				case 3 -> mc.setScreen(VoidDashboardScreen.forAccounts(new TitleScreen()));
				default -> {
					handedOff = true;
					WorldAudit.start(mc, failures);
					return;
				}
			}
			next();
		});
	}

	private static void next() {
		step++;
		ticks = 0;
		FRAMES.set(0);
		progress("step " + step);
	}

	static void progress(String what) {
		state = what;
		lastProgress = System.currentTimeMillis();
		System.out.println("VOID-AUDIT screen " + what);
	}

	private static String name(Screen screen) {
		return screen == null ? "null" : screen.getClass().getName();
	}

	/**
	 * Reads the main render target back (Screenshot#takeScreenshot). Found by its parameters, not its name: they vary
	 * per version and the release jar runs with intermediary names.
	 */
	private static void capture(Minecraft mc, String screen, Runnable then) {
		Method take = null;
		for (Method m : Screenshot.class.getMethods()) {
			Class<?>[] p = m.getParameterTypes();
			if (!java.lang.reflect.Modifier.isStatic(m.getModifiers()) || p.length < 2 || p[p.length - 1] != Consumer.class) continue;
			if (!p[0].isInstance(mc.getMainRenderTarget())) continue;
			boolean ints = true;
			for (int i = 1; i < p.length - 1; i++) ints &= p[i] == int.class;
			if (ints) take = m;
		}
		if (take == null) {
			System.out.println("VOID-AUDIT screen " + screen + " capture unavailable");
			then.run();
			return;
		}

		Object[] args = new Object[take.getParameterCount()];
		args[0] = mc.getMainRenderTarget();
		for (int i = 1; i < args.length - 1; i++) args[i] = 1;
		capturing = true;
		args[args.length - 1] = (Consumer<NativeImage>) image -> mc.execute(() -> {
			try (image) {
				report(screen, image);
			} catch (Throwable t) {
				System.out.println("VOID-AUDIT screen " + screen + " capture failed " + t);
			}
			capturing = false;
			then.run();
		});
		try {
			take.invoke(null, args);
		} catch (Throwable t) {
			System.out.println("VOID-AUDIT screen " + screen + " capture failed " + t);
			capturing = false;
			then.run();
		}
	}

	private static void report(String screen, NativeImage image) throws ReflectiveOperationException {
		// NativeImage#getPixel (ARGB) by name in dev; with intermediary names the first int(int, int) method
		Method pixel = null;
		for (Method m : NativeImage.class.getMethods()) {
			Class<?>[] p = m.getParameterTypes();
			if (m.getReturnType() != int.class || p.length != 2 || p[0] != int.class || p[1] != int.class) continue;
			if (m.getName().equals("getPixel")) {
				pixel = m;
				break;
			}
			if (pixel == null) pixel = m;
		}
		if (pixel == null) throw new NoSuchMethodException("NativeImage pixel getter");
		int w = image.getWidth(), h = image.getHeight(), lit = 0, total = 0;
		for (int y = 0; y < h; y += 4) {
			for (int x = 0; x < w; x += 4) {
				int c = (int) pixel.invoke(image, x, y);
				int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
				if (r + g + b > 30) lit++;
				total++;
			}
		}
		int percent = total == 0 ? 0 : lit * 100 / total;
		System.out.println("VOID-AUDIT screen " + screen + " size=" + w + "x" + h + " lit=" + percent + "%");
		if (percent < 5) {
			System.out.println("VOID-AUDIT FAIL screen " + screen + " is black");
			failures++;
		}
	}

	private static void watch() {
		while (true) {
			try {
				Thread.sleep(5_000);
			} catch (InterruptedException e) {
				return;
			}
			long idle = System.currentTimeMillis() - lastProgress;
			System.out.println("VOID-AUDIT screen watchdog state=" + state + " idle=" + idle / 1000 + "s frames=" + FRAMES.get());
			if (idle < HANG_MS) continue;

			System.out.println("VOID-AUDIT FAIL screen tour stuck at " + state + ", thread dump:");
			for (Map.Entry<Thread, StackTraceElement[]> e : Thread.getAllStackTraces().entrySet()) {
				Thread t = e.getKey();
				System.out.println("VOID-AUDIT   thread \"" + t.getName() + "\" " + t.getState());
				for (StackTraceElement el : e.getValue()) System.out.println("VOID-AUDIT     at " + el);
			}
			MixinAudit.finish(failures + 1);
		}
	}
}
