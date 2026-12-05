package com.axell.voidclient.mixin;

import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(FoodData.class)
public interface HungerManagerAccessor {
	@Accessor("exhaustionLevel")
	float void$getExhaustion();

	@Accessor("exhaustionLevel")
	void void$setExhaustion(float exhaustion);
}
