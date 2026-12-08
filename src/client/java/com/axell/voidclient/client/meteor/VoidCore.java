/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 *
 * Takes the place of Meteor Client's MeteorClient entrypoint for the code ported into
 * com.axell.voidclient.client.meteor: the Orbit event bus, the Minecraft instance, the logger and the
 * folder the module system saves to. Ported files keep calling VoidCore.EVENT_BUS / VoidCore.mc
 * like Meteor's own code calls MeteorClient.EVENT_BUS / MeteorClient.mc.
 */
package com.axell.voidclient.client.meteor;

import com.axell.voidclient.client.meteor.commands.Commands;
import com.axell.voidclient.client.meteor.mixininterface.IMinecraft;
import com.axell.voidclient.client.meteor.utils.world.TickRate;
import com.axell.voidclient.client.render.VoidRenderLayers;
import com.axell.voidclient.client.meteor.events.game.GameJoinedEvent;
import com.axell.voidclient.client.meteor.events.game.GameLeftEvent;
import com.axell.voidclient.client.meteor.events.render.Render2DEvent;
import com.axell.voidclient.client.meteor.events.render.Render3DEvent;
import com.axell.voidclient.client.meteor.events.world.TickEvent;
import com.axell.voidclient.client.meteor.renderer.Renderer2D;
import com.axell.voidclient.client.meteor.renderer.Renderer3D;
import com.axell.voidclient.client.meteor.systems.Systems;
import com.axell.voidclient.client.meteor.systems.modules.Categories;
import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.utils.player.EChestMemory;
import com.axell.voidclient.client.meteor.utils.Utils;
import com.axell.voidclient.client.meteor.utils.network.MeteorExecutor;
import com.axell.voidclient.client.meteor.utils.player.Rotations;
import com.axell.voidclient.client.meteor.utils.render.NametagUtils;
import com.axell.voidclient.client.meteor.utils.render.RenderUtils;
import com.axell.voidclient.client.meteor.utils.render.color.RainbowColors;
import com.axell.voidclient.client.meteor.utils.world.BlockIterator;
import com.mojang.blaze3d.vertex.PoseStack;
import meteordevelopment.orbit.EventBus;
import meteordevelopment.orbit.IEventBus;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.lang.invoke.MethodHandles;

public final class VoidCore {
    public static final String MOD_ID = "void_client";
    /** Shown by the HUD (Text HUD default, Starscript {meteor.name} / {meteor.version}). */
    public static final String NAME = "Void Client";
    public static final String VERSION = FabricLoader.getInstance().getModContainer(MOD_ID)
        .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("");
    public static final String BUILD_NUMBER = "";

    public static Identifier identifier(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
    public static final IEventBus EVENT_BUS = new EventBus();
    /** config/void_client/modules: modules.nbt, friends.nbt */
    public static final File FOLDER = FabricLoader.getInstance().getConfigDir().resolve("void_client").resolve("modules").toFile();
    public static final Logger LOG = LoggerFactory.getLogger("Void Client/Modules");

    public static Minecraft mc;

    private static boolean initialized;

    // Meteor: renderer draws through walls, depthRenderer is depth tested (see Renderer3D#seeThrough)
    private static final Renderer3D RENDERER = new Renderer3D(true);
    private static final Renderer3D DEPTH_RENDERER = new Renderer3D(false);
    private static long lastFrameNanos;

    private VoidCore() {
    }

    /** Called once from VoidModClient#onInitializeClient. */
    public static void init() {
        if (initialized) return;
        initialized = true;

        mc = Minecraft.getInstance();

        // Orbit builds its listeners with LambdaMetafactory and needs a Lookup that can see our classes
        EVENT_BUS.registerLambdaFactory("com.axell.voidclient", (lookupInMethod, klass) ->
            (MethodHandles.Lookup) lookupInMethod.invoke(null, klass, MethodHandles.lookup()));

        if (!FOLDER.exists()) FOLDER.mkdirs();

        VoidRenderLayers.init();
        MeteorExecutor.init();
        BlockIterator.init();
        com.axell.voidclient.client.meteor.utils.world.BlockUtils.init();
        EChestMemory.init();
        Utils.init();
        Rotations.init();
        RainbowColors.init();
        Categories.init();
        Systems.init();
        Modules.get().sortModules();
        Systems.load();
        RenderUtils.init();
        TickRate.INSTANCE.getClass(); // subscribes itself to the event bus
        com.axell.voidclient.client.meteor.utils.misc.CPSUtils.init();
        com.axell.voidclient.client.meteor.utils.misc.MeteorStarscript.init();

        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            IMinecraft im = (IMinecraft) client;
            im.void$preTick(true);
            EVENT_BUS.post(TickEvent.Pre.get());
            im.void$preTick(false);
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> EVENT_BUS.post(TickEvent.Post.get()));
        // Commands read mc.options, which does not exist yet while mods initialize; Baritone (optional) needs the
        // finished Minecraft instance before its primary IBaritone can be used
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            com.axell.voidclient.client.meteor.pathing.PathManagers.init();
            Commands.init();
        });
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
            client.execute(() -> EVENT_BUS.post(GameJoinedEvent.get())));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
            client.execute(() -> EVENT_BUS.post(GameLeftEvent.get())));
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "modules_hud"), (graphics, tickCounter) -> {
            if (Utils.canUpdate() && !mc.options.hideGui) {
                Renderer2D.setGraphics(graphics);
                EVENT_BUS.post(Render2DEvent.get(graphics, graphics.guiWidth(), graphics.guiHeight(), tickCounter.getGameTimeDeltaPartialTick(true)));
                Renderer2D.setGraphics(null);
            }
        });

        Runtime.getRuntime().addShutdownHook(new Thread(Systems::save, "Void Client module save"));
        LOG.info("Module system ready: {} modules", Modules.get().getCount());
    }

    /** ModuleLevelRendererMixin (LevelRenderer#renderLevel HEAD): camera matrices for world -> screen projection. */
    public static void onLevelMatrices(Matrix4fc modelView, Matrix4fc projection) {
        if (mc == null || mc.level == null) return;
        RenderUtils.updateScreenCenter(projection, modelView);
        NametagUtils.onRender(modelView);
    }

    /** Last level render state seen by {@link #onRenderLevel} (camera state for entity re-submits). */
    public static LevelRenderState levelState;

    /** WorldRendererMixin (LevelRenderer#submitEntities): modules draw boxes/lines through Render3DEvent. */
    public static void onRenderLevel(PoseStack matrices, LevelRenderState state, SubmitNodeCollector queue) {
        levelState = state;
        if (mc == null || !Utils.canUpdate() || state == null || state.cameraRenderState == null || state.cameraRenderState.pos == null) return;

        long now = System.nanoTime();
        Utils.frameTime = lastFrameNanos == 0 ? 0 : (now - lastFrameNanos) / 1_000_000_000.0;
        lastFrameNanos = now;

        Vec3 cam = state.cameraRenderState.pos;
        RENDERER.begin(cam.x, cam.y, cam.z);
        DEPTH_RENDERER.begin(cam.x, cam.y, cam.z);

        float tickDelta = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        EVENT_BUS.post(Render3DEvent.get(matrices, RENDERER, DEPTH_RENDERER, tickDelta, cam.x, cam.y, cam.z));

        DEPTH_RENDERER.render(matrices, queue);
        RENDERER.render(matrices, queue);
    }
}
