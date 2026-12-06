package com.axell.voidclient.command;

import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.feature.ActionDispatcher;
import com.axell.voidclient.feature.TeleportFeature;
import com.axell.voidclient.feature.WeaponDamageFeature;
import com.axell.voidclient.network.VoidNetworking;
import com.axell.voidclient.state.VoidStateManager;
import com.axell.voidclient.state.WaypointEntry;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.CommandNode;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public final class VoidCommands {
	private static final String[] MODES = {"creative", "survival", "hardcore", "spectator", "adventure"};

	private VoidCommands() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			// /vc (permission level 0 — works in Hardcore & Survival without Cheats!)
			for (String rootName : new String[]{"vc"}) {
				LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal(rootName)
						.executes(VoidCommands::openDashboard)
						.then(Commands.literal("config").executes(VoidCommands::openDashboard))
						.then(Commands.literal("back").executes(VoidCommands::warpBack))
						.then(Commands.literal("damage")
								.then(Commands.literal("reset").executes(VoidCommands::resetHeldDamage))
								.then(Commands.argument("amount", DoubleArgumentType.doubleArg(0.0, WeaponDamageFeature.MAX_CUSTOM_DAMAGE))
										.executes(ctx -> setHeldDamage(ctx, DoubleArgumentType.getDouble(ctx, "amount"), null))
										.then(Commands.argument("speed", DoubleArgumentType.doubleArg(WeaponDamageFeature.MIN_CUSTOM_SPEED, WeaponDamageFeature.MAX_CUSTOM_SPEED))
												.executes(ctx -> setHeldDamage(ctx,
														DoubleArgumentType.getDouble(ctx, "amount"),
														DoubleArgumentType.getDouble(ctx, "speed"))))))
						.then(buildGameModeBranch("gamemode"))
						.then(buildGameModeBranch("gm"));
				dispatcher.register(root);
			}

			// /vc:config parity alias
			dispatcher.register(Commands.literal("vc:config").executes(VoidCommands::openDashboard));

			// Extend Vanilla's /gamemode with a native "hardcore" literal!
			CommandNode<CommandSourceStack> vanillaGm = dispatcher.getRoot().getChild("gamemode");
			if (vanillaGm != null && vanillaGm.getChild("hardcore") == null) {
				vanillaGm.addChild(
						Commands.literal("hardcore")
								.executes(ctx -> switchMode(ctx, "hardcore"))
								.build()
				);
			}
		});
	}

	private static LiteralArgumentBuilder<CommandSourceStack> buildGameModeBranch(String branchLiteral) {
		LiteralArgumentBuilder<CommandSourceStack> branch = Commands.literal(branchLiteral);
		for (String m : MODES) {
			final String targetMode = m;
			branch.then(Commands.literal(targetMode).executes(ctx -> switchMode(ctx, targetMode)));
		}
		return branch;
	}

	private static int switchMode(CommandContext<CommandSourceStack> ctx, String mode) {
		ServerPlayer player = ctx.getSource().getPlayer();
		if (player == null) {
			ctx.getSource().sendFailure(Component.literal("Only players can switch game mode."));
			return 0;
		}
		if (!VoidStateManager.canUseTools(player)) {
			ctx.getSource().sendFailure(Component.literal("You do not have permission to use Void Client on this server.").withStyle(ChatFormatting.RED));
			return 0;
		}
		String msg = ActionDispatcher.applyGameMode(player, mode);
		if (msg == null) {
			return 0;
		}
		player.displayClientMessage(Component.literal(msg).withStyle("hardcore".equals(mode) ? ChatFormatting.RED : ChatFormatting.GOLD), true);
		VoidNetworking.sendSyncState(player, msg, true);
		return 1;
	}

	private static int openDashboard(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = ctx.getSource().getPlayer();
		if (player == null) {
			ctx.getSource().sendFailure(Component.literal("Only players can open Void Client."));
			return 0;
		}
		if (!VoidStateManager.canUseTools(player)) {
			ctx.getSource().sendFailure(Component.literal("You do not have permission to use Void Client on this server.").withStyle(ChatFormatting.RED));
			return 0;
		}
		VoidNetworking.sendOpenScreen(player);
		return 1;
	}

	private static int warpBack(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = ctx.getSource().getPlayer();
		if (player == null) {
			ctx.getSource().sendFailure(Component.literal("Only players can use /vc back."));
			return 0;
		}
		if (!VoidStateManager.canUseTools(player)) {
			ctx.getSource().sendFailure(Component.literal("You do not have permission to use Void Client on this server.").withStyle(ChatFormatting.RED));
			return 0;
		}
		WaypointEntry target = TeleportFeature.teleportBack(player);
		if (target == null) {
			player.displayClientMessage(Component.literal("✦ No previous teleport location saved yet.").withStyle(ChatFormatting.RED), true);
			return 0;
		}
		player.displayClientMessage(
				Component.literal("↩ Returned to ")
						.withStyle(ChatFormatting.GOLD)
						.append(Component.literal((int) target.x + ", " + (int) target.y + ", " + (int) target.z + " (" + target.dimension.replace("minecraft:", "") + ")").withStyle(ChatFormatting.YELLOW)),
				true
		);
		VoidNetworking.sendSyncState(player, "", true);
		return 1;
	}

	private static int setHeldDamage(CommandContext<CommandSourceStack> ctx, double amount, Double speedOverride) {
		ServerPlayer player = ctx.getSource().getPlayer();
		if (player == null) {
			ctx.getSource().sendFailure(Component.literal("Only players can customize held weapon damage."));
			return 0;
		}
		if (!VoidStateManager.canUseTools(player)) {
			ctx.getSource().sendFailure(Component.literal("You do not have permission to use Void Client on this server.").withStyle(ChatFormatting.RED));
			return 0;
		}
		int slot = McCompat.selectedSlot(player.getInventory());
		ItemStack held = player.getMainHandItem();
		if (held.isEmpty()) {
			player.displayClientMessage(Component.literal("✦ Hold a weapon or item in your main hand first.").withStyle(ChatFormatting.RED), true);
			return 0;
		}
		WeaponDamageFeature.WeaponStats cur = WeaponDamageFeature.readCurrentStackStats(
				held,
				VoidStateManager.get(McCompat.server(player))
		);
		double spd = speedOverride != null ? speedOverride : cur.speed();
		WeaponDamageFeature.applyCustomStatsToSlot(player, slot, amount, spd);
		String msg = "⚔ Forged " + held.getHoverName().getString() + " → " + WeaponDamageFeature.clampDamage(amount)
				+ " DMG · " + WeaponDamageFeature.clampSpeed(spd) + " SPD";
		player.displayClientMessage(Component.literal(msg).withStyle(ChatFormatting.GOLD), true);
		VoidNetworking.sendSyncState(player, msg, true);
		return 1;
	}

	private static int resetHeldDamage(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = ctx.getSource().getPlayer();
		if (player == null) {
			ctx.getSource().sendFailure(Component.literal("Only players can reset held weapon damage."));
			return 0;
		}
		if (!VoidStateManager.canUseTools(player)) {
			ctx.getSource().sendFailure(Component.literal("You do not have permission to use Void Client on this server.").withStyle(ChatFormatting.RED));
			return 0;
		}
		int slot = McCompat.selectedSlot(player.getInventory());
		ItemStack held = player.getMainHandItem();
		if (held.isEmpty()) {
			player.displayClientMessage(Component.literal("✦ Hold a weapon or item in your main hand first.").withStyle(ChatFormatting.RED), true);
			return 0;
		}
		WeaponDamageFeature.resetSlotWeaponToDefault(player, slot);
		String msg = "↺ Reset " + held.getHoverName().getString() + " to default stats";
		player.displayClientMessage(Component.literal(msg).withStyle(ChatFormatting.AQUA), true);
		VoidNetworking.sendSyncState(player, msg, true);
		return 1;
	}
}
