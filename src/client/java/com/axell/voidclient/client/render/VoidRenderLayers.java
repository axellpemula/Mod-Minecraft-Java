package com.axell.voidclient.client.render;

import com.axell.voidclient.VoidMod;
import com.axell.voidclient.client.mixin.RenderPipelinesAccessor;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
//? if >=1.21.11 {
import com.axell.voidclient.client.mixin.RenderTypeInvoker;
import net.minecraft.client.renderer.rendertype.RenderSetup;
//?}
//? if >=26.1 {
/*import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.platform.CompareOp;
*///?} else {
import com.mojang.blaze3d.platform.DepthTestFunction;
//?}

/**
 * Render types for the module renderer (ESP boxes, tracers, ...).
 * <ul>
 *   <li>see-through: no depth test, so shapes show through walls (Meteor's non-depth renderer)</li>
 *   <li>depth: depth tested without depth writes, so translucent boxes do not hide each other</li>
 * </ul>
 * Built from vanilla's own line / position-color snippets. 1.21.10 cannot create render types from outside
 * (package-private CompositeRenderType), so it falls back to the vanilla depth-tested types there.
 */
public final class VoidRenderLayers {
	private VoidRenderLayers() {
	}

	public static final RenderPipeline SEE_THROUGH_LINES_PIPELINE = RenderPipelines.register(
			depth(RenderPipeline.builder(RenderPipelinesAccessor.void$linesSnippet())
					.withLocation(id("pipeline/see_through_lines")), true)
					.build());
	public static final RenderPipeline SEE_THROUGH_QUADS_PIPELINE = RenderPipelines.register(
			depth(RenderPipeline.builder(RenderPipelinesAccessor.void$debugFilledSnippet())
					.withLocation(id("pipeline/see_through_quads"))
					.withCull(false), true)
					.build());
	public static final RenderPipeline DEPTH_QUADS_PIPELINE = RenderPipelines.register(
			depth(RenderPipeline.builder(RenderPipelinesAccessor.void$debugFilledSnippet())
					.withLocation(id("pipeline/depth_quads"))
					.withCull(false), false)
					.build());

	private static final RenderType SEE_THROUGH_LINES = create("void_see_through_lines", SEE_THROUGH_LINES_PIPELINE, false);
	private static final RenderType SEE_THROUGH_QUADS = create("void_see_through_quads", SEE_THROUGH_QUADS_PIPELINE, true);
	private static final RenderType DEPTH_QUADS = create("void_depth_quads", DEPTH_QUADS_PIPELINE, true);

	/** never writes depth; {@code seeThrough} skips the depth test entirely */
	private static RenderPipeline.Builder depth(RenderPipeline.Builder builder, boolean seeThrough) {
		//? if >=26.1 {
		/*return builder.withDepthStencilState(new DepthStencilState(seeThrough ? CompareOp.ALWAYS_PASS : CompareOp.LESS_THAN_OR_EQUAL, false));
		*///?} else {
		return builder.withDepthTestFunction(seeThrough ? DepthTestFunction.NO_DEPTH_TEST : DepthTestFunction.LEQUAL_DEPTH_TEST).withDepthWrite(false);
		//?}
	}

	private static RenderType create(String name, RenderPipeline pipeline, boolean quads) {
		//? if >=1.21.11 {
		RenderSetup.RenderSetupBuilder setup = RenderSetup.builder(pipeline);
		if (quads) setup.sortOnUpload();
		return RenderTypeInvoker.void$create(name, setup.createRenderSetup());
		//?} else {
		/*return quads ? RenderTypes.debugQuads() : RenderTypes.lines();
		*///?}
	}

	/** Loads the class during client init so the pipelines register before the first frame. */
	public static void init() {
	}

	/** True when shapes can really be drawn through walls on this Minecraft version. */
	public static boolean seeThroughSupported() {
		//? if >=1.21.11 {
		return true;
		//?} else {
		/*return false;
		*///?}
	}

	public static RenderType lines(boolean seeThrough) {
		return seeThrough ? SEE_THROUGH_LINES : RenderTypes.lines();
	}

	public static RenderType quads(boolean seeThrough) {
		return seeThrough ? SEE_THROUGH_QUADS : DEPTH_QUADS;
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, path);
	}
}
