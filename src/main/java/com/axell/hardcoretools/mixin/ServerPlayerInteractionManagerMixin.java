package com.axell.hardcoretools.mixin;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.hardcoretools.feature.VeinMinerHandler;

import net.minecraft.block.BlockState;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.network.ServerPlayerInteractionManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

@Mixin(ServerPlayerInteractionManager.class)
public abstract class ServerPlayerInteractionManagerMixin {
	@Shadow
	protected ServerWorld world;

	@Shadow
	@Final
	protected ServerPlayerEntity player;

	@Unique
	private BlockState hardcoreTools$breakingState;

	@Unique
	private ItemStack hardcoreTools$breakingTool = ItemStack.EMPTY;

	@Unique
	private Set<Integer> hardcoreTools$preBreakItemIds;

	@Inject(method = "tryBreakBlock", at = @At("HEAD"))
	private void hardcoreTools$capturePreBreak(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		if (this.world != null
				&& this.player != null
				&& !this.player.isCreative()
				&& !this.player.isSpectator()
				&& !VeinMinerHandler.isActiveVeinPlayer(this.player.getUuid())) {
			BlockState state = this.world.getBlockState(pos);
			this.hardcoreTools$breakingState = state;
			// Only allocate a tool copy and scan nearby ItemEntities when breaking an Ore or Tree Log;
			// ordinary stone/dirt/building blocks never use preBreakTool or preBreakItemIds.
			if (VeinMinerHandler.needsPreBreakCapture(state)) {
				this.hardcoreTools$breakingTool = this.player.getMainHandStack().copy();
				List<ItemEntity> existing = this.world.getEntitiesByClass(
						ItemEntity.class,
						new Box(pos).expand(2.5),
						e -> !e.isRemoved()
				);
				if (existing.isEmpty()) {
					this.hardcoreTools$preBreakItemIds = Set.of();
				} else {
					Set<Integer> ids = new HashSet<>(existing.size());
					for (ItemEntity ie : existing) {
						ids.add(ie.getId());
					}
					this.hardcoreTools$preBreakItemIds = ids;
				}
			} else {
				this.hardcoreTools$breakingTool = ItemStack.EMPTY;
				this.hardcoreTools$preBreakItemIds = Set.of();
			}
		} else {
			this.hardcoreTools$breakingState = null;
			this.hardcoreTools$breakingTool = ItemStack.EMPTY;
			this.hardcoreTools$preBreakItemIds = null;
		}
	}

	@Inject(method = "tryBreakBlock", at = @At("RETURN"))
	private void hardcoreTools$afterBlockDropsSpawned(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		BlockState capturedState = this.hardcoreTools$breakingState;
		ItemStack capturedTool = this.hardcoreTools$breakingTool;
		Set<Integer> preIds = this.hardcoreTools$preBreakItemIds;
		this.hardcoreTools$breakingState = null;
		this.hardcoreTools$breakingTool = ItemStack.EMPTY;
		this.hardcoreTools$preBreakItemIds = null;

		if (cir.getReturnValue() && capturedState != null && this.world != null && this.player != null) {
			VeinMinerHandler.handlePrimaryBlockBroken(
					this.world,
					this.player,
					pos.toImmutable(),
					capturedState,
					capturedTool,
					preIds == null ? Set.of() : preIds
			);
		}
	}
}
