package com.axell.voidclient.client.compat;

import com.axell.voidclient.VoidMod;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;
//? if >=1.21.11 {
import net.minecraft.util.Util;
//?} else {
/*import net.minecraft.Util;
*///?}

import static net.minecraft.commands.arguments.item.ItemArgument.item;

import java.io.File;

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

	/** F3 debug screen shown (Meteor HUD hides itself then). */
	public static boolean debugOverlayVisible() {
		Minecraft mc = Minecraft.getInstance();
		//? if >=1.21.11 {
		return mc.debugEntries.isOverlayVisible();
		//?} else {
		/*return mc.debugEntries.isF3Visible();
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

	/** True once the client finished loading into the level (1.21.11 added ClientPacketListener#hasClientLoaded). */
	public static boolean clientLoaded() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.getConnection() == null) return false;
		//? if >=1.21.11 {
		return mc.getConnection().hasClientLoaded();
		//?} else {
		/*return true;
		*///?}
	}

	// ------------------------------------------------------------------ time (Time Changer)
	// <=1.21.11: one day-time counter in ClientLevelData. 26.1: world clocks (ClientClockManager).

	/** Current client day time of the level's default clock. */
	public static long clientClockTime(ClientLevel level) {
		//? if >=26.1 {
		/*return level.getDefaultClockTime();
		*///?} else {
		return level.getDayTime();
		//?}
	}

	/** Overrides the client clock: {@code ticking} lets it advance by itself afterwards. */
	public static void setClientClock(ClientLevel level, long time, boolean ticking) {
		//? if >=26.1 {
		/*level.dimensionType().defaultClock().ifPresent(clock -> {
			level.clockManager().handleUpdates(level.getGameTime(), java.util.Map.of(clock, new net.minecraft.world.clock.ClockNetworkState(time, 0f, ticking ? 1f : 0f)));
			level.environmentAttributes().invalidateTickCache();
		});
		*///?} else {
		level.getLevelData().setDayTime(time);
		//?}
		//? if >=1.21.11 && <26.1
		level.environmentAttributes().invalidateTickCache();
	}

	/**
	 * Applies only the game-time part of a server time packet and returns the day time the server wanted
	 * (or -1 when the packet carries none for the default clock).
	 */
	public static long applyServerGameTime(ClientLevel level, ClientboundSetTimePacket packet) {
		//? if >=26.1 {
		/*level.setTimeFromServer(packet.gameTime());
		long[] wanted = {-1};
		level.dimensionType().defaultClock().ifPresent(clock -> {
			net.minecraft.world.clock.ClockNetworkState state = packet.clockUpdates().get(clock);
			if (state != null) wanted[0] = state.totalTicks();
		});
		return wanted[0];
		*///?} else {
		level.getLevelData().setGameTime(packet.gameTime());
		return packet.dayTime();
		//?}
	}

	/** Client-side sky time override (Return by Death rewind). 26.1: the client clock just follows the server. */
	public static void setClientDayTime(ClientLevel level, long time) {
		//? if <26.1
		level.getLevelData().setDayTime(time);
	}

	/** Opens a link in the system browser ({@code Util} moved from net.minecraft to net.minecraft.util in 1.21.11). */
	public static void openUri(String uri) {
		Util.getPlatform().openUri(uri);
	}

	/** Minecraft's IO worker pool ({@code Util} moved in 1.21.11). */
	public static java.util.concurrent.Executor ioPool() {
		return Util.ioPool();
	}

	/** Opens a file or folder with the system file manager. */
	public static void openFile(File file) {
		Util.getPlatform().openFile(file);
	}

	/** Item argument for client commands ("item" is spelled without a dot: Stonecutter maps the GuiGraphics item method name). */
	public static net.minecraft.commands.arguments.item.ItemArgument itemArgument(net.minecraft.commands.CommandBuildContext context) {
		return item(context);
	}

	/** An item stack from a parsed item argument (1.21.x checks the stack size; 26.1 dropped the flag). */
	public static net.minecraft.world.item.ItemStack createStack(net.minecraft.commands.arguments.item.ItemInput input, int count) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		//? if >=26.1 {
		/*return input.createItemStack(count);
		*///?} else {
		return input.createItemStack(count, false);
		//?}
	}
}
