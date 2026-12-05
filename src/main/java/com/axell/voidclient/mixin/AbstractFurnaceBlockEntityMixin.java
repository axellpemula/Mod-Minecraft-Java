package com.axell.voidclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.voidclient.state.VoidStateManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class AbstractFurnaceBlockEntityMixin {
	@Shadow
	int litTimeRemaining;

	@Shadow
	int cookingTimer;

	@Shadow
	int cookingTotalTime;

	@Shadow
	private static int getTotalCookTime(ServerLevel world, AbstractFurnaceBlockEntity furnace) {
		throw new AssertionError();
	}

	@Unique
	private static boolean void$inFastStep = false;

	@Unique
	private int void$inputBeforeTick = 0;

	@Unique
	private int void$cookBeforeTick = 0;

	@Inject(
			method = "serverTick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity;)V",
			at = @At("HEAD")
	)
	private static void void$beforeFurnaceTick(
			ServerLevel world,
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
		if (self.cookingTotalTime <= 1 && !blockEntity.getItem(0).isEmpty()) {
			int realCookTime = getTotalCookTime(world, blockEntity);
			if (realCookTime > 1) {
				self.cookingTotalTime = realCookTime;
			}
		}
		if (instantEnabled) {
			self.void$inputBeforeTick = blockEntity.getItem(0).getCount();
			self.void$cookBeforeTick = self.cookingTimer;
		}
	}

	@Inject(
			method = "serverTick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity;)V",
			at = @At("TAIL")
	)
	private static void void$finishOneItemWithExactFuel(
			ServerLevel world,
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
		int currentInputCount = blockEntity.getItem(0).getCount();
		// Strictly 1 smelted item per server tick (one-by-one, never entire stack at once)
		if (currentInputCount <= 0 || currentInputCount < self.void$inputBeforeTick) {
			return;
		}
		// Proceed only when vanilla confirmed the furnace is actively cooking a valid recipe this tick
		if (self.cookingTimer <= self.void$cookBeforeTick || self.cookingTotalTime <= self.cookingTimer) {
			return;
		}

		void$inFastStep = true;
		try {
			// Fast-forward cook duration for AT MOST 1 item while consuming exact vanilla fuel ticks
			for (int step = 0; step < 16; step++) {
				int beforeStepInput = blockEntity.getItem(0).getCount();
				if (beforeStepInput <= 0 || self.cookingTimer <= 0 || self.cookingTotalTime <= self.cookingTimer) {
					break;
				}

				int remainingCook = self.cookingTotalTime - self.cookingTimer;
				if (self.litTimeRemaining >= remainingCook + 1) {
					int jump = remainingCook - 1;
					if (jump > 0) {
						self.litTimeRemaining -= jump;
						self.cookingTimer += jump;
					}
					AbstractFurnaceBlockEntity.serverTick(world, pos, world.getBlockState(pos), blockEntity);
					break;
				}

				// Current burning fuel runs out mid-item: jump to refuel boundary so vanilla consumes next fuel item
				int jumpToRefuel = self.litTimeRemaining - 1;
				if (jumpToRefuel > 0) {
					self.litTimeRemaining -= jumpToRefuel;
					self.cookingTimer += jumpToRefuel;
				}
				int cookBeforeRefuelTick = self.cookingTimer;
				AbstractFurnaceBlockEntity.serverTick(world, pos, world.getBlockState(pos), blockEntity);

				if (blockEntity.getItem(0).getCount() < beforeStepInput || self.cookingTimer <= cookBeforeRefuelTick) {
					break;
				}
			}
		} finally {
			void$inFastStep = false;
		}
	}
}
