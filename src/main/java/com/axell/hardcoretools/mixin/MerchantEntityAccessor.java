package com.axell.hardcoretools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.entity.passive.MerchantEntity;
import net.minecraft.server.world.ServerWorld;

@Mixin(MerchantEntity.class)
public interface MerchantEntityAccessor {
	@Invoker("fillRecipes")
	void hardcoreTools$invokeFillRecipes(ServerWorld world);
}
