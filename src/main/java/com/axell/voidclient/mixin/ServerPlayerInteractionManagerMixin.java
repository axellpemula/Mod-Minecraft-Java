package com.axell.voidclient.mixin;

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

import com.axell.voidclient.feature.VeinMinerHandler;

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
	private BlockState void$breakingState;

	@Unique
	private ItemStack void$breakingTool = ItemStack.EMPTY;

	@Unique
	private Set<Integer> void$preBreakItemIds;

	@Inject(method = "tryBreakBlock", at = @At("HEAD"))
	private void void$capturePreBreak(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		if (this.world != null
				&& this.player != null
				&& !this.player.isCreative()
				&& !this.player.isSpectator()
				&& !VeinMinerHandler.isActiveVeinPlayer(this.player.getUuid())) {
			BlockState state = this.world.getBlockState(pos);
			this.void$breakingState = state;
			// Only allocate a tool copy and scan nearby ItemEntities when breaking an Ore or Tree Log;
			// ordinary stone/dirt/building blocks never use preBreakTool or preBreakItemIds.
			if (VeinMinerHandler.needsPreBreakCapture(state)) {
				this.void$breakingTool = this.player.getMainHandStack().copy();
				List<ItemEntity> existing = this.world.getEntitiesByClass(
						ItemEntity.class,
						new Box(pos).expand(2.5),
						e -> !e.isRemoved()
				);
				if (existing.isEmpty()) {
					this.void$preBreakItemIds = Set.of();
				} else {
					Set<Integer> ids = new HashSet<>(existing.size());
					for (ItemEntity ie : existing) {
						ids.add(ie.getId());
					}
					this.void$preBreakItemIds = ids;
				}
			} else {
				this.void$breakingTool = ItemStack.EMPTY;
				this.void$preBreakItemIds = Set.of();
			}
		} else {
			this.void$breakingState = null;
			this.void$breakingTool = ItemStack.EMPTY;
			this.void$preBreakItemIds = null;
		}
	}

	@Inject(method = "tryBreakBlock", at = @At("RETURN"))
	private void void$afterBlockDropsSpawned(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		BlockState capturedState = this.void$breakingState;
		ItemStack capturedTool = this.void$breakingTool;
		Set<Integer> preIds = this.void$preBreakItemIds;
		this.void$breakingState = null;
		this.void$breakingTool = ItemStack.EMPTY;
		this.void$preBreakItemIds = null;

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
