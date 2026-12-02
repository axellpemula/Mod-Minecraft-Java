package com.axell.hardcoretools.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.village.TradeOffer;

@Mixin(TradeOffer.class)
public interface TradeOfferAccessor {
	@Accessor("demandBonus")
	void hardcoreTools$setDemandBonus(int demandBonus);
}
