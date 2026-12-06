/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/commands/commands/SayCommand.java
 * Void: the Starscript result is sent through ClientPacketListener#sendChat (signed by vanilla).
 */

package com.axell.voidclient.client.meteor.commands.commands;

import com.axell.voidclient.client.meteor.commands.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;

public class SayCommand extends Command {
    public SayCommand() {
        super("say", "Sends messages in chat.");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.then(argument("message", StringArgumentType.greedyString()).executes(context -> {
            String msg = context.getArgument("message", String.class);
            org.meteordev.starscript.Script script = com.axell.voidclient.client.meteor.utils.misc.MeteorStarscript.compile(msg);

            if (script != null) {
                String message = com.axell.voidclient.client.meteor.utils.misc.MeteorStarscript.run(script);
                if (message != null && !message.isEmpty()) mc.getConnection().sendChat(message);
            }

            return SINGLE_SUCCESS;
        }));
    }
}
