package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.NoRender;
import com.axell.voidclient.client.meteor.systems.modules.render.Xray;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import net.minecraft.client.Minecraft;
//? if >=26.1 {
/*import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.state.LightmapRenderState;
*///?} else {
import net.minecraft.client.renderer.LightTexture;
//?}
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

//? if >=26.1 {
/*@Mixin(Lightmap.class)
public abstract class LightmapTextureManagerMixin {
	@Shadow
	@Final
	private GpuTexture texture;

	@Unique
	private boolean void$wasFullbright = false;

	// 26.1: the lightmap is rebuilt from an extracted render state; a cancelled render keeps the white texture.
	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void void$applyPureFullbright(LightmapRenderState renderState, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		boolean active = (ClientStateSnapshot.INSTANCE.fullbright || ModuleHooks.isActive(Xray.class)) && mc.level != null; // Xray: full light like Meteor
		if (active) {
			if (!this.void$wasFullbright || renderState.needsUpdate) {
				this.void$wasFullbright = true;
				RenderSystem.getDevice().createCommandEncoder().clearColorTexture(this.texture, -1);
			}
			ci.cancel();
		} else if (this.void$wasFullbright) {
			this.void$wasFullbright = false;
			renderState.needsUpdate = true;
		}
	}
}
*///?} else {
@Mixin(LightTexture.class)
public abstract class LightmapTextureManagerMixin {
	@Shadow
	private boolean updateLightTexture;

	@Shadow
	@Final
	private GpuTexture texture;

	@Unique
	private boolean void$wasFullbright = false;

	@Inject(method = "updateLightTexture", at = @At("HEAD"), cancellable = true)
	private void void$applyPureFullbright(float tickProgress, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		boolean active = (ClientStateSnapshot.INSTANCE.fullbright || ModuleHooks.isActive(Xray.class)) && mc.level != null; // Xray: full light like Meteor
		if (active) {
			if (!this.void$wasFullbright || this.updateLightTexture) {
				this.updateLightTexture = false;
				this.void$wasFullbright = true;
				RenderSystem.getDevice().createCommandEncoder().clearColorTexture(this.texture, -1);
			}
			ci.cancel();
		} else if (this.void$wasFullbright) {
			this.void$wasFullbright = false;
			this.updateLightTexture = true;
		}
	}

	@Inject(method = "calculateDarknessScale", at = @At("HEAD"), cancellable = true)
	private void void$suppressDarknessWhenFullbright(LivingEntity entity, float factor, float tickProgress, CallbackInfoReturnable<Float> cir) {
		if (ClientStateSnapshot.INSTANCE.fullbright || ModuleHooks.noRender(NoRender::noDarkness)) {
			cir.setReturnValue(0.0F);
		}
	}
}
//?}
