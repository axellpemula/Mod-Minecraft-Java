/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/utils/player/SwingMode.java
 * Void: Meteor targets 26.3 (ServerboundPunchPacket, animation-aware swing); this uses the 1.21.10-26.1 API.
 */

package com.axell.voidclient.client.meteor.utils.player;

import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.world.InteractionHand;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

public enum SwingMode {
    Both,
    Packet,
    Client,
    None;

    public static SwingMode of(boolean client) {
        return client ? Client : Packet;
    }

    public boolean client() {
        return this == Client || this == Both;
    }

    private boolean server() {
        return this == Packet || this == Both;
    }

    public void attackSwing(InteractionHand hand) {
        if (client() && server()) mc.player.swing(hand); // LocalPlayer#swing animates and sends the packet
        else if (client()) mc.player.swing(hand, false);
        else if (server()) mc.getConnection().send(new ServerboundSwingPacket(hand));
    }

    /** On 1.21.10-26.1 interaction swings still need the swing packet, so Client also notifies the server (Meteor 26.1 behaviour). */
    public void interactSwing(InteractionHand hand) {
        if (client()) mc.player.swing(hand);
        else if (server()) mc.getConnection().send(new ServerboundSwingPacket(hand));
    }
}
