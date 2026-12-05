package com.axell.voidclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.voidclient.feature.ReturnByDeathFeature;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(Level.class)
public abstract class WorldMixin {
	@Inject(
			method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
			at = @At("HEAD")
	)
	private void void$beforeSetBlockState(BlockPos pos, BlockState state, int flags, int maxUpdateDepth,
												   CallbackInfoReturnable<Boolean> cir) {
		if (ReturnByDeathFeature.hasAnyActiveObserver() && ((Object) this) instanceof ServerLevel serverWorld) {
			ReturnByDeathFeature.recordBlockChange(serverWorld, pos, state);
		}
	}
}
