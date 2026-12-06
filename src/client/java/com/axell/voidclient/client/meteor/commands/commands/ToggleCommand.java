/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/commands/commands/ToggleCommand.java
 */

package com.axell.voidclient.client.meteor.commands.commands;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.axell.voidclient.client.meteor.commands.Command;
import com.axell.voidclient.client.meteor.commands.arguments.ModuleArgumentType;
import com.axell.voidclient.client.meteor.systems.hud.Hud;
import com.axell.voidclient.client.meteor.systems.modules.Module;
import com.axell.voidclient.client.meteor.systems.modules.Modules;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;

import java.util.ArrayList;

public class ToggleCommand extends Command {
    public ToggleCommand() {
        super("toggle", "Toggles a module.", "t");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder
            .then(literal("all")
                .then(literal("on")
                    .executes(unused -> {
                        new ArrayList<>(Modules.get().getAll()).forEach(Module::enable);
                        return SINGLE_SUCCESS;
                    })
                )
                .then(literal("off")
                    .executes(unused2 -> {
                        new ArrayList<>(Modules.get().getActive()).forEach(Module::toggle);
                        return SINGLE_SUCCESS;
                    })
                )
            )
            .then(argument("module", ModuleArgumentType.create())
                .executes(context -> {
                    Module m = ModuleArgumentType.get(context);
                    m.toggle();
                    m.sendToggledMsg();
                    return SINGLE_SUCCESS;
                })
                .then(literal("on")
                    .executes(context -> {
                        Module m = ModuleArgumentType.get(context);
                        m.enable();
                        return SINGLE_SUCCESS;
                    }))
                .then(literal("off")
                    .executes(context -> {
                        Module m = ModuleArgumentType.get(context);
                        m.disable();
                        return SINGLE_SUCCESS;
                    })
                )
            )
            .then(literal("hud")
                .executes(unused4 -> {
                    Hud.get().active = !(Hud.get().active);
                    return SINGLE_SUCCESS;
                })
                .then(literal("on")
                    .executes(unused5 -> {
                        Hud.get().active = true;
                        return SINGLE_SUCCESS;
                    })
                ).then(literal("off")
                    .executes(unused6 -> {
                        Hud.get().active = false;
                        return SINGLE_SUCCESS;
                    })
                )
            );
    }
}
