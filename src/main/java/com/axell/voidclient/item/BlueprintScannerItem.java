package com.axell.voidclient.item;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.feature.HouseBuilderFeature;
import com.axell.voidclient.network.VoidNetworking;
import com.axell.voidclient.state.VoidStateManager;

public class BlueprintScannerItem extends Item {
	public BlueprintScannerItem(Properties settings) {
		super(settings);
	}

	@Override
	public boolean canDestroyBlock(ItemStack stack, BlockState state, Level world, BlockPos pos, net.minecraft.world.entity.LivingEntity user) {
		return false;
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level world = context.getLevel();
		if (McCompat.isClient(world)) {
			return InteractionResult.SUCCESS;
		}
		if (!(context.getPlayer() instanceof ServerPlayer player)) {
			return InteractionResult.PASS;
		}
		if (!VoidStateManager.canUseTools(player)) {
			VoidNetworking.sendSyncState(player, "Permission denied on this server.", false);
			return InteractionResult.FAIL;
		}

		BlockPos clicked = context.getClickedPos();
		if (player.isShiftKeyDown()) {
			BlockState clickedState = world.getBlockState(clicked);
			BlockPos entrance = clickedState.canBeReplaced() ? clicked : clicked.above();
			HouseBuilderFeature.setScanEntrance(player, entrance, player.getDirection());
			VoidNetworking.sendOpenScannerScreen(player);
			return InteractionResult.SUCCESS;
		}

		HouseBuilderFeature.setScanPos2(player, clicked);
		return InteractionResult.SUCCESS;
	}

	@Override
	public InteractionResult use(Level world, Player user, InteractionHand hand) {
		if (McCompat.isClient(world)) {
			return InteractionResult.SUCCESS;
		}
		if (user instanceof ServerPlayer player) {
			if (!VoidStateManager.canUseTools(player)) {
				VoidNetworking.sendSyncState(player, "Permission denied on this server.", false);
				return InteractionResult.FAIL;
			}
			VoidNetworking.sendOpenScannerScreen(player);
			return InteractionResult.SUCCESS;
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
		textConsumer.accept(Component.translatable("item.void_client.blueprint_scanner.desc1").withStyle(ChatFormatting.AQUA));
		textConsumer.accept(Component.translatable("item.void_client.blueprint_scanner.desc2").withStyle(ChatFormatting.GRAY));
		textConsumer.accept(Component.translatable("item.void_client.blueprint_scanner.desc3").withStyle(ChatFormatting.DARK_GRAY));
	}
}
