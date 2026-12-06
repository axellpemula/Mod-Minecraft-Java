/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/commands/commands/FovCommand.java
 * Void: saves options.txt and reports the new value.
 */

package com.axell.voidclient.client.meteor.commands.commands;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.axell.voidclient.client.meteor.commands.Command;
import com.axell.voidclient.client.meteor.utils.player.ChatUtils;
import com.axell.voidclient.client.mixin.OptionInstanceAccessor;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;

public class FovCommand extends Command {
    public FovCommand() {
        super("fov", "Changes your fov.");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.then(argument("fov", IntegerArgumentType.integer(1, 180)).executes(context -> {
            OptionInstanceAccessor fov = (OptionInstanceAccessor) (Object) mc.options.fov();
            Integer value = context.getArgument("fov", Integer.class);
            if (!value.equals(fov.void$getValue())) {
                fov.void$setValue(value);
                fov.void$getOnValueUpdate().accept(value);
            }
            // Void: keep it in options.txt like the video settings slider does
            mc.options.save();
            if (value < 30 || value > 110) {
                ChatUtils.warning("FOV %d is outside the vanilla slider range (30-110); Minecraft resets it to the default on the next start.", value);
            } else {
                ChatUtils.info("FOV set to (highlight)%d(default).", value);
            }
            return SINGLE_SUCCESS;
        }));
    }
}
