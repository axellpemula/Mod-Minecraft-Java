package com.axell.voidclient.item;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.feature.AdaptationFeature;

public class WheelOfAdaptationItem extends Item {
	public WheelOfAdaptationItem(Properties settings) {
		super(settings);
	}

	@Override
	public InteractionResult use(Level world, Player user, InteractionHand hand) {
		if (McCompat.isClient(world)) {
			return InteractionResult.SUCCESS;
		}
		if (user instanceof ServerPlayer serverPlayer) {
			if (AdaptationFeature.equipFromHand(serverPlayer, hand)) {
				return InteractionResult.SUCCESS;
			}
		}
		return InteractionResult.PASS;
	}

	@Override
	public void appendHoverText(
			ItemStack stack,
			TooltipContext context,
			TooltipDisplay displayComponent,
			Consumer<Component> textConsumer,
			TooltipFlag type
	) {
		textConsumer.accept(Component.translatable("item.void_client.wheel_of_adaptation.desc1").withStyle(ChatFormatting.GOLD));
		textConsumer.accept(Component.translatable("item.void_client.wheel_of_adaptation.desc2").withStyle(ChatFormatting.GRAY));
		textConsumer.accept(Component.translatable("item.void_client.wheel_of_adaptation.desc3", Component.keybind("key.inventory")).withStyle(ChatFormatting.DARK_GRAY));
	}
}
