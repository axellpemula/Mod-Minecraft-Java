/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/renderer/MeshBuilder.java
 * Rewritten: keeps Meteor's indexed builder API (vec3/color/next, line, quad) but stores the
 * geometry on the heap and emits it through SubmitNodeCollector#submitCustomGeometry instead of
 * uploading it to a renderpearl GPU buffer.
 */

package com.axell.voidclient.client.meteor.renderer;

import com.axell.voidclient.client.meteor.utils.render.color.Color;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;

import java.util.Arrays;

public class MeshBuilder {
    // per vertex: x, y, z (camera relative) + packed ARGB
    private float[] positions = new float[3 * 256];
    private int[] colors = new int[256];
    private int vertexCount;

    private int[] indices = new int[1024];
    private int indexCount;

    private double cameraX, cameraY, cameraZ;

    // vertex being built (vec3(...).color(...).next())
    private float px, py, pz;
    private int pColor;

    public void begin(double cameraX, double cameraY, double cameraZ) {
        this.cameraX = cameraX;
        this.cameraY = cameraY;
        this.cameraZ = cameraZ;
        vertexCount = 0;
        indexCount = 0;
    }

    public boolean isEmpty() {
        return indexCount == 0;
    }

    public MeshBuilder vec3(double x, double y, double z) {
        px = (float) (x - cameraX);
        py = (float) (y - cameraY);
        pz = (float) (z - cameraZ);
        return this;
    }

    public MeshBuilder color(Color c) {
        pColor = (c.a & 0xFF) << 24 | (c.r & 0xFF) << 16 | (c.g & 0xFF) << 8 | (c.b & 0xFF);
        return this;
    }

    public int next() {
        if (vertexCount == colors.length) {
            colors = Arrays.copyOf(colors, colors.length * 2);
            positions = Arrays.copyOf(positions, positions.length * 2);
        }
        int i = vertexCount * 3;
        positions[i] = px;
        positions[i + 1] = py;
        positions[i + 2] = pz;
        colors[vertexCount] = pColor;
        return vertexCount++;
    }

    public void line(int i1, int i2) {
        index(i1);
        index(i2);
    }

    public void quad(int i1, int i2, int i3, int i4) {
        index(i1);
        index(i2);
        index(i3);
        index(i4);
    }

    private void index(int i) {
        if (indexCount == indices.length) indices = Arrays.copyOf(indices, indices.length * 2);
        indices[indexCount++] = i;
    }

    // Meteor pre-sizes its native buffers; the heap arrays above grow on demand.
    public void ensureCapacity(int vertices, int indices) {
    }

    public void ensureLineCapacity() {
    }

    public void ensureQuadCapacity() {
    }

    // Output

    public void submitLines(PoseStack matrices, SubmitNodeCollector queue, float lineWidth) {
        if (indexCount < 2) return;
        // copies: the submit queue renders after this frame's event has finished and the builder may be reused
        float[] pos = Arrays.copyOf(positions, vertexCount * 3);
        int[] col = Arrays.copyOf(colors, vertexCount);
        int[] idx = Arrays.copyOf(indices, indexCount);

        queue.submitCustomGeometry(matrices, RenderTypes.lines(), (pose, vc) -> {
            for (int k = 0; k + 1 < idx.length; k += 2) {
                int a = idx[k] * 3, b = idx[k + 1] * 3;
                float nx = pos[b] - pos[a], ny = pos[b + 1] - pos[a + 1], nz = pos[b + 2] - pos[a + 2];
                float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (len < 1.0e-6f) continue;
                nx /= len;
                ny /= len;
                nz /= len;
                lineVertex(vc, pose, pos[a], pos[a + 1], pos[a + 2], col[idx[k]], nx, ny, nz, lineWidth);
                lineVertex(vc, pose, pos[b], pos[b + 1], pos[b + 2], col[idx[k + 1]], nx, ny, nz, lineWidth);
            }
        });
    }

    private static void lineVertex(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, int color, float nx, float ny, float nz, float width) {
        vc.addVertex(pose, x, y, z).setColor(color).setNormal(pose, nx, ny, nz)
            //? if >=1.21.11 {
            .setLineWidth(width)
            //?}
        ;
    }

    public void submitQuads(PoseStack matrices, SubmitNodeCollector queue) {
        if (indexCount < 4) return;
        float[] pos = Arrays.copyOf(positions, vertexCount * 3);
        int[] col = Arrays.copyOf(colors, vertexCount);
        int[] idx = Arrays.copyOf(indices, indexCount);

        queue.submitCustomGeometry(matrices, RenderTypes.debugQuads(), (pose, vc) -> {
            for (int k = 0; k < idx.length; k++) {
                int v = idx[k] * 3;
                vc.addVertex(pose, pos[v], pos[v + 1], pos[v + 2]).setColor(col[idx[k]]);
            }
        });
    }
}
