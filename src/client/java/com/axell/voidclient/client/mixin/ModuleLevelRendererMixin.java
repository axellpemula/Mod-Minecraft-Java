package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.world.WorldHooks;
import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.render.BlockSelection;
import com.axell.voidclient.client.meteor.systems.modules.render.Freecam;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.LevelRenderer;
//? if >=26.1 {
/*import net.minecraft.client.renderer.state.CameraRenderState;
*///?} else {
import org.joml.Matrix4f;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Module system hooks in LevelRenderer (Render category). */
@Mixin(LevelRenderer.class)
public abstract class ModuleLevelRendererMixin {
	// Ambience: custom cloud color (the first int argument is the color on every version; Meteor: extractLevel cloudColor / renderClouds arg)
	@ModifyVariable(method = "addCloudsPass", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private int void$cloudColor(int color) {
		return WorldHooks.cloudColor(color);
	}

	// Block Selection draws its own outline
	@Inject(method = "renderBlockOutline", at = @At("HEAD"), cancellable = true)
	private void void$blockSelection(CallbackInfo ci) {
		if (Modules.get() != null && Modules.get().isActive(BlockSelection.class)) ci.cancel();
	}

	// World -> screen projection for NametagUtils / RenderUtils.center (Meteor hooks GameRenderer#renderLevel)
	//? if >=26.1 {
	/*@Inject(method = "renderLevel", at = @At("HEAD"))
	private void void$levelMatrices(CallbackInfo ci, @Local(argsOnly = true) CameraRenderState camera) {
		if (camera.projectionMatrix != null && camera.viewRotationMatrix != null)
			VoidCore.onLevelMatrices(camera.viewRotationMatrix, camera.projectionMatrix);
	}
	*///?} else {
	@Inject(method = "renderLevel", at = @At("HEAD"))
	private void void$levelMatrices(CallbackInfo ci, @Local(argsOnly = true, ordinal = 0) Matrix4f modelView, @Local(argsOnly = true, ordinal = 1) Matrix4f projection) {
		VoidCore.onLevelMatrices(modelView, projection);
	}
	//?}

	// Freecam: treat the player as a spectator so smart culling does not hide sections around a camera inside blocks
	// (Meteor: CameraMixin isSpectator in extractRenderState)
	@ModifyVariable(method = "cullTerrain", at = @At("HEAD"), argsOnly = true)
	private boolean void$freecamCull(boolean spectator) {
		return spectator || (Modules.get() != null && Modules.get().isActive(Freecam.class));
	}
}
