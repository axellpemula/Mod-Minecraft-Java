package com.axell.voidclient.client.gui;

import com.axell.voidclient.client.compat.GuiCompat;
import com.axell.voidclient.VoidMod;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
//? if >=26.1 {
/*import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.platform.CompareOp;
*///?} else {
import com.mojang.blaze3d.platform.DepthTestFunction;
//?}
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.joml.Matrix3x2f;

import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.GuiElementRenderState;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * 1.21.11 GPU-batched 2D vector & custom-shader helper built on {@link GuiElementRenderState}.
 *
 * <p>Note: {@code GuiRenderer} binds {@code RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS)}
 * for all {@link GuiElementRenderState} draws, so every pipeline here uses
 * {@link VertexFormat.Mode#QUADS} with culling disabled, and triangles/fans are emitted as
 * 4-vertex quads.
 */
public final class GuiVectorRenderer {
	public static final RenderPipeline GUI_TRANSLUCENT_NO_CULL = RenderPipelines.register(
			overlay(BlendFunction.TRANSLUCENT, RenderPipeline.builder(RenderPipelines.GUI_SNIPPET)
					.withLocation(Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "pipeline/gui_translucent_no_cull"))
					.withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
					.withCull(false))
					.build()
	);

	public static final RenderPipeline GUI_ADDITIVE_NO_CULL = RenderPipelines.register(
			overlay(BlendFunction.LIGHTNING, RenderPipeline.builder(RenderPipelines.GUI_SNIPPET)
					.withLocation(Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "pipeline/gui_additive_no_cull"))
					.withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
					.withCull(false))
					.build()
	);

	/** Textured opaque/translucent GUI quads (real block atlas sampling) with culling disabled. */
	public static final RenderPipeline GUI_TEXTURED_NO_CULL = RenderPipelines.register(
			overlay(BlendFunction.TRANSLUCENT, RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
					.withLocation(Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "pipeline/gui_textured_no_cull"))
					.withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
					.withCull(false))
					.build()
	);

	public static final RenderPipeline CHRONO_GRAYSCALE = RenderPipelines.register(
			overlay(BlendFunction.TRANSLUCENT, RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
					.withLocation(Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "pipeline/chrono_grayscale"))
					.withVertexShader(Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "core/chrono_grayscale"))
					.withFragmentShader(Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "core/chrono_grayscale"))
					.withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
					.withCull(false))
					.build()
	);

	public static final RenderPipeline TIMESTOP_WARP = RenderPipelines.register(
			overlay(BlendFunction.TRANSLUCENT, RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
					.withLocation(Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "pipeline/timestop_warp"))
					.withVertexShader(Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "core/timestop_warp"))
					.withFragmentShader(Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "core/timestop_warp"))
					.withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
					.withCull(false))
					.build()
	);

	/** Blended, depth-less GUI overlay state (26.1 folded blend/depth into ColorTargetState/DepthStencilState). */
	private static RenderPipeline.Builder overlay(BlendFunction blend, RenderPipeline.Builder builder) {
		//? if >=26.1 {
		/*return builder
				.withColorTargetState(new ColorTargetState(blend))
				.withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false));
		*///?} else {
		return builder
				.withBlend(blend)
				.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
				.withDepthWrite(false);
		//?}
	}

	private GuiVectorRenderer() {
	}

	/** Ensures static pipeline fields are registered during client startup. */
	public static void init() {
		// Triggers class static initializer.
	}

	/** Resolves a {@link TextureSetup} for a texture atlas (e.g. the Minecraft Block Atlas). */
	public static TextureSetup getTextureSetup(Minecraft client, Identifier atlasId) {
		if (client == null || atlasId == null) {
			return TextureSetup.noTexture();
		}
		try {
			AbstractTexture texture = client.getTextureManager().getTexture(atlasId);
			if (texture != null) {
				return GuiCompat.singleTexture(texture);
			}
		} catch (Throwable ignored) {
			// Fall back to empty setup if the texture isn't loaded yet.
		}
		return TextureSetup.noTexture();
	}

	public static void submitQuads(GuiGraphics ctx, boolean additive,
								   float minX, float minY, float maxX, float maxY,
								   BiConsumer<VertexConsumer, Matrix3x2f> writer) {
		submitQuads(ctx, additive ? GUI_ADDITIVE_NO_CULL : GUI_TRANSLUCENT_NO_CULL,
				TextureSetup.noTexture(), minX, minY, maxX, maxY, writer);
	}

	public static void submitQuads(GuiGraphics ctx, RenderPipeline pipeline, TextureSetup textureSetup,
								   float minX, float minY, float maxX, float maxY,
								   BiConsumer<VertexConsumer, Matrix3x2f> writer) {
		if (maxX <= minX || maxY <= minY) {
			return;
		}
		Matrix3x2f pose = new Matrix3x2f(ctx.pose());
		ScreenRectangle scissor = ctx.scissorStack.peek();
		int ix0 = Mth.floor(minX);
		int iy0 = Mth.floor(minY);
		int iw = Math.max(1, Mth.ceil(maxX) - ix0);
		int ih = Math.max(1, Mth.ceil(maxY) - iy0);
		ScreenRectangle raw = new ScreenRectangle(ix0, iy0, iw, ih).transformMaxBounds(pose);
		ScreenRectangle bounds = scissor != null ? scissor.intersection(raw) : raw;
		if (bounds == null) {
			return;
		}
		ctx.guiRenderState.submitGuiElement(new GuiElementRenderState() {
			@Override
			public void buildVertices(VertexConsumer vertices) {
				writer.accept(vertices, pose);
			}

			@Override
			public RenderPipeline pipeline() {
				return pipeline;
			}

			@Override
			public TextureSetup textureSetup() {
				return textureSetup;
			}

			@Override
			public ScreenRectangle scissorArea() {
				return scissor;
			}

			@Override
			public ScreenRectangle bounds() {
				return bounds;
			}
		});
	}

	public static void submitTexturedQuad(GuiGraphics ctx, RenderPipeline pipeline, TextureSetup textureSetup,
										  float x0, float y0, float x1, float y1,
										  float u0, float v0, float u1, float v1, int color) {
		submitQuads(ctx, pipeline, textureSetup,
				Math.min(x0, x1), Math.min(y0, y1), Math.max(x0, x1), Math.max(y0, y1),
				(vc, pose) -> {
					vc.addVertexWith2DPose(pose, x0, y0).setUv(u0, v0).setColor(color);
					vc.addVertexWith2DPose(pose, x0, y1).setUv(u0, v1).setColor(color);
					vc.addVertexWith2DPose(pose, x1, y1).setUv(u1, v1).setColor(color);
					vc.addVertexWith2DPose(pose, x1, y0).setUv(u1, v0).setColor(color);
				});
	}

	public static void putQuad(VertexConsumer vc, Matrix3x2f pose,
							   float x0, float y0, int c0,
							   float x1, float y1, int c1,
							   float x2, float y2, int c2,
							   float x3, float y3, int c3) {
		vc.addVertexWith2DPose(pose, x0, y0).setColor(c0);
		vc.addVertexWith2DPose(pose, x1, y1).setColor(c1);
		vc.addVertexWith2DPose(pose, x2, y2).setColor(c2);
		vc.addVertexWith2DPose(pose, x3, y3).setColor(c3);
	}

	public static void putTriangle(VertexConsumer vc, Matrix3x2f pose,
								   float x0, float y0, int c0,
								   float x1, float y1, int c1,
								   float x2, float y2, int c2) {
		vc.addVertexWith2DPose(pose, x0, y0).setColor(c0);
		vc.addVertexWith2DPose(pose, x1, y1).setColor(c1);
		vc.addVertexWith2DPose(pose, x2, y2).setColor(c2);
		vc.addVertexWith2DPose(pose, x2, y2).setColor(c2);
	}

	public static void drawRadialDisc(GuiGraphics ctx, boolean additive,
									  float cx, float cy, float radius, int segs,
									  int centerColor, int edgeColor) {
		if (radius <= 0.05F || (((centerColor >>> 24) & 0xFF) == 0 && ((edgeColor >>> 24) & 0xFF) == 0)) {
			return;
		}
		int n = Math.max(8, (segs + 1) & ~1);
		submitQuads(ctx, additive, cx - radius - 1.0F, cy - radius - 1.0F, cx + radius + 1.0F, cy + radius + 1.0F,
				(vc, pose) -> {
					for (int i = 0; i < n; i += 2) {
						double a0 = (Math.PI * 2.0 * i) / n;
						double a1 = (Math.PI * 2.0 * (i + 1)) / n;
						double a2 = (Math.PI * 2.0 * (i + 2)) / n;
						float x0 = cx + (float) (Math.cos(a0) * radius);
						float y0 = cy + (float) (Math.sin(a0) * radius);
						float x1 = cx + (float) (Math.cos(a1) * radius);
						float y1 = cy + (float) (Math.sin(a1) * radius);
						float x2 = cx + (float) (Math.cos(a2) * radius);
						float y2 = cy + (float) (Math.sin(a2) * radius);
						putQuad(vc, pose, cx, cy, centerColor, x0, y0, edgeColor, x1, y1, edgeColor, x2, y2, edgeColor);
					}
				});
	}

	public static void drawAnnulusSector(GuiGraphics ctx, boolean additive,
										 float cx, float cy, float rInner, float rOuter,
										 double startRad, double endRad, int segs,
										 int innerColor, int outerColor) {
		if (rOuter <= rInner || rOuter <= 0.05F || segs < 1) {
			return;
		}
		if (((innerColor >>> 24) & 0xFF) == 0 && ((outerColor >>> 24) & 0xFF) == 0) {
			return;
		}
		float bound = rOuter + 1.0F;
		submitQuads(ctx, additive, cx - bound, cy - bound, cx + bound, cy + bound,
				(vc, pose) -> {
					double span = endRad - startRad;
					for (int i = 0; i < segs; i++) {
						double a0 = startRad + span * ((double) i / segs);
						double a1 = startRad + span * ((double) (i + 1) / segs);
						float c0 = (float) Math.cos(a0);
						float s0 = (float) Math.sin(a0);
						float c1 = (float) Math.cos(a1);
						float s1 = (float) Math.sin(a1);
						putQuad(vc, pose,
								cx + c0 * rInner, cy + s0 * rInner, innerColor,
								cx + c0 * rOuter, cy + s0 * rOuter, outerColor,
								cx + c1 * rOuter, cy + s1 * rOuter, outerColor,
								cx + c1 * rInner, cy + s1 * rInner, innerColor);
					}
				});
	}

	public static void drawAnnulusRing(GuiGraphics ctx, boolean additive,
									   float cx, float cy, float rInner, float rOuter, int segs,
									   int innerColor, int outerColor) {
		drawAnnulusSector(ctx, additive, cx, cy, rInner, rOuter, 0.0, Math.PI * 2.0, segs, innerColor, outerColor);
	}

	public static void drawLineSegment(GuiGraphics ctx, boolean additive,
									   float x1, float y1, float x2, float y2,
									   float thickness, int col1, int col2) {
		float dx = x2 - x1;
		float dy = y2 - y1;
		float len = (float) Math.hypot(dx, dy);
		if (len < 0.001F || thickness <= 0.01F) {
			return;
		}
		float nx = (-dy / len) * (thickness * 0.5F);
		float ny = (dx / len) * (thickness * 0.5F);
		float pad = thickness + 1.0F;
		submitQuads(ctx, additive,
				Math.min(x1, x2) - pad, Math.min(y1, y2) - pad,
				Math.max(x1, x2) + pad, Math.max(y1, y2) + pad,
				(vc, pose) -> putQuad(vc, pose,
						x1 + nx, y1 + ny, col1,
						x2 + nx, y2 + ny, col2,
						x2 - nx, y2 - ny, col2,
						x1 - nx, y1 - ny, col1));
	}
}
