package com.axell.voidclient.client.compat;

import net.minecraft.client.gui.DrawContext;

/**
 * GUI transform helpers. Since 1.21.6 {@link DrawContext#getMatrices()} is a 2D
 * {@code Matrix3x2fStack} ({@code pushMatrix/translate(x, y)}); before that it was a 3D
 * {@code MatrixStack} ({@code push/translate(x, y, z)}). All GUI code goes through here so only
 * this class changes per version.
 */
public final class GuiCompat {
	private GuiCompat() {
	}

	public static void push(DrawContext ctx) {
		ctx.getMatrices().pushMatrix();
	}

	public static void pop(DrawContext ctx) {
		ctx.getMatrices().popMatrix();
	}

	public static void translate(DrawContext ctx, float x, float y) {
		ctx.getMatrices().translate(x, y);
	}

	public static void scale(DrawContext ctx, float x, float y) {
		ctx.getMatrices().scale(x, y);
	}

	/** Rotation around the screen axis, in radians. */
	public static void rotate(DrawContext ctx, float radians) {
		ctx.getMatrices().rotate(radians);
	}
}
