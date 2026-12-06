/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/utils/entity/EntityUtils.java
 */

package com.axell.voidclient.client.meteor.utils.entity;

import com.axell.voidclient.client.compat.ClientCompat;
import com.axell.voidclient.client.meteor.utils.player.PlayerUtils;
import com.axell.voidclient.client.meteor.utils.render.color.Color;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;

import java.util.function.Predicate;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

public class EntityUtils {
    private static final BlockPos.MutableBlockPos testPos = new BlockPos.MutableBlockPos();

    private EntityUtils() {
    }

    public static boolean isAttackable(EntityType<?> type) {
        return type != EntityType.AREA_EFFECT_CLOUD && type != EntityType.ARROW && type != EntityType.FALLING_BLOCK && type != EntityType.FIREWORK_ROCKET && type != EntityType.ITEM && type != EntityType.LLAMA_SPIT && type != EntityType.SPECTRAL_ARROW && type != EntityType.ENDER_PEARL && type != EntityType.EXPERIENCE_BOTTLE && type != EntityType.SPLASH_POTION && type != EntityType.LINGERING_POTION && type != EntityType.TRIDENT && type != EntityType.LIGHTNING_BOLT && type != EntityType.FISHING_BOBBER && type != EntityType.EXPERIENCE_ORB && type != EntityType.EGG;
    }

    // Void: isRideable (lists 1.21.11+ mounts) comes with the Movement modules that use it

    public static boolean isRideable(EntityType<?> type) {
        //? if >=1.21.11 {
        if (type == EntityType.CAMEL_HUSK || type == EntityType.NAUTILUS || type == EntityType.ZOMBIE_NAUTILUS) return true;
        //?}
        return type == EntityType.PIG ||
            type == EntityType.STRIDER ||
            type == EntityType.HORSE ||
            type == EntityType.DONKEY ||
            type == EntityType.MULE ||
            type == EntityType.SKELETON_HORSE ||
            type == EntityType.ZOMBIE_HORSE ||
            type == EntityType.LLAMA ||
            type == EntityType.TRADER_LLAMA ||
            type == EntityType.CAMEL ||
            type == EntityType.MINECART ||
            type == EntityType.OAK_BOAT ||
            type == EntityType.SPRUCE_BOAT ||
            type == EntityType.BIRCH_BOAT ||
            type == EntityType.JUNGLE_BOAT ||
            type == EntityType.ACACIA_BOAT ||
            type == EntityType.CHERRY_BOAT ||
            type == EntityType.DARK_OAK_BOAT ||
            type == EntityType.PALE_OAK_BOAT ||
            type == EntityType.MANGROVE_BOAT ||
            type == EntityType.BAMBOO_RAFT ||
            type == EntityType.ACACIA_CHEST_BOAT ||
            type == EntityType.BIRCH_CHEST_BOAT ||
            type == EntityType.CHERRY_CHEST_BOAT ||
            type == EntityType.DARK_OAK_CHEST_BOAT ||
            type == EntityType.JUNGLE_CHEST_BOAT ||
            type == EntityType.MANGROVE_CHEST_BOAT ||
            type == EntityType.OAK_CHEST_BOAT ||
            type == EntityType.PALE_OAK_CHEST_BOAT ||
            type == EntityType.SPRUCE_CHEST_BOAT ||
            type == EntityType.BAMBOO_CHEST_RAFT ||
            type == EntityType.HAPPY_GHAST;
    }

    public static float getTotalHealth(LivingEntity target) {
        return target.getHealth() + target.getAbsorptionAmount();
    }

    public static int getPing(Player player) {
        if (mc.getConnection() == null) return 0;

        PlayerInfo playerListEntry = mc.getConnection().getPlayerInfo(player.getUUID());
        if (playerListEntry == null) return 0;
        return playerListEntry.getLatency();
    }

    public static GameType getGameMode(Player player) {
        if (player == null) return null;
        PlayerInfo playerListEntry = mc.getConnection().getPlayerInfo(player.getUUID());
        if (playerListEntry == null) return null;
        return playerListEntry.getGameMode();
    }

    public static boolean isAboveWater(Entity entity) {
        BlockPos.MutableBlockPos blockPos = entity.blockPosition().mutable();
        int bottom = mc.level.getMinY();

        while (blockPos.getY() > bottom) {
            BlockState state = mc.level.getBlockState(blockPos);

            // todo is there a better way to replace BlockBehaviour.BlockStateBase#blocksMotion than just copy-pasting the method body?
            Block block = state.getBlock();
            if (block != Blocks.COBWEB && block != Blocks.BAMBOO_SAPLING && state.isSolid()) break;

            Fluid fluid = state.getFluidState().getType();
            if (fluid == Fluids.WATER || fluid == Fluids.FLOWING_WATER) {
                return true;
            }

            blockPos.move(0, -1, 0);
        }

        return false;
    }

    public static boolean isInCobweb(Entity entity) {
        return mc.level.getBlockStatesIfLoaded(entity.getBoundingBox()).anyMatch(state -> state.is(Blocks.COBWEB));
    }

    public static boolean isInRenderDistance(Entity entity) {
        if (entity == null) return false;
        return isInRenderDistance(entity.getX(), entity.getZ());
    }

    public static boolean isInRenderDistance(BlockEntity entity) {
        if (entity == null) return false;
        return isInRenderDistance(entity.getBlockPos().getX(), entity.getBlockPos().getZ());
    }

    public static boolean isInRenderDistance(BlockPos pos) {
        if (pos == null) return false;
        return isInRenderDistance(pos.getX(), pos.getZ());
    }

    public static boolean isInRenderDistance(double posX, double posZ) {
        double x = Math.abs(ClientCompat.camPos(mc.gameRenderer.getMainCamera()).x - posX);
        double z = Math.abs(ClientCompat.camPos(mc.gameRenderer.getMainCamera()).z - posZ);
        double d = (mc.options.renderDistance().get() + 1) * 16;

        return x < d && z < d;
    }

    public static BlockPos getCityBlock(Player player) {
        if (player == null) return null;

        double bestDistanceSquared = 6 * 6;
        Direction bestDirection = null;

        for (Direction direction : Direction.Plane.HORIZONTAL) {
            testPos.set(player.blockPosition().relative(direction));

            BlockBehaviour block = mc.level.getBlockState(testPos).getBlock();
            if (block != Blocks.OBSIDIAN && block != Blocks.NETHERITE_BLOCK && block != Blocks.CRYING_OBSIDIAN
                && block != Blocks.RESPAWN_ANCHOR && block != Blocks.ANCIENT_DEBRIS) continue;

            double testDistanceSquared = PlayerUtils.squaredDistanceTo(testPos);
            if (testDistanceSquared < bestDistanceSquared) {
                bestDistanceSquared = testDistanceSquared;
                bestDirection = direction;
            }
        }

        if (bestDirection == null) return null;
        return player.blockPosition().relative(bestDirection);
    }

    public static String getName(Entity entity) {
        if (entity == null) return null;
        if (entity instanceof Player) return entity.getName().getString();
        return entity.getType().getDescription().getString();
    }

    public static Color getColorFromDistance(Entity entity) {
        // Credit to Icy from Stackoverflow
        Color distanceColor = new Color(255, 255, 255);
        double distance = PlayerUtils.distanceToCamera(entity);
        double percent = distance / 60;

        if (percent < 0 || percent > 1) {
            distanceColor.set(0, 255, 0, 255);
            return distanceColor;
        }

        int r, g;

        if (percent < 0.5) {
            r = 255;
            g = (int) (255 * percent / 0.5);  // Closer to 0.5, closer to yellow (255,255,0)
        } else {
            g = 255;
            r = 255 - (int) (255 * (percent - 0.5) / 0.5); // Closer to 1.0, closer to green (0,255,0)
        }

        distanceColor.set(r, g, 0, 255);
        return distanceColor;
    }

    public static Color getColorFromHealth(Entity entity, Color nonLivingEntityColor) {
        // For entities without health (items, pearls, etc.)
        if (!(entity instanceof LivingEntity living)) {
            return new Color(nonLivingEntityColor);
        }

        float health = living.getHealth();
        float maxHealth = living.getMaxHealth();

        if (maxHealth <= 0) {
            return new Color(nonLivingEntityColor);
        }

        double percent = health / maxHealth;

        percent = Math.clamp(percent, 0.0, 1.0);

        int r, g;

        if (percent < 0.5) {
            // Red to Yellow
            r = 255;
            g = (int) (255 * (percent / 0.5));
        } else {
            // Yellow to Green
            g = 255;
            r = 255 - (int) (255 * ((percent - 0.5) / 0.5));
        }

        return new Color(r, g, 0, 255);
    }

    public static boolean intersectsWithEntity(AABB box, Predicate<Entity> predicate) {
        // Void: vanilla entity lookup instead of Meteor's section-storage accessors
        return !mc.level.getEntities((Entity) null, box, predicate).isEmpty();
    }

    public static EntityType<?> getGroup(Entity entity) {
        return entity.getType();
    }

    // Copied from ServerPlayNetworkHandler#isEntityOnAir
    public static boolean isOnAir(Entity entity) {
        return entity.level().getBlockStates(entity.getBoundingBox().inflate(0.0625).expandTowards(0.0, -0.55, 0.0)).allMatch(BlockBehaviour.BlockStateBase::isAir);
    }
}
