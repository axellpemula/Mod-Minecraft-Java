/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/commands/commands/CommandsCommand.java
 * Void: no "help" alias (it clashed with HelpCommand in the dispatcher); /vc help without arguments prints this list.
 */

package com.axell.voidclient.client.meteor.commands.commands;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.axell.voidclient.client.meteor.commands.Command;
import com.axell.voidclient.client.meteor.commands.Commands;

import com.axell.voidclient.client.meteor.utils.Utils;
import com.axell.voidclient.client.meteor.utils.player.ChatUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

public class CommandsCommand extends Command {
    public CommandsCommand() {
        super("commands", "List of all commands.");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.executes(unused -> {
            sendList();
            return SINGLE_SUCCESS;
        });
    }

    /** Also used by {@code /vc help} without arguments. */
    public static void sendList() {
        ChatUtils.info("--- Commands ((highlight)%d(default)) ---", Commands.COMMANDS.size());

        MutableComponent commands = Component.literal("");
        Commands.COMMANDS.forEach(command -> commands.append(getCommandText(command)));
        ChatUtils.sendMsg(commands);
    }

    private static MutableComponent getCommandText(Command command) {
        // Hover tooltip
        MutableComponent tooltip = Component.literal("");

        tooltip.append(Component.literal(Utils.nameToTitle(command.getName())).withStyle(ChatFormatting.BLUE, ChatFormatting.BOLD)).append("\n");

        MutableComponent aliases = Component.literal(Commands.PREFIX + command.getName());
        if (!command.getAliases().isEmpty()) {
            aliases.append(", ");
            for (String alias : command.getAliases()) {
                if (alias.isEmpty()) continue;
                aliases.append(Commands.PREFIX + alias);
                if (!alias.equals(command.getAliases().getLast())) aliases.append(", ");
            }
        }
        tooltip.append(aliases.withStyle(ChatFormatting.GRAY)).append("\n\n");

        tooltip.append(Component.literal(command.getDescription()).withStyle(ChatFormatting.WHITE));

        // Text
        MutableComponent text = Component.literal(Utils.nameToTitle(command.getName()));
        if (command != Commands.COMMANDS.getLast())
            text.append(Component.literal(", ").withStyle(ChatFormatting.GRAY));
        text.setStyle(text
            .getStyle()
            .withHoverEvent(new HoverEvent.ShowText(tooltip))
            .withClickEvent(new ClickEvent.SuggestCommand(Commands.PREFIX + command.getName()))
        );

        return text;
    }

}
