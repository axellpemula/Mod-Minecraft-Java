package com.axell.voidclient.mixin;

import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Villager.class)
public interface VillagerEntityAccessor {
	@Accessor("foodLevel")
	int void$getFoodLevel();

	@Accessor("foodLevel")
	void void$setFoodLevel(int foodLevel);

	@Invoker("updateSpecialPrices")
	void void$invokePrepareOffersFor(Player player);

	@Invoker("resetNumberOfRestocks")
	void void$invokeClearDailyRestockCount();
}
