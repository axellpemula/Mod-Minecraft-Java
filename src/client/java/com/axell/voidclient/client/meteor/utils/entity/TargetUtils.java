/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/utils/entity/TargetUtils.java
 */

package com.axell.voidclient.client.meteor.utils.entity;

import com.axell.voidclient.client.meteor.systems.friends.Friends;
import com.axell.voidclient.client.meteor.utils.Utils;
import com.axell.voidclient.client.meteor.utils.player.PlayerUtils;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

public class TargetUtils {
    private static final List<Entity> ENTITIES = new ArrayList<>();

    private TargetUtils() {
    }

    public static Entity get(Predicate<Entity> isGood, SortPriority sortPriority) {
        ENTITIES.clear();
        getList(ENTITIES, isGood, sortPriority, 1);
        if (!ENTITIES.isEmpty()) {
            return ENTITIES.getFirst();
        }

        return null;
    }

    public static void getList(List<Entity> targetList, Predicate<Entity> isGood, SortPriority sortPriority, int maxCount) {
        targetList.clear();

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity != null && isGood.test(entity)) targetList.add(entity);
        }

        // Void: fake players (Meteor's FakePlayer module) join the target list once that module is ported

        targetList.sort(sortPriority);
        // fast list trimming
        if (targetList.size() > maxCount) {
            targetList.subList(maxCount, targetList.size()).clear();
        }
    }

    public static Player getPlayerTarget(double range, SortPriority priority) {
        if (!Utils.canUpdate()) return null;
        return (Player) get(entity -> {
            if (!(entity instanceof Player player) || entity == mc.player) return false;
            if (player.isDeadOrDying() || player.getHealth() <= 0) return false;
            if (!PlayerUtils.isWithin(entity, range)) return false;
            if (!Friends.get().shouldAttack(player)) return false;
            return EntityUtils.getGameMode(player) == GameType.SURVIVAL;
        }, priority);
    }

    public static boolean isBadTarget(Player target, double range) {
        if (target == null) return true;
        return !PlayerUtils.isWithin(target, range) || !target.isAlive() || target.isDeadOrDying() || target.getHealth() <= 0;
    }
}
