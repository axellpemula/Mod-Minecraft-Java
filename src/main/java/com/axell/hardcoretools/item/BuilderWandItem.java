package com.axell.hardcoretools.item;

import java.util.function.Consumer;

import com.axell.hardcoretools.feature.HouseBuilderFeature;
import com.axell.hardcoretools.network.HardcoreNetworking;
import com.axell.hardcoretools.state.HardcoreStateManager;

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

public class BuilderWandItem extends Item {
	public BuilderWandItem(Settings settings) {
		super(settings);
	}

	@Override
	public ActionResult useOnBlock(ItemUsageContext context) {
		World world = context.getWorld();
		if (world.isClient()) {
			return ActionResult.SUCCESS;
		}
		if (!(context.getPlayer() instanceof ServerPlayerEntity player)) {
			return ActionResult.PASS;
		}
		if (!HardcoreStateManager.canUseTools(player)) {
			HardcoreNetworking.sendSyncState(player, "Permission denied on this server.", false);
			return ActionResult.FAIL;
		}

		BlockPos clicked = context.getBlockPos();
		BlockState clickedState = world.getBlockState(clicked);
		BlockPos anchor = clickedState.isReplaceable() ? clicked : clicked.up();

		if (player.isSneaking()) {
			HouseBuilderFeature.ensurePreviewIfUnset(player, anchor, player.getHorizontalFacing());
			HardcoreNetworking.sendOpenBuilderScreen(player);
			return ActionResult.SUCCESS;
		}

		HouseBuilderFeature.anchorPreview(player, anchor, player.getHorizontalFacing());
		return ActionResult.SUCCESS;
	}

	@Override
	public ActionResult use(World world, PlayerEntity user, Hand hand) {
		if (world.isClient()) {
			return ActionResult.SUCCESS;
		}
		if (user instanceof ServerPlayerEntity player) {
			if (!HardcoreStateManager.canUseTools(player)) {
				HardcoreNetworking.sendSyncState(player, "Permission denied on this server.", false);
				return ActionResult.FAIL;
			}
			HardcoreNetworking.sendOpenBuilderScreen(player);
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
		textConsumer.accept(Text.translatable("item.hardcore_tools.builder_wand.desc1").formatted(Formatting.AQUA));
		textConsumer.accept(Text.translatable("item.hardcore_tools.builder_wand.desc2").formatted(Formatting.GRAY));
		textConsumer.accept(Text.translatable("item.hardcore_tools.builder_wand.desc3").formatted(Formatting.DARK_GRAY));
	}
}
