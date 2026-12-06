package com.axell.voidclient.client.compat;

import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.texture.AbstractTexture;
//? if >=1.21.11
import com.mojang.blaze3d.systems.RenderSystem;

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

	/** 1-px rectangle outline (same as vanilla's outline helper, whose name changes between versions). */
	public static void outline(GuiGraphics ctx, int x, int y, int w, int h, int color) {
		ctx.fill(x, y, x + w, y + 1, color);
		ctx.fill(x, y + h - 1, x + w, y + h, color);
		ctx.fill(x, y + 1, x + 1, y + h - 1, color);
		ctx.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
	}

	/** GUI texture setup for a loaded texture (1.21.11+: explicit sampler object). */
	public static TextureSetup singleTexture(AbstractTexture texture) {
		//? if >=1.21.11 {
		return TextureSetup.singleTexture(texture.getTextureView(), texture.getSampler());
		//?} else {
		/*return TextureSetup.singleTexture(texture.getTextureView());
		*///?}
	}

	/** GUI texture setup sampling {@code view} with linear filtering, clamped to edge. */
	public static TextureSetup singleTextureLinear(GpuTexture texture, GpuTextureView view) {
		//? if >=1.21.11 {
		return TextureSetup.singleTexture(view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
		//?} else {
		/*texture.setTextureFilter(FilterMode.LINEAR, false);
		return TextureSetup.singleTexture(view);
		*///?}
	}
}
