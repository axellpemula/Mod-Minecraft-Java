package com.axell.voidclient.client.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Vanilla's private pipeline snippets, so Void's see-through pipelines reuse the exact vanilla shaders/uniforms. */
@Mixin(RenderPipelines.class)
public interface RenderPipelinesAccessor {
	@Accessor("LINES_SNIPPET")
	static RenderPipeline.Snippet void$linesSnippet() {
		throw new AssertionError();
	}

	@Accessor("DEBUG_FILLED_SNIPPET")
	static RenderPipeline.Snippet void$debugFilledSnippet() {
		throw new AssertionError();
	}
}
