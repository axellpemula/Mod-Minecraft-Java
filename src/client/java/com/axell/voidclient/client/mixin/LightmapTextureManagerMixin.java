package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LightmapTextureManager.class)
public abstract class LightmapTextureManagerMixin {
	@Shadow
	private boolean dirty;

	@Shadow
	@Final
	private GpuTexture glTexture;

	@Unique
	private boolean void$wasFullbright = false;

	@Inject(method = "update", at = @At("HEAD"), cancellable = true)
	private void void$applyPureFullbright(float tickProgress, CallbackInfo ci) {
		MinecraftClient mc = MinecraftClient.getInstance();
		boolean active = ClientStateSnapshot.INSTANCE.fullbright && mc.world != null;
		if (active) {
			if (!this.void$wasFullbright || this.dirty) {
				this.dirty = false;
				this.void$wasFullbright = true;
				RenderSystem.getDevice().createCommandEncoder().clearColorTexture(this.glTexture, -1);
			}
			ci.cancel();
		} else if (this.void$wasFullbright) {
			this.void$wasFullbright = false;
			this.dirty = true;
		}
	}

	@Inject(method = "getDarkness", at = @At("HEAD"), cancellable = true)
	private void void$suppressDarknessWhenFullbright(LivingEntity entity, float factor, float tickProgress, CallbackInfoReturnable<Float> cir) {
		if (ClientStateSnapshot.INSTANCE.fullbright) {
			cir.setReturnValue(0.0F);
		}
	}
}
