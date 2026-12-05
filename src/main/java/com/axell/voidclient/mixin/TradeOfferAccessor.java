package com.axell.voidclient.mixin;

import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MerchantOffer.class)
public interface TradeOfferAccessor {
	@Accessor("demand")
	void void$setDemandBonus(int demandBonus);
}
