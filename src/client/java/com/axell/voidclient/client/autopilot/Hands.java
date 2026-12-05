package com.axell.voidclient.client.autopilot;

import java.util.Optional;

import com.axell.voidclient.client.mixin.KeyBindingAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * The bot's fingers on the <b>real keybinds</b>. Everything goes through the player's own key
 * bindings (WASD, jump, attack = left click, use = right click, hotbar 1-9, inventory E), so
 * vanilla runs exactly the code it runs for a human: arm swing, break particles, attack
 * cooldown, crosshair targeting, item-use cooldown, block placement...
 *
 * <ul>
 *   <li><b>hold</b>: the key stays down this tick (finger kept on it) — walking, mining, eating.</li>
 *   <li><b>tap</b>: one press that vanilla processes on the next tick — a single click.</li>
 * </ul>
 *
 * Clicks are only made when a fresh raycast from the current view confirms the crosshair is
 * really on the thing the bot wants, like a player who aims first and then clicks.
 */
public final class Hands {
	private static boolean botAttack;
	private static boolean botUse;
	private static boolean holding;
	private static boolean holdAttack;
	private static boolean holdUse;
	private static BlockPos wantBreak;

	private Hands() {
	}

	// ------------------------------------------------------------------ taps

	private static void tap(KeyBinding key) {
		KeyBindingAccessor acc = (KeyBindingAccessor) key;
		acc.void$setTimesPressed(Math.min(1, acc.void$getTimesPressed() + 1));
	}

	private static void clearTaps(KeyBinding key) {
		((KeyBindingAccessor) key).void$setTimesPressed(0);
	}

	/** Left click (vanilla doAttack hits whatever is under the crosshair). */
	static void tapAttack(MinecraftClient c) {
		botAttack = true;
		tap(c.options.attackKey);
	}

	/** Right click (vanilla doItemUse: place block, open a table, use a bucket...). */
	static void tapUse(MinecraftClient c) {
		botUse = true;
		tap(c.options.useKey);
	}

	static void tapHotbar(MinecraftClient c, int slot) {
		if (slot >= 0 && slot < 9) tap(c.options.hotbarKeys[slot]);
	}

	/** F: swap main hand and off hand. */
	static void tapSwapHands(MinecraftClient c) {
		tap(c.options.swapHandsKey);
	}

	static void tapInventory(MinecraftClient c) {
		tap(c.options.inventoryKey);
	}

	// ------------------------------------------------------------------ intents (resolved in commit)

	/** Keep left click held on this block (only while the crosshair is on it). */
	static void wantBreak(BlockPos pos) {
		wantBreak = pos;
	}

	static void wantHoldUse(boolean hold) {
		holdUse = hold;
	}

	/**
	 * Called once per tick after the camera moved: decides which keys are physically held and
	 * presses them. Must run every tick while the bot plays.
	 */
	static void commit(MinecraftClient c, Motor m) {
		ClientPlayerEntity p = c.player;
		holdAttack = wantBreak != null && p != null && c.currentScreen == null && lookingAt(p, wantBreak, null);
		boolean use = holdUse && c.currentScreen == null;
		GameOptions o = c.options;
		o.forwardKey.setPressed(m.forward);
		o.backKey.setPressed(m.back);
		o.leftKey.setPressed(m.left);
		o.rightKey.setPressed(m.right);
		o.jumpKey.setPressed(m.jump);
		o.attackKey.setPressed(holdAttack);
		o.useKey.setPressed(use);
		holding = true;
		wantBreak = null;
	}

	/** Lets go of every key (bot stopped / paused) and drops pending clicks. */
	static void releaseAll(MinecraftClient c) {
		wantBreak = null;
		holdAttack = false;
		holdUse = false;
		botAttack = false;
		botUse = false;
		if (!holding || c == null || c.options == null) return;
		GameOptions o = c.options;
		o.forwardKey.setPressed(false);
		o.backKey.setPressed(false);
		o.leftKey.setPressed(false);
		o.rightKey.setPressed(false);
		o.jumpKey.setPressed(false);
		o.attackKey.setPressed(false);
		o.useKey.setPressed(false);
		clearTaps(o.attackKey);
		clearTaps(o.useKey);
		clearTaps(o.inventoryKey);
		clearTaps(o.swapHandsKey);
		for (KeyBinding k : o.hotbarKeys) clearTaps(k);
		holding = false;
	}

	// ------------------------------------------------------------------ mixin hooks

	/** True while the bot holds left click on its mining target (drives vanilla block breaking). */
	public static boolean isMining() {
		return holdAttack;
	}

	/** Consumes the bot's own left click; user clicks are ignored while the bot plays. */
	public static boolean consumeBotAttack() {
		boolean b = botAttack;
		botAttack = false;
		return b;
	}

	/** Consumes the bot's own right click (or allows its held right click, e.g. eating). */
	public static boolean consumeBotUse() {
		boolean b = botUse || holdUse;
		botUse = false;
		return b;
	}

	// ------------------------------------------------------------------ what's under the crosshair

	/** Fresh block raycast from the player's current view (same as the crosshair). */
	static BlockHitResult blockUnderCrosshair(ClientPlayerEntity p) {
		HitResult h = p.raycast(p.getBlockInteractionRange(), 1.0F, false);
		if (h instanceof BlockHitResult b && h.getType() == HitResult.Type.BLOCK) return b;
		return null;
	}

	static boolean lookingAt(ClientPlayerEntity p, BlockPos pos, Direction side) {
		BlockHitResult b = blockUnderCrosshair(p);
		return b != null && b.getBlockPos().equals(pos) && (side == null || b.getSide() == side);
	}

	/** Crosshair on the entity, within reach and not hidden behind a block. */
	static boolean lookingAt(ClientPlayerEntity p, Entity e) {
		if (e == null || !e.isAlive()) return false;
		double reach = p.getEntityInteractionRange();
		Vec3d eye = p.getEyePos();
		Vec3d end = eye.add(p.getRotationVec(1.0F).multiply(reach));
		float margin = e.getTargetingMargin();
		Box box = e.getBoundingBox().expand(margin);
		Optional<Vec3d> hit = box.raycast(eye, end);
		if (box.contains(eye)) return true;
		if (hit.isEmpty()) return false;
		double d = eye.squaredDistanceTo(hit.get());
		HitResult block = p.raycast(reach, 1.0F, false);
		return block.getType() != HitResult.Type.BLOCK || eye.squaredDistanceTo(block.getPos()) > d;
	}
}
