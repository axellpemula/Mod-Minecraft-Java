package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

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
		boolean active = ClientStateSnapshot.INSTANCE.fullbright && mc.level != null;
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
		if (ClientStateSnapshot.INSTANCE.fullbright) {
			cir.setReturnValue(0.0F);
		}
	}
}
