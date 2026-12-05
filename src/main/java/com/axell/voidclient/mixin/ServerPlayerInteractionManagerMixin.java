package com.axell.voidclient.mixin;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.voidclient.feature.VeinMinerHandler;

@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerInteractionManagerMixin {
	@Shadow
	protected ServerLevel level;

	@Shadow
	@Final
	protected ServerPlayer player;

	@Unique
	private BlockState void$breakingState;

	@Unique
	private ItemStack void$breakingTool = ItemStack.EMPTY;

	@Unique
	private Set<Integer> void$preBreakItemIds;

	@Inject(method = "destroyBlock", at = @At("HEAD"))
	private void void$capturePreBreak(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		if (this.level != null
				&& this.player != null
				&& !this.player.isCreative()
				&& !this.player.isSpectator()
				&& !VeinMinerHandler.isActiveVeinPlayer(this.player.getUUID())) {
			BlockState state = this.level.getBlockState(pos);
			this.void$breakingState = state;
			// Only allocate a tool copy and scan nearby ItemEntities when breaking an Ore or Tree Log;
			// ordinary stone/dirt/building blocks never use preBreakTool or preBreakItemIds.
			if (VeinMinerHandler.needsPreBreakCapture(state)) {
				this.void$breakingTool = this.player.getMainHandItem().copy();
				List<ItemEntity> existing = this.level.getEntitiesOfClass(
						ItemEntity.class,
						new AABB(pos).inflate(2.5),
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

	@Inject(method = "destroyBlock", at = @At("RETURN"))
	private void void$afterBlockDropsSpawned(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		BlockState capturedState = this.void$breakingState;
		ItemStack capturedTool = this.void$breakingTool;
		Set<Integer> preIds = this.void$preBreakItemIds;
		this.void$breakingState = null;
		this.void$breakingTool = ItemStack.EMPTY;
		this.void$preBreakItemIds = null;

		if (cir.getReturnValue() && capturedState != null && this.level != null && this.player != null) {
			VeinMinerHandler.handlePrimaryBlockBroken(
					this.level,
					this.player,
					pos.immutable(),
					capturedState,
					capturedTool,
					preIds == null ? Set.of() : preIds
			);
		}
	}
}
