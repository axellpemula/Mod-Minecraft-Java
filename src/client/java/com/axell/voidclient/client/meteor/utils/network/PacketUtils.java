/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/utils/network/PacketUtils.java
 * Without the legacy packet-name table (its packet types differ between Minecraft versions).
 */

package com.axell.voidclient.client.meteor.utils.network;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.Sets;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.network.protocol.configuration.ConfigurationProtocols;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.network.protocol.handshake.HandshakeProtocols;
import net.minecraft.network.protocol.login.LoginProtocols;
import net.minecraft.network.protocol.status.StatusProtocols;
import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

@SuppressWarnings("unused")
public class PacketUtils {
    private static final Map<Identifier, PacketType<? extends Packet<?>>> CLIENTBOUND_PACKETS_MAP;
    private static final Map<Identifier, PacketType<? extends Packet<?>>> SERVERBOUND_PACKETS_MAP;
    private static final Set<PacketType<? extends Packet<?>>> CLIENTBOUND_PACKETS;
    private static final Set<PacketType<? extends Packet<?>>> SERVERBOUND_PACKETS;

    public static Set<PacketType<? extends Packet<?>>> getPackets() {
        return Sets.union(CLIENTBOUND_PACKETS, SERVERBOUND_PACKETS);
    }

    public static Set<PacketType<? extends Packet<?>>> getClientboundPackets() {
        return CLIENTBOUND_PACKETS;
    }

    public static Set<PacketType<? extends Packet<?>>> getServerboundPackets() {
        return SERVERBOUND_PACKETS;
    }

    public static PacketType<? extends Packet<?>> getClientboundPacket(Identifier id) {
        return CLIENTBOUND_PACKETS_MAP.get(id);
    }

    public static PacketType<? extends Packet<?>> getServerboundPacket(Identifier id) {
        return SERVERBOUND_PACKETS_MAP.get(id);
    }

    public static PacketType<? extends Packet<?>> getPacket(Identifier id) {
        PacketType<? extends Packet<?>> clientbound = getClientboundPacket(id);
        return clientbound != null ? clientbound : getServerboundPacket(id);
    }

    public static PacketType<? extends Packet<?>> getPacket(String name) {
        if (name.startsWith("clientbound/")) {
            Identifier identifier = Identifier.tryParse(name.substring(12));
            return CLIENTBOUND_PACKETS_MAP.get(identifier);
        }

        if (name.startsWith("serverbound/")) {
            Identifier identifier = Identifier.tryParse(name.substring(12));
            return SERVERBOUND_PACKETS_MAP.get(identifier);
        }

        Identifier identifier = Identifier.tryParse(name);
        if (identifier != null) {
            PacketType<? extends Packet<?>> type = getPacket(identifier);
            if (type != null) return type;
        }

        return null; // Void: Meteor's legacy (pre-identifier) packet names are not mapped, Void never stored them
    }

    static {
        ImmutableMap.Builder<Identifier, PacketType<? extends Packet<?>>> clientbound = ImmutableMap.builder();
        ImmutableMap.Builder<Identifier, PacketType<? extends Packet<?>>> serverbound = ImmutableMap.builder();

        Stream.of(
                StatusProtocols.CLIENTBOUND_TEMPLATE,
                LoginProtocols.CLIENTBOUND_TEMPLATE,
                ConfigurationProtocols.CLIENTBOUND_TEMPLATE,
                GameProtocols.CLIENTBOUND_TEMPLATE
            ).map(ProtocolInfo.DetailsProvider::details)
            .forEach(details -> details.listPackets((type, unused) -> clientbound.put(type.id(), type)));

        Stream.of(
                HandshakeProtocols.SERVERBOUND_TEMPLATE,
                StatusProtocols.SERVERBOUND_TEMPLATE,
                LoginProtocols.SERVERBOUND_TEMPLATE,
                ConfigurationProtocols.SERVERBOUND_TEMPLATE,
                GameProtocols.SERVERBOUND_TEMPLATE
            ).map(ProtocolInfo.DetailsProvider::details)
            .forEach(details -> details.listPackets((type, unused2) -> serverbound.put(type.id(), type)));

        CLIENTBOUND_PACKETS_MAP = clientbound.buildKeepingLast();
        SERVERBOUND_PACKETS_MAP = serverbound.buildKeepingLast();

        CLIENTBOUND_PACKETS = Set.copyOf(CLIENTBOUND_PACKETS_MAP.values());
        SERVERBOUND_PACKETS = Set.copyOf(SERVERBOUND_PACKETS_MAP.values());
    }

    private PacketUtils() {}
}
