/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/commands/Commands.java
 *
 * Void: Meteor's commands run client-side under /vc. The command tree is merged into the server's /vc node
 * (attach) so the vanilla chat suggestions work, and /vc <command> is caught before it reaches the server
 * (handle). Void's own server-side /vc subcommands (config, back, damage, gamemode, gm) keep going to the server.
 * Plain "/vc ..." chat links are put into the chat box for confirmation (handleUnattended).
 */

package com.axell.voidclient.client.meteor.commands;

import com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen;
import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.commands.commands.*;
import com.axell.voidclient.client.meteor.events.game.GameJoinedEvent;
import com.axell.voidclient.client.meteor.utils.player.ChatUtils;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.commands.CommandBuildContext;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

public class Commands {
    /** Void: every Meteor command is typed as /vc <command>. */
    public static final String ROOT = "vc";
    public static final String PREFIX = "/" + ROOT + " ";
    /** Void's server-side /vc subcommands (VoidCommands); no client command may use these names. */
    public static final Set<String> SERVER_SUBCOMMANDS = Set.of("config", "back", "damage", "gamemode", "gm");

    public static final List<Command> COMMANDS = new ArrayList<>();
    public static CommandDispatcher<ClientSuggestionProvider> DISPATCHER = new CommandDispatcher<>();

    private static boolean initialized;
    /** The /vc node we had to create because the server has no Void Client (null when the server sent its own). */
    private static CommandNode<?> createdRoot;

    /** Void: called once the client has started (InputCommand reads mc.options). Meteor: @PostInit. */
    public static void init() {
        if (initialized) return;
        initialized = true;

        add(new VClipCommand());
        add(new HClipCommand());
        add(new DismountCommand());
        add(new DisconnectCommand());
        add(new DamageCommand());
        add(new DropCommand());
        add(new EnchantCommand());
        add(new FakePlayerCommand());
        add(new FriendsCommand());
        add(new CommandsCommand());
        add(new InventoryCommand());
        add(new NbtCommand());
        add(new NotebotCommand());
        add(new PeekCommand());
        add(new EnderChestCommand());
        add(new ProfilesCommand());
        add(new ReloadCommand());
        add(new ResetCommand());
        add(new SayCommand());
        add(new ServerCommand());
        add(new SwarmCommand());
        add(new ToggleCommand());
        add(new SettingCommand());
        add(new SpectateCommand());
        add(new GamemodeCommand());
        add(new SaveMapCommand());
        add(new MacroCommand());
        add(new ModulesCommand());
        add(new BindsCommand());
        add(new GiveCommand());
        add(new NameHistoryCommand());
        add(new BindCommand());
        add(new FovCommand());
        add(new RotationCommand());
        add(new WaypointCommand());
        add(new InputCommand());
        add(new WaspCommand());
        add(new LocateCommand());
        add(new HelpCommand());

        COMMANDS.sort(Comparator.comparing(Command::getName));
        rebuild();

        VoidCore.EVENT_BUS.subscribe(Commands.class);
    }

    public static void add(Command command) {
        for (String name : names(command)) {
            if (SERVER_SUBCOMMANDS.contains(name)) throw new IllegalArgumentException("/vc " + name + " is a Void server command");
        }
        COMMANDS.removeIf(existing -> existing.getName().equals(command.getName()));
        // two commands on the same literal would be merged by brigadier (the later executes wins)
        List<String> mine = names(command);
        for (Command existing : COMMANDS) {
            for (String name : names(existing)) {
                if (mine.contains(name)) throw new IllegalArgumentException("/vc " + name + " is used by both " + existing.getName() + " and " + command.getName());
            }
        }
        COMMANDS.add(command);
    }

    private static List<String> names(Command command) {
        List<String> names = new ArrayList<>(command.getAliases());
        names.add(command.getName());
        return names;
    }

    /** @param message the command without the "/vc " prefix */
    public static void dispatch(String message) throws CommandSyntaxException {
        DISPATCHER.execute(message, mc.getConnection().getSuggestionsProvider());
    }

    public static Command get(String name) {
        for (Command command : COMMANDS) {
            if (command.getName().equals(name)) {
                return command;
            }
        }

        return null;
    }

    // Void: /vc routing

    /**
     * ClientPacketListener#sendCommand HEAD (every typed or sent "/..." command, without the slash).
     *
     * @return true when the command was a client command and must not be sent to the server
     */
    public static boolean handle(String command) {
        if (!initialized || mc.getConnection() == null) return false;
        if (!command.equals(ROOT) && !command.startsWith(ROOT + " ")) return false;

        String rest = command.substring(ROOT.length()).trim();
        boolean serverHasRoot = createdRoot == null || createdRoot != rootNode();

        // Servers without Void Client: /vc and /vc config still open the dashboard
        if (rest.isEmpty() || rest.equals("config")) {
            if (serverHasRoot) return false;
            mc.setScreen(new VoidDashboardScreen());
            return true;
        }

        String first = rest.split(" ", 2)[0];
        if (DISPATCHER.getRoot().getChild(first) == null) {
            if (serverHasRoot) return false; // back, damage, gamemode, ... (VoidCommands)
            ChatUtils.error("Unknown command (highlight)%s(default). Type (highlight)%shelp(default) for the list.", first, PREFIX);
            return true;
        }

        try {
            dispatch(rest);
        } catch (CommandSyntaxException e) {
            ChatUtils.error(e.getMessage());
        } catch (Exception e) {
            ChatUtils.error("Command failed: %s", e.toString());
            VoidCore.LOG.error("/vc {} failed", rest, e);
        }
        return true;
    }

    /**
     * True when {@link #handle} would run {@code command} (without the slash) locally instead of sending it.
     */
    public static boolean isClientCommand(String command) {
        if (!initialized || mc.getConnection() == null) return false;
        if (!command.equals(ROOT) && !command.startsWith(ROOT + " ")) return false;

        String rest = command.substring(ROOT.length()).trim();
        boolean serverHasRoot = createdRoot == null || createdRoot != rootNode();
        if (rest.isEmpty() || rest.equals("config")) return !serverHasRoot;
        if (DISPATCHER.getRoot().getChild(rest.split(" ", 2)[0]) == null) return !serverHasRoot;
        return true;
    }

    /**
     * ClientPacketListener#sendUnattendedCommand HEAD: "/vc ..." from a plain chat link (ClickEvent.RunCommand, which
     * a server can put into any message). Vanilla would send it straight to the server; running it here would let
     * servers trigger client commands, so the command is put into the chat box and only runs once the player presses
     * Enter. Void's own links use MeteorClickEvent / RunnableClickEvent and never get here.
     *
     * @return true when the command was a client command and must not be sent to the server
     */
    public static boolean handleUnattended(String command) {
        if (!isClientCommand(command)) return false;
        mc.setScreen(new ChatScreen("/" + command, false));
        return true;
    }

    private static CommandNode<?> rootNode() {
        ClientPacketListener connection = mc.getConnection();
        return connection == null ? null : connection.getCommands().getRoot().getChild(ROOT);
    }

    /** Rebuilds the client command tree (argument types that use registries must be rebuilt per server). */
    private static void rebuild() {
        DISPATCHER = new CommandDispatcher<>();
        for (Command command : COMMANDS) {
            command.registerTo(DISPATCHER);
        }
    }

    /**
     * ClientPacketListener#handleCommands TAIL and game join: puts the client commands under the server's /vc node
     * (or a new one) so vanilla's chat suggestions and syntax highlighting know them.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void attach(CommandDispatcher<?> target) {
        if (!initialized || target == null) return;

        CommandNode root = target.getRoot();
        CommandNode vc = root.getChild(ROOT);
        if (vc == null) {
            vc = LiteralArgumentBuilder.literal(ROOT).executes(context -> com.mojang.brigadier.Command.SINGLE_SUCCESS).build();
            root.addChild(vc);
            createdRoot = vc;
        } else if (vc != createdRoot) {
            createdRoot = null;
        }

        for (CommandNode child : DISPATCHER.getRoot().getChildren()) {
            if (SERVER_SUBCOMMANDS.contains(child.getName())) continue;
            removeChild(vc, child.getName()); // an older tree from before the last rebuild
            vc.addChild(child);
        }
    }

    private static Field[] childMaps;

    @SuppressWarnings("rawtypes")
    private static void removeChild(CommandNode node, String name) {
        if (node.getChild(name) == null) return;
        try {
            if (childMaps == null) {
                childMaps = new Field[] {
                    CommandNode.class.getDeclaredField("children"),
                    CommandNode.class.getDeclaredField("literals"),
                    CommandNode.class.getDeclaredField("arguments")
                };
                for (Field field : childMaps) field.setAccessible(true);
            }
            for (Field field : childMaps) ((Map<?, ?>) field.get(node)).remove(name);
        } catch (ReflectiveOperationException | RuntimeException e) {
            VoidCore.LOG.warn("Could not replace /vc {} in the command tree", name, e);
        }
    }

    /**
     * Argument types that rely on Minecraft registries access those registries through a {@link CommandBuildContext}
     * object. Since dynamic registries are specific to each server, we need to make a new CommandBuildContext object
     * every time we join a server.
     * <p>
     * The command tree and by extension the {@link CommandDispatcher} also have to be rebuilt because:
     * <ol>
     * <li>Argument types that require registries use a registry wrapper object that is created and stored in the
     *     argument type objects when the command tree is built.
     * <li>Registry entries and keys are compared using referential equality. Even if the data encoded is the same,
     *     registry wrapper objects' dynamic data becomes stale after joining another server.
     * <li>The CommandDispatcher's node merging only adds missing children, it cannot replace stale argument type
     *     objects.
     * </ol>
     *
     * @author Crosby
     */
    @EventHandler
    private static void onJoin(GameJoinedEvent event) {
        ClientPacketListener networkHandler = mc.getConnection();
        if (networkHandler == null) return;
        Command.REGISTRY_ACCESS = CommandBuildContext.simple(networkHandler.registryAccess(), networkHandler.enabledFeatures());

        rebuild();
        attach(networkHandler.getCommands());
    }
}
