/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/commands/commands/ReloadCommand.java
 * Void: reloads the systems only (Void has no capes, custom fonts or friend profile lookups).
 */

package com.axell.voidclient.client.meteor.commands.commands;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.axell.voidclient.client.meteor.commands.Command;
import com.axell.voidclient.client.meteor.systems.Systems;
import com.axell.voidclient.client.meteor.systems.friends.Friend;
import com.axell.voidclient.client.meteor.systems.friends.Friends;
import com.axell.voidclient.client.meteor.utils.network.MeteorExecutor;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;

public class ReloadCommand extends Command {
    public ReloadCommand() {
        super("reload", "Reloads many systems.");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.executes(unused -> {
            warning("Reloading systems, this may take a while.");

            Systems.load();

            return SINGLE_SUCCESS;
        });
    }
}
