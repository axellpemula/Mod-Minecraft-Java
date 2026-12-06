/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/commands/commands/DismountCommand.java
 */

package com.axell.voidclient.client.meteor.commands.commands;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.axell.voidclient.client.meteor.commands.Command;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.world.entity.player.Input;

public class DismountCommand extends Command {
    public DismountCommand() {
        super("dismount", "Dismounts you from entity you are riding.");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.executes(unused -> {
            Input sneak = new Input(false, false, false, false, false, true, false);
            mc.getConnection().send(new ServerboundPlayerInputPacket(sneak));
            return SINGLE_SUCCESS;
        });
    }
}
