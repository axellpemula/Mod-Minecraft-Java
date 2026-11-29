package com.axell.hardcoretools.mixin;

import java.util.ArrayList;
import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.hardcoretools.feature.ReturnByDeathFeature;

import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.explosion.ExplosionImpl;

/**
 * Capture every block targeted by a server explosion right before block destruction runs,
 * ensuring Return by Death can restore full creeper / TNT / bed / wither craters cleanly.
 */
@Mixin(ExplosionImpl.class)
public abstract class ExplosionMixin {
	@Shadow
	@Final
	private ServerWorld world;

	@Inject(method = "destroyBlocks", at = @At("HEAD"))
	private void hardcoreTools$captureExplodedBlocks(List<BlockPos> positions, CallbackInfo ci) {
		if (positions == null || positions.isEmpty() || this.world == null) {
			return;
		}
		ReturnByDeathFeature.recordExplosionBlocks(this.world, new ArrayList<>(positions));
	}
}
