package com.axell.voidclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.village.TradeOffer;

@Mixin(TradeOffer.class)
public interface TradeOfferAccessor {
	@Accessor("demandBonus")
	void void$setDemandBonus(int demandBonus);
}
