package com.axell.voidclient.client.autopilot;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ThreadLocalRandom;

import org.lwjgl.glfw.GLFW;

import com.axell.voidclient.client.compat.GuiCompat;
import com.axell.voidclient.client.gui.CrimsonTheme;
import com.axell.voidclient.client.mixin.HandledScreenAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;

/**
 * The Auto Pilot's "hand" inside inventory screens: a visible mouse cursor that glides to each
 * slot and clicks it, exactly like a player would. Vanilla renders hover highlight, tooltips and
 * the carried stack at this cursor (see HandledScreenMixin), so the whole menu reacts to it.
 * The user's real OS cursor is hidden while the bot owns the screen.
 */
public final class BotCursor {
	/** One click in the open handled screen. {@code slot == -999} clicks outside the panel. */
	record Op(int slot, int button, SlotActionType type) {
	}

	private static final int OUTSIDE = -999;

	private static Screen owner;
	private static float cx = Float.NaN, cy;
	private static float tx, ty;
	/** Slot point the current target was derived from (tx/ty = this + a fixed human offset). */
	private static float rawTx = Float.NaN, rawTy = Float.NaN;
	private static long lastFrameNanos;
	private static long lastRenderMs;
	private static long clickAtMs;
	private static boolean osCursorHidden;

	private static final Deque<Op> queue = new ArrayDeque<>();
	private static int dwell;
	private static int cooldown;

	private BotCursor() {
	}

	// ------------------------------------------------------------------ ownership

	static void attach(Screen screen) {
		if (owner == screen) return;
		owner = screen;
		queue.clear();
		dwell = 0;
		cooldown = 0;
		ThreadLocalRandom r = ThreadLocalRandom.current();
		cx = screen.width * (0.5F + (r.nextFloat() - 0.5F) * 0.2F);
		cy = screen.height * (0.78F + r.nextFloat() * 0.08F);
		tx = cx;
		ty = cy;
		rawTx = Float.NaN;
		rawTy = Float.NaN;
		lastFrameNanos = 0L;
		// a new screen may have re-shown the OS pointer (Mouse.unlockCursor) — hide it again
		osCursorHidden = false;
	}

	static void detach() {
		if (owner == null) return;
		owner = null;
		queue.clear();
		restoreOsCursor();
	}

	/** True while the bot drives this screen (used by mixins to swap the mouse and block user input). */
	public static boolean owns(Object screen) {
		return owner != null && owner == screen && AutoPilotController.isControlling();
	}

	public static int mouseX() {
		return Math.round(cx);
	}

	public static int mouseY() {
		return Math.round(cy);
	}

	/** Called every client tick. Lets go of screens that were closed by something else. */
	static void tick(MinecraftClient client) {
		if (owner != null && client.currentScreen != owner) {
			detach();
		}
	}

	// ------------------------------------------------------------------ click queue

	static void enqueue(Op op) {
		queue.addLast(op);
	}

	static void click(int slot, int button, SlotActionType type) {
		queue.addLast(new Op(slot, button, type));
	}

	static boolean idle() {
		return queue.isEmpty();
	}

	static void clearQueue() {
		queue.clear();
	}

	/** Point the cursor somewhere while waiting (e.g. hover the furnace output). */
	static void hoverSlot(int slotId) {
		if (owner instanceof HandledScreen<?> hs) {
			float[] p = slotCenter(hs, slotId);
			if (p != null) moveTo(p[0], p[1]);
		}
	}

	/** Executes queued clicks one by one: glide → hover a moment → click → short pause. */
	static void tickDriver(MinecraftClient client) {
		ClientPlayerEntity player = client.player;
		if (!(owner instanceof HandledScreen<?> hs) || player == null || client.interactionManager == null) {
			queue.clear();
			return;
		}
		// rendering paused (window minimised)? don't stall the bot on the animation
		if (System.currentTimeMillis() - lastRenderMs > 300L) {
			cx = tx;
			cy = ty;
		}
		if (cooldown > 0) {
			cooldown--;
			return;
		}
		Op op = queue.peekFirst();
		if (op == null) return;
		ScreenHandler handler = player.currentScreenHandler;
		if (handler != hs.getScreenHandler()) {
			queue.clear();
			return;
		}
		float[] target = op.slot() == OUTSIDE ? outsidePoint(hs) : slotCenter(hs, op.slot());
		if (target == null) {
			queue.pollFirst();
			return;
		}
		moveTo(target[0], target[1]);
		if (!arrived()) {
			dwell = 0;
			return;
		}
		if (++dwell < 2) return;
		client.interactionManager.clickSlot(handler.syncId, op.slot(), op.button(), op.type(), player);
		clickAtMs = System.currentTimeMillis();
		queue.pollFirst();
		dwell = 0;
		cooldown = 1 + ThreadLocalRandom.current().nextInt(3);
	}

	private static void moveTo(float x, float y) {
		// compare against the raw slot point, not the offset target — otherwise a new random offset
		// was rolled every tick and the cursor shook around the slot
		if (Math.abs(x - rawTx) > 0.01F || Math.abs(y - rawTy) > 0.01F || Float.isNaN(rawTx)) {
			rawTx = x;
			rawTy = y;
			ThreadLocalRandom r = ThreadLocalRandom.current();
			// humans never land on the exact pixel — picked once per destination
			tx = x + (r.nextFloat() - 0.5F) * 4.0F;
			ty = y + (r.nextFloat() - 0.5F) * 4.0F;
		}
	}

	private static boolean arrived() {
		return Math.abs(cx - tx) < 1.2F && Math.abs(cy - ty) < 1.2F;
	}

	private static float[] slotCenter(HandledScreen<?> hs, int slotId) {
		ScreenHandler h = hs.getScreenHandler();
		if (slotId < 0 || slotId >= h.slots.size()) return null;
		Slot slot = h.getSlot(slotId);
		HandledScreenAccessor acc = (HandledScreenAccessor) hs;
		return new float[]{acc.void$getPanelX() + slot.x + 8.0F, acc.void$getPanelY() + slot.y + 8.0F};
	}

	private static float[] outsidePoint(HandledScreen<?> hs) {
		HandledScreenAccessor acc = (HandledScreenAccessor) hs;
		return new float[]{Math.max(6.0F, acc.void$getPanelX() - 30.0F), acc.void$getPanelY() + 40.0F};
	}

	// ------------------------------------------------------------------ slot helpers

	/** Handler slot id showing player inventory index {@code invIndex} (0..35), or -1. */
	static int slotOf(ScreenHandler handler, PlayerInventory inv, int invIndex) {
		for (Slot s : handler.slots) {
			if (s.inventory == inv && s.getIndex() == invIndex) return s.id;
		}
		return -1;
	}

	/** If something is stuck on the cursor, put it into an empty inventory slot (or drop it). */
	static void queueCursorCleanup(ScreenHandler handler, PlayerInventory inv) {
		ItemStack carried = handler.getCursorStack();
		if (carried.isEmpty()) return;
		for (int i = 35; i >= 0; i--) {
			ItemStack st = inv.getStack(i);
			if (st.isEmpty() || (ItemStack.areItemsAndComponentsEqual(st, carried) && st.getCount() < st.getMaxCount())) {
				int id = slotOf(handler, inv, i);
				if (id >= 0) {
					click(id, 0, SlotActionType.PICKUP);
					return;
				}
			}
		}
		click(OUTSIDE, 0, SlotActionType.PICKUP);
	}

	// ------------------------------------------------------------------ rendering

	private static void hideOsCursor() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.getWindow() == null) return;
		long handle = mc.getWindow().getHandle();
		// re-check every frame: vanilla may switch the pointer back to NORMAL when screens change
		if (osCursorHidden && GLFW.glfwGetInputMode(handle, GLFW.GLFW_CURSOR) == GLFW.GLFW_CURSOR_HIDDEN) return;
		GLFW.glfwSetInputMode(handle, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_HIDDEN);
		osCursorHidden = true;
	}

	private static void restoreOsCursor() {
		if (!osCursorHidden) return;
		osCursorHidden = false;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.getWindow() == null) return;
		// in-game the mouse is grabbed (DISABLED); only give the pointer back when a menu is still open
		if (mc.currentScreen != null) {
			GLFW.glfwSetInputMode(mc.getWindow().getHandle(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
		}
	}

	/** Arrow pointer, 1 GUI pixel per cell: '#' outline, '.' fill. */
	private static final String[] ARROW = {
			"#",
			"##",
			"#.#",
			"#..#",
			"#...#",
			"#....#",
			"#.....#",
			"#......#",
			"#.......#",
			"#....#####",
			"#..#.#",
			"#.# #.#",
			"##  #.#",
			"     ##",
	};

	/** Draws the bot's cursor on top of the screen it owns (ScreenEvents.afterRender). */
	public static void render(Screen screen, DrawContext ctx) {
		if (!owns(screen)) return;
		hideOsCursor();
		long now = System.nanoTime();
		lastRenderMs = System.currentTimeMillis();
		float dt = lastFrameNanos == 0L ? 0.016F : Math.min(0.1F, (now - lastFrameNanos) / 1_000_000_000.0F);
		lastFrameNanos = now;

		// ease toward the target with a minimum speed so it always settles
		float dx = tx - cx, dy = ty - cy;
		float dist = (float) Math.sqrt(dx * dx + dy * dy);
		if (dist > 0.001F) {
			float step = Math.max(dist * (1.0F - (float) Math.exp(-dt * 11.0F)), 45.0F * dt);
			if (step >= dist) {
				cx = tx;
				cy = ty;
			} else {
				cx += dx / dist * step;
				cy += dy / dist * step;
			}
		}

		ctx.createNewRootLayer();
		long sinceClick = System.currentTimeMillis() - clickAtMs;
		if (sinceClick < 260L) {
			float t = sinceClick / 260.0F;
			float r = 3.0F + t * 7.0F;
			int a = (int) (200 * (1.0F - t));
			CrimsonTheme.drawRoundedOutline(ctx, cx - r, cy - r, r * 2, r * 2, r, 1.0F, CrimsonTheme.withAlpha(CrimsonTheme.AMETHYST, a));
		}
		int press = sinceClick < 110L ? 1 : 0;
		// draw at the exact float position (sub-GUI-pixel) so the glide is smooth at any GUI scale
		// instead of snapping 2–4 screen pixels at a time
		GuiCompat.push(ctx);
		GuiCompat.translate(ctx, cx, cy);
		int x = 0, y = 0;
		for (int row = 0; row < ARROW.length; row++) {
			String line = ARROW[row];
			for (int col = 0; col < line.length(); col++) {
				char c = line.charAt(col);
				if (c == ' ') continue;
				int color = c == '#' ? 0xFF15101C : 0xFFF4F0FF;
				int px = x + col + press, py = y + row + press;
				ctx.fill(px, py, px + 1, py + 1, color);
			}
		}
		GuiCompat.pop(ctx);
	}
}
