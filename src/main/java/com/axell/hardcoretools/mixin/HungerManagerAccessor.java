package com.axell.hardcoretools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.entity.player.HungerManager;

@Mixin(HungerManager.class)
public interface HungerManagerAccessor {
	@Accessor("exhaustion")
	float hardcoreTools$getExhaustion();

	@Accessor("exhaustion")
	void hardcoreTools$setExhaustion(float exhaustion);
}
