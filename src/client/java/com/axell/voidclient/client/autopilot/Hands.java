package com.axell.voidclient.client.autopilot;

import java.util.Optional;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import com.axell.voidclient.client.mixin.KeyBindingAccessor;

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

	/** One real click on a feature keybind (Time Stop, …) — the same path as pressing the key. */
	public static void tapFeature(KeyMapping key) {
		if (key != null) tap(key);
	}

	private static void tap(KeyMapping key) {
		KeyBindingAccessor acc = (KeyBindingAccessor) key;
		acc.void$setTimesPressed(Math.min(1, acc.void$getTimesPressed() + 1));
	}

	private static void clearTaps(KeyMapping key) {
		((KeyBindingAccessor) key).void$setTimesPressed(0);
	}

	/** Left click (vanilla doAttack hits whatever is under the crosshair). */
	private static int attackTaps;

	/** Left clicks the bot has made at entities so far (CI combat audit: swings vs. hits). */
	public static int attackTaps() {
		return attackTaps;
	}

	static void tapAttack(Minecraft c) {
		attackTaps++;
		botAttack = true;
		tap(c.options.keyAttack);
	}

	/** Right click (vanilla doItemUse: place block, open a table, use a bucket...). */
	static void tapUse(Minecraft c) {
		botUse = true;
		tap(c.options.keyUse);
	}

	static void tapHotbar(Minecraft c, int slot) {
		if (slot >= 0 && slot < 9) tap(c.options.keyHotbarSlots[slot]);
	}

	/** F: swap main hand and off hand. */
	static void tapSwapHands(Minecraft c) {
		tap(c.options.keySwapOffhand);
	}

	static void tapInventory(Minecraft c) {
		tap(c.options.keyInventory);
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
	static void commit(Minecraft c, Motor m) {
		LocalPlayer p = c.player;
		holdAttack = wantBreak != null && p != null && c.screen == null && lookingAt(p, wantBreak, null);
		boolean use = holdUse && c.screen == null;
		Options o = c.options;
		o.keyUp.setDown(m.forward);
		o.keyDown.setDown(m.back);
		o.keyLeft.setDown(m.left);
		o.keyRight.setDown(m.right);
		o.keyJump.setDown(m.jump);
		o.keyAttack.setDown(holdAttack);
		o.keyUse.setDown(use);
		holding = true;
		wantBreak = null;
	}

	/** Lets go of every key (bot stopped / paused) and drops pending clicks. */
	static void releaseAll(Minecraft c) {
		wantBreak = null;
		holdAttack = false;
		holdUse = false;
		botAttack = false;
		botUse = false;
		if (!holding || c == null || c.options == null) return;
		Options o = c.options;
		o.keyUp.setDown(false);
		o.keyDown.setDown(false);
		o.keyLeft.setDown(false);
		o.keyRight.setDown(false);
		o.keyJump.setDown(false);
		o.keyAttack.setDown(false);
		o.keyUse.setDown(false);
		clearTaps(o.keyAttack);
		clearTaps(o.keyUse);
		clearTaps(o.keyInventory);
		clearTaps(o.keySwapOffhand);
		for (KeyMapping k : o.keyHotbarSlots) clearTaps(k);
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
	static BlockHitResult blockUnderCrosshair(LocalPlayer p) {
		HitResult h = p.pick(p.blockInteractionRange(), 1.0F, false);
		if (h instanceof BlockHitResult b && h.getType() == HitResult.Type.BLOCK) return b;
		return null;
	}

	static boolean lookingAt(LocalPlayer p, BlockPos pos, Direction side) {
		BlockHitResult b = blockUnderCrosshair(p);
		return b != null && b.getBlockPos().equals(pos) && (side == null || b.getDirection() == side);
	}

	/** Crosshair on the entity, within reach and not hidden behind a block. */
	static boolean lookingAt(LocalPlayer p, Entity e) {
		if (e == null || !e.isAlive()) return false;
		double reach = p.entityInteractionRange();
		Vec3 eye = p.getEyePosition();
		Vec3 end = eye.add(p.getViewVector(1.0F).scale(reach));
		float margin = e.getPickRadius();
		AABB box = e.getBoundingBox().inflate(margin);
		Optional<Vec3> hit = box.clip(eye, end);
		if (box.contains(eye)) return true;
		if (hit.isEmpty()) return false;
		double d = eye.distanceToSqr(hit.get());
		HitResult block = p.pick(reach, 1.0F, false);
		return block.getType() != HitResult.Type.BLOCK || eye.distanceToSqr(block.getLocation()) > d;
	}
}
