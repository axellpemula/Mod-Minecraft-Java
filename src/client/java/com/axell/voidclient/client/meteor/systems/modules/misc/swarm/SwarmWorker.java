/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/systems/modules/misc/swarm/SwarmWorker.java
 */

package com.axell.voidclient.client.meteor.systems.modules.misc.swarm;

import com.axell.voidclient.client.meteor.pathing.PathManagers;
import com.axell.voidclient.client.meteor.utils.player.ChatUtils;
import net.minecraft.client.Minecraft;
import com.axell.voidclient.client.meteor.commands.Commands;
import net.minecraft.world.level.block.Block;

import java.io.DataInputStream;
import java.io.IOException;
import java.net.Socket;

public class SwarmWorker extends Thread {
    private Socket socket;
    public Block target;

    public SwarmWorker(String ip, int port) {
        try {
            socket = new Socket(ip, port);
        } catch (Exception e) {
            socket = null;
            ChatUtils.warningPrefix("Swarm", "Server not found at %s on port %s.", ip, port);
            e.printStackTrace();
        }

        if (socket != null) start();
    }

    @Override
    public void run() {
        ChatUtils.infoPrefix("Swarm", "Connected to Swarm host on at %s on port %s.", getIp(socket.getInetAddress().getHostAddress()), socket.getPort());

        try {
            DataInputStream in = new DataInputStream(socket.getInputStream());


            while (!isInterrupted()) {
                String read = in.readUTF();

                if (read.startsWith("swarm")) {
                    ChatUtils.infoPrefix("Swarm", "Received command: (highlight)%s", read);

                    // Void: commands are dispatched on the client thread (Meteor dispatched here, off-thread)
                    Minecraft mc = Minecraft.getInstance();
                    mc.execute(() -> {
                        try {
                            if (mc.player != null) Commands.dispatch(read);
                        } catch (Exception e) {
                            ChatUtils.error("Error fetching command.");
                            e.printStackTrace();
                        }
                    });
                }
            }

            in.close();
        } catch (IOException e) {
            ChatUtils.errorPrefix("Swarm", "Error in connection to host.");
            e.printStackTrace();
            disconnect();
        }
    }

    public void disconnect() {
        try {
            socket.close();
        } catch (IOException e) {
            e.printStackTrace();
        }

        PathManagers.get().stop();

        ChatUtils.infoPrefix("Swarm", "Disconnected from host.");

        interrupt();
    }

    public void tick() {
        if (target == null) return;

        PathManagers.get().stop();
        PathManagers.get().mine(target);

        target = null;
    }

    public String getConnection() {
        return getIp(socket.getInetAddress().getHostAddress()) + ":" + socket.getPort();
    }

    private String getIp(String ip) {
        return ip.equals("127.0.0.1") ? "localhost" : ip;
    }
}
