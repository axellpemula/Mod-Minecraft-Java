package com.axell.voidclient.sound;

import com.axell.voidclient.VoidMod;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class VoidSounds {
	public static final SoundEvent WHEEL_SPIN = register("wheel_spin");
	public static final SoundEvent WHEEL_FIRST = register("wheel_first");
	public static final SoundEvent WHEEL_FAST = register("wheel_fast");
	public static final SoundEvent WHEEL_ADAPTED = register("wheel_adapted");
	public static final SoundEvent WHEEL_NULLIFY = register("wheel_nullify");
	public static final SoundEvent WHEEL_UNDYING = register("wheel_undying");
	public static final SoundEvent WHEEL_HEAL = register("wheel_heal");
	public static final SoundEvent WHEEL_PURIFY = register("wheel_purify");

	private VoidSounds() {
	}

	private static SoundEvent register(String path) {
		Identifier id = Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, path);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	public static void register() {
		// Triggers static class initialization during ModInitializer#onInitialize
	}
}
