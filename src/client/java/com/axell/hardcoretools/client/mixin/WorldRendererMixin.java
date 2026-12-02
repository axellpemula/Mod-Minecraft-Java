package com.axell.hardcoretools.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.hardcoretools.client.render.BuilderPreviewWorldRenderer;
import com.axell.hardcoretools.client.render.SystemHologramWorldRenderer;
import com.axell.hardcoretools.client.render.WaypointWorldRenderer;

import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.state.WorldRenderState;
import net.minecraft.client.util.math.MatrixStack;

@Mixin(WorldRenderer.class)
public abstract class WorldRendererMixin {
	@Inject(method = "pushEntityRenders", at = @At("TAIL"), require = 0)
	private void hardcoreTools$pushSystemHolograms(
			MatrixStack matrices,
			WorldRenderState renderStates,
			OrderedRenderCommandQueue queue,
			CallbackInfo ci
	) {
		BuilderPreviewWorldRenderer.renderWorldPreview(matrices, renderStates, queue);
		WaypointWorldRenderer.renderWorldBeacons(matrices, renderStates, queue);
		SystemHologramWorldRenderer.renderWorldHolograms(matrices, renderStates, queue);
	}
}
