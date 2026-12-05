package com.axell.voidclient.client.compat;

import com.axell.voidclient.VoidMod;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/**
 * Client-only APIs that differ between 1.21.x releases.
 */
public final class ClientCompat {
	private ClientCompat() {
	}

	/** "Void Client" section in Options → Controls. (1.21.9+: {@code KeyBinding.Category}; earlier: a translation-key string) */
	private static final KeyMapping.Category KEY_CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "main"));

	/** Registers a keyboard key binding in the Void Client category. */
	public static KeyMapping registerKey(String translationKey, int glfwKey) {
		return KeyBindingHelper.registerKeyBinding(new KeyMapping(translationKey, InputConstants.Type.KEYSYM, glfwKey, KEY_CATEGORY));
	}
}
