package com.axell.voidclient.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.render.BuilderPreviewWorldRenderer;
import com.axell.voidclient.client.render.SystemHologramWorldRenderer;
import com.axell.voidclient.client.render.WaypointWorldRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.LevelRenderState;

@Mixin(LevelRenderer.class)
public abstract class WorldRendererMixin {
	@Inject(method = "submitEntities", at = @At("TAIL"), require = 0)
	private void void$pushSystemHolograms(
			PoseStack matrices,
			LevelRenderState renderStates,
			SubmitNodeCollector queue,
			CallbackInfo ci
	) {
		BuilderPreviewWorldRenderer.renderWorldPreview(matrices, renderStates, queue);
		WaypointWorldRenderer.renderWorldBeacons(matrices, renderStates, queue);
		SystemHologramWorldRenderer.renderWorldHolograms(matrices, renderStates, queue);
		VoidCore.onRenderLevel(matrices, renderStates, queue); // module system Render3DEvent
	}
}
