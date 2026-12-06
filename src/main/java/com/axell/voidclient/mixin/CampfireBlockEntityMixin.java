package com.axell.voidclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.voidclient.state.VoidStateManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(CampfireBlockEntity.class)
public abstract class CampfireBlockEntityMixin {
	@Shadow
	private int[] cookingProgress;

	@Shadow
	private int[] cookingTime;

	@Inject(
			method = "cookTick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/CampfireBlockEntity;Lnet/minecraft/world/item/crafting/RecipeManager$CachedCheck;)V",
			at = @At("HEAD")
	)
	private static void void$instantCampfireCook(
			ServerLevel world,
			BlockPos pos,
			BlockState state,
			CampfireBlockEntity blockEntity,
			RecipeManager.CachedCheck<?, ?> recipeMatchGetter,
			CallbackInfo ci
	) {
		if (world == null || blockEntity == null || !VoidStateManager.isInstantSmeltEnabled(world.getServer())) {
			return;
		}
		CampfireBlockEntityMixin self = (CampfireBlockEntityMixin) (Object) blockEntity;
		NonNullList<ItemStack> items = blockEntity.getItems();
		int len = Math.min(items.size(), Math.min(self.cookingProgress.length, self.cookingTime.length));
		for (int i = 0; i < len; i++) {
			if (!items.get(i).isEmpty() && self.cookingProgress[i] < self.cookingTime[i]) {
				self.cookingProgress[i] = self.cookingTime[i];
				break;
			}
		}
	}
}
