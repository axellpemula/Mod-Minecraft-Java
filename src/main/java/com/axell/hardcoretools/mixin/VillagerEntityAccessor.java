package com.axell.hardcoretools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerEntity;

@Mixin(VillagerEntity.class)
public interface VillagerEntityAccessor {
	@Accessor("foodLevel")
	int hardcoreTools$getFoodLevel();

	@Accessor("foodLevel")
	void hardcoreTools$setFoodLevel(int foodLevel);

	@Invoker("prepareOffersFor")
	void hardcoreTools$invokePrepareOffersFor(PlayerEntity player);

	@Invoker("clearDailyRestockCount")
	void hardcoreTools$invokeClearDailyRestockCount();
}
