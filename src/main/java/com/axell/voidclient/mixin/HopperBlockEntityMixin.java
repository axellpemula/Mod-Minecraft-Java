package com.axell.voidclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.voidclient.feature.ReturnByDeathFeature;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

@Mixin(HopperBlockEntity.class)
public abstract class HopperBlockEntityMixin {
	@Inject(
			method = "addItem(Lnet/minecraft/world/Container;Lnet/minecraft/world/entity/item/ItemEntity;)Z",
			at = @At("HEAD"),
			cancellable = true
	)
	private static void void$ignoreRbdGhostDrops(Container inventory, ItemEntity itemEntity,
														  CallbackInfoReturnable<Boolean> cir) {
		if (itemEntity != null && itemEntity.getTags().contains(ReturnByDeathFeature.GHOST_DROP_TAG)) {
			cir.setReturnValue(false);
		}
	}
}
