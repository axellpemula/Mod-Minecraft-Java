package com.axell.voidclient.item;

import java.util.function.Consumer;

import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.feature.HouseBuilderFeature;
import com.axell.voidclient.network.VoidNetworking;
import com.axell.voidclient.state.VoidStateManager;

import net.minecraft.block.BlockState;
import net.minecraft.component.type.TooltipDisplayComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class BlueprintScannerItem extends Item {
	public BlueprintScannerItem(Settings settings) {
		super(settings);
	}

	@Override
	public boolean canMine(ItemStack stack, BlockState state, World world, BlockPos pos, net.minecraft.entity.LivingEntity user) {
		return false;
	}

	@Override
	public ActionResult useOnBlock(ItemUsageContext context) {
		World world = context.getWorld();
		if (McCompat.isClient(world)) {
			return ActionResult.SUCCESS;
		}
		if (!(context.getPlayer() instanceof ServerPlayerEntity player)) {
			return ActionResult.PASS;
		}
		if (!VoidStateManager.canUseTools(player)) {
			VoidNetworking.sendSyncState(player, "Permission denied on this server.", false);
			return ActionResult.FAIL;
		}

		BlockPos clicked = context.getBlockPos();
		if (player.isSneaking()) {
			BlockState clickedState = world.getBlockState(clicked);
			BlockPos entrance = clickedState.isReplaceable() ? clicked : clicked.up();
			HouseBuilderFeature.setScanEntrance(player, entrance, player.getHorizontalFacing());
			VoidNetworking.sendOpenScannerScreen(player);
			return ActionResult.SUCCESS;
		}

		HouseBuilderFeature.setScanPos2(player, clicked);
		return ActionResult.SUCCESS;
	}

	@Override
	public ActionResult use(World world, PlayerEntity user, Hand hand) {
		if (McCompat.isClient(world)) {
			return ActionResult.SUCCESS;
		}
		if (user instanceof ServerPlayerEntity player) {
			if (!VoidStateManager.canUseTools(player)) {
				VoidNetworking.sendSyncState(player, "Permission denied on this server.", false);
				return ActionResult.FAIL;
			}
			VoidNetworking.sendOpenScannerScreen(player);
			return ActionResult.SUCCESS;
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
		textConsumer.accept(Text.translatable("item.void_client.blueprint_scanner.desc1").formatted(Formatting.AQUA));
		textConsumer.accept(Text.translatable("item.void_client.blueprint_scanner.desc2").formatted(Formatting.GRAY));
		textConsumer.accept(Text.translatable("item.void_client.blueprint_scanner.desc3").formatted(Formatting.DARK_GRAY));
	}
}
