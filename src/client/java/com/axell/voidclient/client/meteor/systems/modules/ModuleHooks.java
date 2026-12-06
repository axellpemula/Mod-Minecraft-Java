/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 */

package com.axell.voidclient.client.meteor.systems.modules;

import com.axell.voidclient.client.meteor.systems.modules.render.NoRender;
import com.axell.voidclient.client.meteor.systems.modules.render.Xray;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/**
 * Null-safe module lookups for mixins. Render code can run before the module system exists
 * (other mods call into vanilla early), so mixins go through here instead of {@code Modules.get().get(...)}.
 */
public final class ModuleHooks {
	private ModuleHooks() {
	}

	public static <T extends Module> @Nullable T get(Class<T> klass) {
		Modules modules = Modules.get();
		return modules == null ? null : modules.get(klass);
	}

	public static boolean isActive(Class<? extends Module> klass) {
		Module module = get(klass);
		return module != null && module.isActive();
	}

	/** {@code ModuleHooks.noRender(NoRender::noFog)}: false while the module system is not ready. */
	public static boolean noRender(Predicate<NoRender> option) {
		NoRender noRender = get(NoRender.class);
		return noRender != null && option.test(noRender);
	}

	/** The Xray module when it is active, otherwise null. */
	public static @Nullable Xray activeXray() {
		Xray xray = get(Xray.class);
		return xray != null && xray.isActive() ? xray : null;
	}

	/** {@link Xray#getAlpha} guarded for an uninitialised module system (-1 = leave the block alone). */
	public static int xrayAlpha(BlockState state, @Nullable BlockPos pos) {
		return Modules.get() == null ? -1 : Xray.getAlpha(state, pos);
	}

	/** {@link Xray#getFluidAlpha} guarded for an uninitialised module system (-1 = leave the fluid alone). */
	public static int xrayFluidAlpha(FluidState state, @Nullable BlockPos pos) {
		return Modules.get() == null ? -1 : Xray.getFluidAlpha(state, pos);
	}
}
