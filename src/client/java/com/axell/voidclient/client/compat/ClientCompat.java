package com.axell.voidclient.client.compat;

import com.axell.voidclient.VoidMod;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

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

	// ------------------------------------------------------------------ camera (1.21.11 dropped the get- prefixes)

	public static Vec3 camPos(Camera camera) {
		//? if >=1.21.11 {
		return camera.position();
		//?} else {
		/*return camera.getPosition();
		*///?}
	}

	public static float camYaw(Camera camera) {
		//? if >=1.21.11 {
		return camera.yRot();
		//?} else {
		/*return camera.getYRot();
		*///?}
	}

	public static float camPitch(Camera camera) {
		//? if >=1.21.11 {
		return camera.xRot();
		//?} else {
		/*return camera.getXRot();
		*///?}
	}

	public static Vector3fc camForward(Camera camera) {
		//? if >=1.21.11 {
		return camera.forwardVector();
		//?} else {
		/*return camera.getLookVector();
		*///?}
	}

	public static Vector3fc camUp(Camera camera) {
		//? if >=1.21.11 {
		return camera.upVector();
		//?} else {
		/*return camera.getUpVector();
		*///?}
	}

	// ------------------------------------------------------------------ player

	/** Resets only the attack-cooldown ticker (1.21.11 split it from the full reset). */
	public static void resetAttackTicker(Player player) {
		//? if >=1.21.11 {
		player.resetOnlyAttackStrengthTicker();
		//?} else {
		/*player.resetAttackStrengthTicker();
		*///?}
	}

	/** Client-side sky time override (Return by Death rewind). 26.1: the client clock just follows the server. */
	public static void setClientDayTime(ClientLevel level, long time) {
		//? if <26.1
		level.getLevelData().setDayTime(time);
	}
}
