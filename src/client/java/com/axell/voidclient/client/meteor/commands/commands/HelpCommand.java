/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/commands/commands/HelpCommand.java
 * Void: without arguments it lists all commands (Meteor showed the help of "help" itself).
 */

package com.axell.voidclient.client.meteor.commands.commands;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import com.axell.voidclient.client.meteor.commands.Command;
import com.axell.voidclient.client.meteor.commands.Commands;
import com.axell.voidclient.client.meteor.commands.arguments.CommandArgumentType;
import com.axell.voidclient.client.meteor.utils.player.ChatUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.Map;

public class HelpCommand extends Command {
    public HelpCommand() {
        super("help", "Shows you what a command does.");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.then(argument("command", CommandArgumentType.create()).executes(context -> {
            showHelp(CommandArgumentType.get(context));
            return SINGLE_SUCCESS;
        }));

        builder.executes(unused -> {
            CommandsCommand.sendList();
            ChatUtils.info("Use (highlight)%shelp <command>(default) for details.", Commands.PREFIX);
            return SINGLE_SUCCESS;
        });
    }

    private void showHelp(Command cmd) {
        MutableComponent msg = Component.literal("");
        msg.append(Component.literal("Help for ").withStyle(ChatFormatting.GRAY).append(Component.literal(cmd.getName()).withStyle(ChatFormatting.YELLOW)));
        msg.append(Component.literal("\n ")).append(Component.literal("Description: ").withStyle(ChatFormatting.GRAY).append(Component.literal(cmd.getDescription()).withStyle(ChatFormatting.WHITE)));

        if (!cmd.getAliases().isEmpty()) {
            msg.append(Component.literal("\n ")).append(Component.literal("Aliases: ").withStyle(ChatFormatting.GRAY));
            msg.append(Component.literal(String.join(", ", cmd.getAliases())).withStyle(ChatFormatting.AQUA));
        }

        msg.append(getUsageText(cmd));
        ChatUtils.sendMsg(msg);
    }

    private MutableComponent getUsageText(Command cmd) {
        ClientSuggestionProvider source = mc.getConnection().getSuggestionsProvider();
        CommandNode<ClientSuggestionProvider> root = Commands.DISPATCHER.getRoot();
        CommandNode<ClientSuggestionProvider> node = root.getChild(cmd.getName());

        MutableComponent usagesText = Component.literal("");

        if (node != null) {
            Map<CommandNode<ClientSuggestionProvider>, String> usages = Commands.DISPATCHER.getSmartUsage(node, source);

            for (String usage : usages.values()) {
                usagesText.append(Component.literal("\n " + cmd + " ").withStyle(ChatFormatting.GREEN)).append(Component.literal(usage).withStyle(ChatFormatting.GREEN));
            }
        }

        if (usagesText.getString().isEmpty()) {
            usagesText.append(Component.literal("\n " + cmd).withStyle(ChatFormatting.GREEN));
        }

        return Component.literal("\n Usage:").withStyle(ChatFormatting.GRAY).append(usagesText);
    }
}
