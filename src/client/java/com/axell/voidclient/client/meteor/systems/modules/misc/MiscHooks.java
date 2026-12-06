/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/BeaconScreenMixin.java
 * Also from DisconnectedScreenMixin.java and RenderSystemMixin.java of the same revision.
 * Static helpers for the Misc mixins (code called from mixins lives outside the mixin package).
 */

package com.axell.voidclient.client.meteor.systems.modules.misc;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.mixin.MinecraftInvoker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.BeaconScreen;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

public final class MiscHooks {
    private static boolean beaconFailureLogged;

    private MiscHooks() {}

    // Auto Reconnect (DisconnectedScreen)

    public static double reconnectDelayTicks() {
        AutoReconnect autoReconnect = ModuleHooks.get(AutoReconnect.class);
        return autoReconnect == null ? 0 : autoReconnect.time.get() * 20;
    }

    public static boolean showReconnectButtons() {
        AutoReconnect autoReconnect = ModuleHooks.get(AutoReconnect.class);
        return autoReconnect != null && autoReconnect.lastServerConnection != null && !autoReconnect.button.get();
    }

    public static boolean autoReconnectActive() {
        return ModuleHooks.isActive(AutoReconnect.class);
    }

    public static boolean autoReconnectReady() {
        AutoReconnect autoReconnect = ModuleHooks.get(AutoReconnect.class);
        return autoReconnect != null && autoReconnect.isActive() && autoReconnect.lastServerConnection != null;
    }

    public static void toggleAutoReconnect() {
        AutoReconnect autoReconnect = ModuleHooks.get(AutoReconnect.class);
        if (autoReconnect != null) autoReconnect.toggle();
    }

    public static void reconnect() {
        AutoReconnect autoReconnect = ModuleHooks.get(AutoReconnect.class);
        if (autoReconnect == null || autoReconnect.lastServerConnection == null) return;
        var lastServer = autoReconnect.lastServerConnection;
        ConnectScreen.startConnecting(new TitleScreen(), Minecraft.getInstance(), lastServer.left(), lastServer.right(), false, null);
    }

    // Inventory Tweaks frame input (RenderSystem#flipFrame / Minecraft#tick)

    public static boolean frameInput() {
        InventoryTweaks tweaks = ModuleHooks.get(InventoryTweaks.class);
        return tweaks != null && tweaks.frameInput();
    }

    public static void onFlipFrame() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || !frameInput()) return;
        ((MinecraftInvoker) mc).void$handleKeybinds();
    }

    // Better Beacons

    /**
     * Meteor replaces the beacon buttons with a 3x2 grid of every effect (primary: always selectable, secondary: tier 4).
     * The button classes are package-private inner classes, so Void finds the power-button constructor on the buttons
     * vanilla just created (reflection by signature, which works with intermediary and official names alike).
     *
     * @return whether the buttons were replaced
     */
    public static boolean rebuildBeaconButtons(BeaconScreen screen, List<?> beaconButtons, int leftPos, int topPos, int levels,
                                               Consumer<AbstractWidget> remove, Consumer<AbstractWidget> add) {
        try {
            Constructor<?> powerButton = null;
            List<AbstractWidget> old = new ArrayList<>();
            for (Object button : beaconButtons) {
                Constructor<?> ctor = findPowerButtonConstructor(button.getClass());
                if (ctor == null && button.getClass().getSuperclass() != null) ctor = findPowerButtonConstructor(button.getClass().getSuperclass());
                if (ctor == null) continue; // confirm / cancel buttons stay
                if (powerButton == null || findPowerButtonConstructor(button.getClass()) != null) powerButton = ctor;
                if (button instanceof AbstractWidget widget) old.add(widget);
            }
            if (powerButton == null) return false;
            powerButton.setAccessible(true);

            List<Holder<MobEffect>> effects = BeaconBlockEntity.BEACON_EFFECTS.stream().flatMap(Collection::stream).toList();
            List<AbstractWidget> created = new ArrayList<>();
            for (int x = 0; x < 3; x++) {
                for (int y = 0; y < 2; y++) {
                    Holder<MobEffect> effect = effects.get(x * 2 + y);
                    int xMin = leftPos + x * 25;
                    int yMin = topPos + y * 25;
                    created.add((AbstractWidget) powerButton.newInstance(screen, xMin + 27, yMin + 32, effect, true, -1));
                    AbstractWidget secondaryWidget = (AbstractWidget) powerButton.newInstance(screen, xMin + 133, yMin + 32, effect, false, 3);
                    if (levels != 4) secondaryWidget.active = false;
                    created.add(secondaryWidget);
                }
            }

            for (AbstractWidget widget : old) {
                remove.accept(widget);
                beaconButtons.remove(widget);
            }
            created.forEach(add);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!beaconFailureLogged) {
                beaconFailureLogged = true;
                VoidCore.LOG.error("Better Beacons could not rebuild the beacon buttons", e);
            }
            return false;
        }
    }

    /** {@code BeaconPowerButton(BeaconScreen outer, int x, int y, Holder<MobEffect> effect, boolean isPrimary, int tier)} */
    private static Constructor<?> findPowerButtonConstructor(Class<?> klass) {
        for (Constructor<?> ctor : klass.getDeclaredConstructors()) {
            Class<?>[] p = ctor.getParameterTypes();
            if (p.length == 6 && p[0] == BeaconScreen.class && p[1] == int.class && p[2] == int.class && p[3] == Holder.class
                && p[4] == boolean.class && p[5] == int.class) return ctor;
        }
        return null;
    }
}
