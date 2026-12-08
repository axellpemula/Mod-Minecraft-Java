/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/utils/misc/MeteorStarscript.java
 * Void: the {baritone.*} variables of MeteorStarscript, in their own class so MeteorStarscript never links
 * against Baritone; registered by PathManagers#init when Baritone is installed.
 */

package com.axell.voidclient.client.meteor.pathing;

import baritone.api.BaritoneAPI;
import baritone.api.pathing.goals.Goal;
import baritone.api.process.IBaritoneProcess;
import com.axell.voidclient.client.meteor.utils.misc.MeteorStarscript;
import org.meteordev.starscript.value.Value;
import org.meteordev.starscript.value.ValueMap;

import java.util.Optional;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

public class BaritoneStarscript {
    private static final StringBuilder SB = new StringBuilder();

    private BaritoneStarscript() {
    }

    static void register() {
        MeteorStarscript.ss.set("baritone", new ValueMap()
            .set("is_pathing", () -> Value.bool(BaritoneAPI.getProvider().getPrimaryBaritone().getPathingBehavior().isPathing()))
            .set("distance_to_goal", BaritoneStarscript::baritoneDistanceToGoal)
            .set("process", BaritoneStarscript::baritoneProcess)
            .set("process_name", BaritoneStarscript::baritoneProcessName)
            .set("eta", BaritoneStarscript::baritoneETA)
        );
    }

    private static Value baritoneProcess() {
        Optional<IBaritoneProcess> process = BaritoneAPI.getProvider().getPrimaryBaritone().getPathingControlManager().mostRecentInControl();
        return Value.string(process.isEmpty() ? "" : process.get().displayName0());
    }

    private static Value baritoneProcessName() {
        Optional<IBaritoneProcess> process = BaritoneAPI.getProvider().getPrimaryBaritone().getPathingControlManager().mostRecentInControl();
        if (process.isEmpty()) return Value.string("");

        String className = process.get().getClass().getSimpleName();
        if (className.endsWith("Process")) className = className.substring(0, className.length() - 7);

        SB.append(className);
        int i = 0;
        for (int j = 0; j < className.length(); j++) {
            if (j > 0 && Character.isUpperCase(className.charAt(j))) {
                SB.insert(i, ' ');
                i++;
            }

            i++;
        }

        String name = SB.toString();
        SB.setLength(0);
        return Value.string(name);
    }

    private static Value baritoneETA() {
        if (mc.player == null) return Value.number(0);
        Optional<Double> ticksTillGoal = BaritoneAPI.getProvider().getPrimaryBaritone().getPathingBehavior().estimatedTicksToGoal();
        return ticksTillGoal.map(aDouble -> Value.number(aDouble / 20)).orElseGet(() -> Value.number(0));
    }

    private static Value baritoneDistanceToGoal() {
        Goal goal = BaritoneAPI.getProvider().getPrimaryBaritone().getPathingBehavior().getGoal();
        return Value.number((goal != null && mc.player != null) ? goal.heuristic(mc.player.blockPosition()) : 0);
    }
}
