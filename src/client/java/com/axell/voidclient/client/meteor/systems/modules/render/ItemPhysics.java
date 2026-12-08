/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/systems/modules/render/ItemPhysics.java
 */

package com.axell.voidclient.client.meteor.systems.modules.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.axell.voidclient.client.meteor.events.render.ApplyTransformationEvent;
import com.axell.voidclient.client.meteor.events.render.RenderItemEntityEvent;
import com.axell.voidclient.client.mixin.ModuleItemStackRenderStateAccessor;
import com.axell.voidclient.client.mixin.ModuleLayerRenderStateAccessor;
import com.axell.voidclient.client.meteor.settings.BoolSetting;
import com.axell.voidclient.client.meteor.settings.Setting;
import com.axell.voidclient.client.meteor.settings.SettingGroup;
import com.axell.voidclient.client.meteor.systems.modules.Categories;
import com.axell.voidclient.client.meteor.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.List;

public class ItemPhysics extends Module {
    private static final float PIXEL_SIZE = 1f / 16f;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Boolean> randomRotation = sgGeneral.add(new BoolSetting.Builder()
        .name("random-rotation")
        .description("Adds a random rotation to every item.")
        .defaultValue(true)
        .build()
    );

    private final RandomSource random = RandomSource.create();
    private boolean skipTransformation;

    public ItemPhysics() {
        super(Categories.Render, "item-physics", "Applies physics to items on the ground.");
    }

    @EventHandler
    private void onRenderItemEntity(RenderItemEntityEvent event) {
        // Void: without the entity (render state not tagged) vanilla rendering is kept instead of drawing nothing
        if (event.itemEntity == null) return;
        event.cancel();

        if (event.renderState.item.isEmpty())
            return;

        PoseStack matrices = event.matrixStack;

        random.setSeed(event.itemEntity.getId() * 89748956L);

        for (int i = 0; i < ((ModuleItemStackRenderStateAccessor) event.renderState.item).void$getActiveLayerCount(); i++) {
            ItemStackRenderState.LayerRenderState layer = ((ModuleItemStackRenderStateAccessor) event.renderState.item).void$getLayers()[i];
            ModelInfo info = getInfo(((ModuleLayerRenderStateAccessor) layer).void$getQuads());

            matrices.pushPose();
            applyTransformation(matrices, ((ModuleLayerRenderStateAccessor) layer).void$getTransform());
            matrices.translate(0, info.offsetY, 0);
            offsetInWater(matrices, event.itemEntity);

            if (info.flat) {
                matrices.mulPose(Axis.XP.rotationDegrees(90));
                matrices.translate(0, 0, info.offsetZ);
            }

            if (randomRotation.get()) {
                var axis = Axis.YP;
                var x = 0.5f;
                var y = 0.0f;
                var z = 0.5f;

                if (info.flat) {
                    axis = Axis.ZP;
                    y = 0.5f;
                    z = 0.0f;
                }

                float degrees = (random.nextFloat() * 2 - 1) * 90;

                matrices.translate(x, y, z);
                matrices.mulPose(axis.rotationDegrees(degrees));
                matrices.translate(-x, -y, -z);
            }

            renderLayer(event, info);

            matrices.popPose();
        }
    }

    @EventHandler
    private void onApplyTransformation(ApplyTransformationEvent event) {
        if (skipTransformation)
            event.cancel();
    }

    private void renderLayer(RenderItemEntityEvent event, ModelInfo info) {
        PoseStack matrices = event.matrixStack;
        skipTransformation = true;

        for (int j = 0; j < event.renderState.count; j++) {
            matrices.pushPose();

            if (j > 0) {
                float x = (random.nextFloat() * 2 - 1) * 0.25f;
                float z = (random.nextFloat() * 2 - 1) * 0.25f;
                translate(matrices, info, x, 0, z);
            }

            event.renderState.item.submit(matrices, event.renderCommandQueue, event.light, OverlayTexture.NO_OVERLAY, event.renderState.outlineColor);

            matrices.popPose();

            float y = Math.max(random.nextFloat() * PIXEL_SIZE, PIXEL_SIZE / 2f);
            translate(matrices, info, 0, y, 0);
        }

        skipTransformation = false;
    }

    private void translate(PoseStack matrices, ModelInfo info, float x, float y, float z) {
        if (info.flat) {
            float temp = y;
            y = z;
            z = -temp;
        }

        matrices.translate(x, y, z);
    }

    private void applyTransformation(PoseStack matrices, ItemTransform transform) {
        transform = new ItemTransform(
            transform.rotation(),
            new Vector3f(transform.translation().x(), 0, transform.translation().z()),
            transform.scale()
        );

        transform.apply(false, matrices.last());
    }

    private void offsetInWater(PoseStack matrices, ItemEntity entity) {
        if (entity.isInWater()) {
            matrices.translate(0, 0.333f, 0);
        }
    }

    private ModelInfo getInfo(List<BakedQuad> quads) {
        float minX = Float.MAX_VALUE, maxX = Float.MIN_VALUE;
        float minY = Float.MAX_VALUE, maxY = Float.MIN_VALUE;
        float minZ = Float.MAX_VALUE, maxZ = Float.MIN_VALUE;

        for (BakedQuad quad : quads) {
            for (int i = 0; i < 4; i++) {
                Vector3fc vec = position(quad, i);
                minY = Math.min(minY, vec.y());
                maxY = Math.max(maxY, vec.y());
                minZ = Math.min(minZ, vec.z());
                maxZ = Math.max(maxZ, vec.z());
                minX = Math.min(minX, vec.x());
                maxX = Math.max(maxX, vec.x());
            }
        }

        if (minX == Float.MAX_VALUE) minX = 0;
        if (minY == Float.MAX_VALUE) minY = 0;
        if (minZ == Float.MAX_VALUE) minZ = 0;

        if (maxX == Float.MIN_VALUE) maxX = 1;
        if (maxY == Float.MIN_VALUE) maxY = 1;
        if (maxZ == Float.MIN_VALUE) maxZ = 1;

        float x = maxX - minX;
        float y = maxY - minY;
        float z = maxZ - minZ;

        boolean flat = (x > PIXEL_SIZE && y > PIXEL_SIZE && z <= PIXEL_SIZE);

        return new ModelInfo(flat, 0.5f - minY, -maxZ);
    }

    // Void: 1.21.10 quads store packed vertex data (block format: 8 ints per vertex, position first)
    private static Vector3fc position(BakedQuad quad, int i) {
        //? if >=1.21.11 {
        return quad.position(i);
        //?} else {
        /*int[] vertices = quad.vertices();
        int offset = i * 8;
        return new Vector3f(Float.intBitsToFloat(vertices[offset]), Float.intBitsToFloat(vertices[offset + 1]), Float.intBitsToFloat(vertices[offset + 2]));
        *///?}
    }

    record ModelInfo(boolean flat, float offsetY, float offsetZ) {
    }
}
