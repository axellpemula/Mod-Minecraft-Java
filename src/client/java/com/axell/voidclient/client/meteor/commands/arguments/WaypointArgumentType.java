/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/commands/arguments/WaypointArgumentType.java
 * Void: names come from Void's waypoints (ClientStateSnapshot, synced from the server).
 */

package com.axell.voidclient.client.meteor.commands.arguments;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class WaypointArgumentType implements ArgumentType<String> {
    private static final WaypointArgumentType GREEDY = new WaypointArgumentType(true);
    private static final WaypointArgumentType QUOTED = new WaypointArgumentType(false);
    private static final DynamicCommandExceptionType NO_SUCH_WAYPOINT = new DynamicCommandExceptionType(name -> Component.literal("Waypoint with name '" + name + "' doesn't exist."));

    private final boolean greedyString;

    private WaypointArgumentType(boolean greedyString) {
        this.greedyString = greedyString;
    }

    public static WaypointArgumentType create() {
        return GREEDY;
    }

    public static WaypointArgumentType create(boolean greedy) {
        return greedy ? GREEDY : QUOTED;
    }

    public static ClientStateSnapshot.WaypointItem get(CommandContext<?> context) {
        return find(context.getArgument("waypoint", String.class));
    }

    public static ClientStateSnapshot.WaypointItem get(CommandContext<?> context, String name) {
        return find(context.getArgument(name, String.class));
    }

    private static ClientStateSnapshot.WaypointItem find(String name) {
        for (ClientStateSnapshot.WaypointItem waypoint : ClientStateSnapshot.INSTANCE.waypoints) {
            if (waypoint.name.equalsIgnoreCase(name)) return waypoint;
        }
        return null;
    }

    @Override
    public String parse(StringReader reader) throws CommandSyntaxException {
        String argument;
        if (greedyString) {
            argument = reader.getRemaining();
            reader.setCursor(reader.getTotalLength());
        } else argument = reader.readString();

        if (find(argument) == null) throw NO_SUCH_WAYPOINT.create(argument);
        return argument;
    }

    @Override
    public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
        return SharedSuggestionProvider.suggest(getExamples(), builder);
    }

    @Override
    public Collection<String> getExamples() {
        List<String> names = new ArrayList<>();
        for (ClientStateSnapshot.WaypointItem waypoint : ClientStateSnapshot.INSTANCE.waypoints) names.add(waypoint.name);
        return names;
    }
}
