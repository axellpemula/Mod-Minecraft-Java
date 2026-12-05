package com.axell.voidclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.voidclient.state.VoidStateManager;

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

	@Shadow
	private static int getCookTime(ServerWorld world, AbstractFurnaceBlockEntity furnace) {
		throw new AssertionError();
	}

	@Unique
	private static boolean void$inFastStep = false;

	@Unique
	private int void$inputBeforeTick = 0;

	@Unique
	private int void$cookBeforeTick = 0;

	@Inject(
			method = "tick(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;Lnet/minecraft/block/entity/AbstractFurnaceBlockEntity;)V",
			at = @At("HEAD")
	)
	private static void void$beforeFurnaceTick(
			ServerWorld world,
			BlockPos pos,
			BlockState state,
			AbstractFurnaceBlockEntity blockEntity,
			CallbackInfo ci
	) {
		if (void$inFastStep || world == null || blockEntity == null) {
			return;
		}
		AbstractFurnaceBlockEntityMixin self = (AbstractFurnaceBlockEntityMixin) (Object) blockEntity;
		boolean instantEnabled = VoidStateManager.isInstantSmeltEnabled(world.getServer());
		if (!instantEnabled && self.cookingTotalTime != 1) {
			return;
		}
		// Restore real recipe cook time if a furnace was previously saved with cookingTotalTime == 1
		if (self.cookingTotalTime <= 1 && !blockEntity.getStack(0).isEmpty()) {
			int realCookTime = getCookTime(world, blockEntity);
			if (realCookTime > 1) {
				self.cookingTotalTime = realCookTime;
			}
		}
		if (instantEnabled) {
			self.void$inputBeforeTick = blockEntity.getStack(0).getCount();
			self.void$cookBeforeTick = self.cookingTimeSpent;
		}
	}

	@Inject(
			method = "tick(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;Lnet/minecraft/block/entity/AbstractFurnaceBlockEntity;)V",
			at = @At("TAIL")
	)
	private static void void$finishOneItemWithExactFuel(
			ServerWorld world,
			BlockPos pos,
			BlockState state,
			AbstractFurnaceBlockEntity blockEntity,
			CallbackInfo ci
	) {
		if (void$inFastStep || world == null || blockEntity == null) {
			return;
		}
		if (!VoidStateManager.isInstantSmeltEnabled(world.getServer())) {
			return;
		}

		AbstractFurnaceBlockEntityMixin self = (AbstractFurnaceBlockEntityMixin) (Object) blockEntity;
		int currentInputCount = blockEntity.getStack(0).getCount();
		// Strictly 1 smelted item per server tick (one-by-one, never entire stack at once)
		if (currentInputCount <= 0 || currentInputCount < self.void$inputBeforeTick) {
			return;
		}
		// Proceed only when vanilla confirmed the furnace is actively cooking a valid recipe this tick
		if (self.cookingTimeSpent <= self.void$cookBeforeTick || self.cookingTotalTime <= self.cookingTimeSpent) {
			return;
		}

		void$inFastStep = true;
		try {
			// Fast-forward cook duration for AT MOST 1 item while consuming exact vanilla fuel ticks
			for (int step = 0; step < 16; step++) {
				int beforeStepInput = blockEntity.getStack(0).getCount();
				if (beforeStepInput <= 0 || self.cookingTimeSpent <= 0 || self.cookingTotalTime <= self.cookingTimeSpent) {
					break;
				}

				int remainingCook = self.cookingTotalTime - self.cookingTimeSpent;
				if (self.litTimeRemaining >= remainingCook + 1) {
					int jump = remainingCook - 1;
					if (jump > 0) {
						self.litTimeRemaining -= jump;
						self.cookingTimeSpent += jump;
					}
					AbstractFurnaceBlockEntity.tick(world, pos, world.getBlockState(pos), blockEntity);
					break;
				}

				// Current burning fuel runs out mid-item: jump to refuel boundary so vanilla consumes next fuel item
				int jumpToRefuel = self.litTimeRemaining - 1;
				if (jumpToRefuel > 0) {
					self.litTimeRemaining -= jumpToRefuel;
					self.cookingTimeSpent += jumpToRefuel;
				}
				int cookBeforeRefuelTick = self.cookingTimeSpent;
				AbstractFurnaceBlockEntity.tick(world, pos, world.getBlockState(pos), blockEntity);

				if (blockEntity.getStack(0).getCount() < beforeStepInput || self.cookingTimeSpent <= cookBeforeRefuelTick) {
					break;
				}
			}
		} finally {
			void$inFastStep = false;
		}
	}
}
