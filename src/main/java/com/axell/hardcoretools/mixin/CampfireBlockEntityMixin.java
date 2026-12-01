package com.axell.hardcoretools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.hardcoretools.state.HardcoreStateManager;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.CampfireBlockEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.ServerRecipeManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.BlockPos;

@Mixin(CampfireBlockEntity.class)
public abstract class CampfireBlockEntityMixin {
	@Shadow
	private int[] cookingTimes;

	@Shadow
	private int[] cookingTotalTimes;

	@Inject(
			method = "litServerTick(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;Lnet/minecraft/block/entity/CampfireBlockEntity;Lnet/minecraft/recipe/ServerRecipeManager$MatchGetter;)V",
			at = @At("HEAD")
	)
	private static void hardcoreTools$instantCampfireCook(
			ServerWorld world,
			BlockPos pos,
			BlockState state,
			CampfireBlockEntity blockEntity,
			ServerRecipeManager.MatchGetter<?, ?> recipeMatchGetter,
			CallbackInfo ci
	) {
		if (world == null || blockEntity == null || !HardcoreStateManager.isInstantSmeltEnabled(world.getServer())) {
			return;
		}
		CampfireBlockEntityMixin self = (CampfireBlockEntityMixin) (Object) blockEntity;
		DefaultedList<ItemStack> items = blockEntity.getItemsBeingCooked();
		int len = Math.min(items.size(), Math.min(self.cookingTimes.length, self.cookingTotalTimes.length));
		for (int i = 0; i < len; i++) {
			if (!items.get(i).isEmpty() && self.cookingTimes[i] < self.cookingTotalTimes[i]) {
				self.cookingTimes[i] = self.cookingTotalTimes[i];
				break;
			}
		}
	}
}
