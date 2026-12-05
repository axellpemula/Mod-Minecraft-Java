package com.axell.voidclient.client.compat;

import com.axell.voidclient.VoidMod;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;

/**
 * Client-only APIs that differ between 1.21.x releases.
 */
public final class ClientCompat {
	private ClientCompat() {
	}

	/** "Void Client" section in Options → Controls. (1.21.9+: {@code KeyBinding.Category}; earlier: a translation-key string) */
	private static final KeyBinding.Category KEY_CATEGORY = KeyBinding.Category.create(Identifier.of(VoidMod.MOD_ID, "main"));

	/** Registers a keyboard key binding in the Void Client category. */
	public static KeyBinding registerKey(String translationKey, int glfwKey) {
		return KeyBindingHelper.registerKeyBinding(new KeyBinding(translationKey, InputUtil.Type.KEYSYM, glfwKey, KEY_CATEGORY));
	}
}
