package com.axell.voidclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerEntity;

@Mixin(VillagerEntity.class)
public interface VillagerEntityAccessor {
	@Accessor("foodLevel")
	int void$getFoodLevel();

	@Accessor("foodLevel")
	void void$setFoodLevel(int foodLevel);

	@Invoker("prepareOffersFor")
	void void$invokePrepareOffersFor(PlayerEntity player);

	@Invoker("clearDailyRestockCount")
	void void$invokeClearDailyRestockCount();
}
