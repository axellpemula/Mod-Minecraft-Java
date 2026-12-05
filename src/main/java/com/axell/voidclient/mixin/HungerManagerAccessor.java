package com.axell.voidclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.entity.player.HungerManager;

@Mixin(HungerManager.class)
public interface HungerManagerAccessor {
	@Accessor("exhaustion")
	float void$getExhaustion();

	@Accessor("exhaustion")
	void void$setExhaustion(float exhaustion);
}
