package com.axell.hardcoretools.sound;

import com.axell.hardcoretools.HardcoreToolsMod;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

public final class HardcoreSounds {
	public static final SoundEvent WHEEL_SPIN = register("wheel_spin");
	public static final SoundEvent WHEEL_FIRST = register("wheel_first");
	public static final SoundEvent WHEEL_FAST = register("wheel_fast");
	public static final SoundEvent WHEEL_ADAPTED = register("wheel_adapted");
	public static final SoundEvent WHEEL_NULLIFY = register("wheel_nullify");
	public static final SoundEvent WHEEL_UNDYING = register("wheel_undying");
	public static final SoundEvent WHEEL_HEAL = register("wheel_heal");
	public static final SoundEvent WHEEL_PURIFY = register("wheel_purify");

	private HardcoreSounds() {
	}

	private static SoundEvent register(String path) {
		Identifier id = Identifier.of(HardcoreToolsMod.MOD_ID, path);
		return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
	}

	public static void register() {
		// Triggers static class initialization during ModInitializer#onInitialize
	}
}
