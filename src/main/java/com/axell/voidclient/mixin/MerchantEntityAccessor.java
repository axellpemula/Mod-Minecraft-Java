package com.axell.voidclient.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractVillager.class)
public interface MerchantEntityAccessor {
	// 1.21.10: updateTrades() has no level parameter (McCompat.updateTrades picks the right call)
	//? if >=1.21.11 {
	@Invoker("updateTrades")
	void void$invokeFillRecipes(ServerLevel world);
	//?} else {
	/*@Invoker("updateTrades")
	void void$invokeFillRecipes();
	*///?}
}
