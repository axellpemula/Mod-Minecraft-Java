package com.axell.voidclient.client.compat;

import net.minecraft.client.gui.GuiGraphics;

/**
 * GUI transform helpers. Since 1.21.6 {@link GuiGraphics#pose()} is a 2D
 * {@code Matrix3x2fStack} ({@code pushMatrix/translate(x, y)}); before that it was a 3D
 * {@code MatrixStack} ({@code push/translate(x, y, z)}). All GUI code goes through here so only
 * this class changes per version.
 */
public final class GuiCompat {
	private GuiCompat() {
	}

	public static void push(GuiGraphics ctx) {
		ctx.pose().pushMatrix();
	}

	public static void pop(GuiGraphics ctx) {
		ctx.pose().popMatrix();
	}

	public static void translate(GuiGraphics ctx, float x, float y) {
		ctx.pose().translate(x, y);
	}

	public static void scale(GuiGraphics ctx, float x, float y) {
		ctx.pose().scale(x, y);
	}

	/** Rotation around the screen axis, in radians. */
	public static void rotate(GuiGraphics ctx, float radians) {
		ctx.pose().rotate(radians);
	}
}
