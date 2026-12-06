/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/commands/commands/WaypointCommand.java
 * Void: drives Void's own server-side waypoints (Waypoints page). Waypoints are created at your position;
 * "warp" teleports like the page's Warp button. Meteor's "toggle" has no Void equivalent.
 */

package com.axell.voidclient.client.meteor.commands.commands;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.meteor.commands.Command;
import com.axell.voidclient.client.meteor.commands.arguments.WaypointArgumentType;
import com.axell.voidclient.network.VoidNetworking;
import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.network.chat.Component;

public class WaypointCommand extends Command {
    private static final SimpleCommandExceptionType NO_VOID_SERVER = new SimpleCommandExceptionType(Component.literal("This server does not run Void Client, waypoints are not available."));

    public WaypointCommand() {
        super("waypoint", "Manages waypoints.", "wp");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.then(literal("list").executes(unused -> {
            if (ClientStateSnapshot.INSTANCE.waypoints.isEmpty()) error("No created waypoints.");
            else {
                info(ChatFormatting.WHITE + "Created Waypoints:");
                for (ClientStateSnapshot.WaypointItem waypoint : ClientStateSnapshot.INSTANCE.waypoints) {
                    info("Name: (highlight)'%s'(default), Dimension: (highlight)%s(default), Pos: (highlight)%s(default)", waypoint.name, waypoint.dimension, waypointPos(waypoint));
                }
            }
            return SINGLE_SUCCESS;
        }));

        builder.then(literal("get").then(argument("waypoint", WaypointArgumentType.create()).executes(context -> {
            ClientStateSnapshot.WaypointItem waypoint = WaypointArgumentType.get(context);
            info("Name: " + ChatFormatting.WHITE + waypoint.name);
            info("Actual Dimension: " + ChatFormatting.WHITE + waypoint.dimension);
            info("Position: " + ChatFormatting.WHITE + waypointFullPos(waypoint));
            return SINGLE_SUCCESS;
        })));

        builder.then(literal("add")
            .then(argument("waypoint", StringArgumentType.greedyString()).executes(context -> {
                JsonObject o = new JsonObject();
                o.addProperty("name", StringArgumentType.getString(context, "waypoint"));
                o.addProperty("color", ClientStateSnapshot.INSTANCE.selectedWaypointColor);
                send("waypoint_create", o);
                info("Created waypoint with name: (highlight)%s(default)", StringArgumentType.getString(context, "waypoint"));
                return SINGLE_SUCCESS;
            }))
        );

        builder.then(literal("delete").then(argument("waypoint", WaypointArgumentType.create()).executes(context -> {
            ClientStateSnapshot.WaypointItem waypoint = WaypointArgumentType.get(context);
            JsonObject o = new JsonObject();
            o.addProperty("id", waypoint.id);
            send("waypoint_delete", o);
            info("The waypoint (highlight)'%s'(default) has been deleted.", waypoint.name);
            return SINGLE_SUCCESS;
        })));

        builder.then(literal("warp").then(argument("waypoint", WaypointArgumentType.create()).executes(context -> {
            ClientStateSnapshot.WaypointItem waypoint = WaypointArgumentType.get(context);
            JsonObject o = new JsonObject();
            o.addProperty("id", waypoint.id);
            send("waypoint_tp", o);
            return SINGLE_SUCCESS;
        })));
    }

    private static void send(String action, JsonObject o) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        if (!ClientPlayNetworking.canSend(VoidNetworking.ActionC2SPayload.ID)) throw NO_VOID_SERVER.create();
        ClientPlayNetworking.send(new VoidNetworking.ActionC2SPayload(action, o.toString()));
    }

    private String waypointPos(ClientStateSnapshot.WaypointItem waypoint) {
        return "X: " + (int) waypoint.x + " Z: " + (int) waypoint.z;
    }

    private String waypointFullPos(ClientStateSnapshot.WaypointItem waypoint) {
        return "X: " + (int) waypoint.x + ", Y: " + (int) waypoint.y + ", Z: " + (int) waypoint.z;
    }
}
