package com.axell.hardcoretools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.hardcoretools.state.HardcoreStateManager;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class AbstractFurnaceBlockEntityMixin {
	@Shadow
	int litTimeRemaining;

	@Shadow
	int cookingTimeSpent;

	@Shadow
	int cookingTotalTime;

	@Unique
	private static boolean hardcoreTools$inFastBatch = false;

	@Inject(
			method = "getCookTime(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/block/entity/AbstractFurnaceBlockEntity;)I",
			at = @At("RETURN"),
			cancellable = true
	)
	private static void hardcoreTools$instantCookTime(
			ServerWorld world,
			AbstractFurnaceBlockEntity furnace,
			CallbackInfoReturnable<Integer> cir
	) {
		if (world != null && HardcoreStateManager.isInstantSmeltEnabled(world.getServer())) {
			cir.setReturnValue(1);
		}
	}

	@Inject(
			method = "tick(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;Lnet/minecraft/block/entity/AbstractFurnaceBlockEntity;)V",
			at = @At("HEAD")
	)
	private static void hardcoreTools$beforeFurnaceTick(
			ServerWorld world,
			BlockPos pos,
			BlockState state,
			AbstractFurnaceBlockEntity blockEntity,
			CallbackInfo ci
	) {
		if (world == null || blockEntity == null) {
			return;
		}
		AbstractFurnaceBlockEntityMixin self = (AbstractFurnaceBlockEntityMixin) (Object) blockEntity;
		if (HardcoreStateManager.isInstantSmeltEnabled(world.getServer())) {
			if (self.cookingTotalTime > 1) {
				self.cookingTotalTime = 1;
			}
			if (self.cookingTimeSpent >= self.cookingTotalTime) {
				self.cookingTimeSpent = 0;
			}
		} else if (self.cookingTotalTime == 1 && !blockEntity.getStack(0).isEmpty()) {
			self.cookingTotalTime = 200;
		}
	}

	@Inject(
			method = "tick(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;Lnet/minecraft/block/entity/AbstractFurnaceBlockEntity;)V",
			at = @At("TAIL")
	)
	private static void hardcoreTools$finishStackInstantly(
			ServerWorld world,
			BlockPos pos,
			BlockState state,
			AbstractFurnaceBlockEntity blockEntity,
			CallbackInfo ci
	) {
		if (hardcoreTools$inFastBatch || world == null || blockEntity == null) {
			return;
		}
		if (!HardcoreStateManager.isInstantSmeltEnabled(world.getServer())) {
			return;
		}
		AbstractFurnaceBlockEntityMixin self = (AbstractFurnaceBlockEntityMixin) (Object) blockEntity;
		if (self.litTimeRemaining <= 0 || blockEntity.getStack(0).isEmpty()) {
			return;
		}

		hardcoreTools$inFastBatch = true;
		try {
			for (int i = 0; i < 63; i++) {
				int beforeCount = blockEntity.getStack(0).getCount();
				if (beforeCount <= 0 || (self.litTimeRemaining <= 0 && blockEntity.getStack(1).isEmpty())) {
					break;
				}
				AbstractFurnaceBlockEntity.tick(world, pos, state, blockEntity);
				if (blockEntity.getStack(0).getCount() >= beforeCount) {
					break;
				}
			}
		} finally {
			hardcoreTools$inFastBatch = false;
		}
	}
}
