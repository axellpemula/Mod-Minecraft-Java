package com.axell.voidclient.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractVillager.class)
public interface MerchantEntityAccessor {
	@Invoker("updateTrades")
	void void$invokeFillRecipes(ServerLevel world);
}
