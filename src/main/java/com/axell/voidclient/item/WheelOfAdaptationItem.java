package com.axell.voidclient.item;

import java.util.function.Consumer;

import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.feature.AdaptationFeature;

import net.minecraft.component.type.TooltipDisplayComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

public class WheelOfAdaptationItem extends Item {
	public WheelOfAdaptationItem(Settings settings) {
		super(settings);
	}

	@Override
	public ActionResult use(World world, PlayerEntity user, Hand hand) {
		if (McCompat.isClient(world)) {
			return ActionResult.SUCCESS;
		}
		if (user instanceof ServerPlayerEntity serverPlayer) {
			if (AdaptationFeature.equipFromHand(serverPlayer, hand)) {
				return ActionResult.SUCCESS;
			}
		}
		return ActionResult.PASS;
	}

	@Override
	public void appendTooltip(
			ItemStack stack,
			TooltipContext context,
			TooltipDisplayComponent displayComponent,
			Consumer<Text> textConsumer,
			TooltipType type
	) {
		textConsumer.accept(Text.translatable("item.void_client.wheel_of_adaptation.desc1").formatted(Formatting.GOLD));
		textConsumer.accept(Text.translatable("item.void_client.wheel_of_adaptation.desc2").formatted(Formatting.GRAY));
		textConsumer.accept(Text.translatable("item.void_client.wheel_of_adaptation.desc3", Text.keybind("key.inventory")).formatted(Formatting.DARK_GRAY));
	}
}
