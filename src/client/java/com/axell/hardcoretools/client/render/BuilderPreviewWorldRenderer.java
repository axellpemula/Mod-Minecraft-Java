package com.axell.hardcoretools.client.render;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.axell.hardcoretools.HardcoreToolsMod;
import com.axell.hardcoretools.builder.HouseBuilderCatalog;
import com.axell.hardcoretools.builder.HouseBuilderCatalog.StructureEntry;
import com.axell.hardcoretools.client.ClientStateSnapshot;
import com.axell.hardcoretools.client.ReturnByDeathClientController;
import com.axell.hardcoretools.client.gui.CrimsonTheme;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.render.state.WorldRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Renders the 1:1 3D Holographic Ghost Structure Preview and Active Construction
 * Scanline directly in world space, plus a compact Builder Wand HUD pill.
 */
public final class BuilderPreviewWorldRenderer {
	private static final Identifier HOLO_WHITE_TEX =
			Identifier.of(HardcoreToolsMod.MOD_ID, "textures/gui/holo_white.png");
	private static final int FULLBRIGHT = LightmapTextureManager.MAX_LIGHT_COORDINATE;
	private static final int GHOST_BLOCK_LIGHT = LightmapTextureManager.pack(12, 14);

	// Litematica-style semi-transparent ghost block + sky-blue contour wireframe palette
	private static final int HOLOGRAM_BLOCK_LINE_ARGB = 0xBF3CC8FF;
	private static final int HOLOGRAM_BOUNDS_WIRE_ARGB = 0x8A4CE0FF;

	private record Box3D(
			float x0, float y0, float z0,
			float x1, float y1, float z1,
			int cTop, int cBottom, int cNorthSouth, int cEastWest
	) {
	}

	private static String cachedMeshKey = "";
	private static StructureModelMeshBuilder.TexturedMesh cachedTexturedMesh = null;
	private static List<Box3D> cachedFrameBeams = List.of();

	// Zero-allocation 256-bucket back-to-front depth sorter for translucent ghost quads
	private static final int DEPTH_BUCKETS = 256;
	private static final int[] BUCKET_HEAD = new int[DEPTH_BUCKETS];
	private static final int[] BUCKET_TAIL = new int[DEPTH_BUCKETS];
	private static int[] bucketNext = new int[8192];
	private static float[] distScratch = new float[8192];

	private static String cachedScanKey = "";
	private static int cachedScanBaseX, cachedScanBaseY, cachedScanBaseZ;
	private static List<Box3D> cachedScanBoxes = List.of();

	private static String cachedBuildScanKey = "";
	private static List<Box3D> cachedBuildScanBoxes = List.of();

	private static long cachedAvailAtMs = 0L;
	private static boolean cachedAvailPullFlag = false;
	private static Map<Item, Integer> cachedAvailCounts = java.util.Collections.emptyMap();

	private BuilderPreviewWorldRenderer() {
	}

	public static void renderWorldPreview(
			MatrixStack matrices,
			WorldRenderState renderStates,
			OrderedRenderCommandQueue queue
	) {
		try {
			renderWorldPreviewInternal(matrices, renderStates, queue);
		} catch (Throwable t) {
			HardcoreToolsMod.LOGGER.error("Error rendering House Builder 3D preview", t);
		}
	}

	private static void renderWorldPreviewInternal(
			MatrixStack matrices,
			WorldRenderState renderStates,
			OrderedRenderCommandQueue queue
	) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.player == null || client.world == null || renderStates == null) {
			return;
		}
		if (client.options.hudHidden || ReturnByDeathClientController.isActive()) {
			return;
		}
		CameraRenderState camState = renderStates.cameraRenderState;
		if (camState == null || camState.pos == null) {
			return;
		}

		ClientStateSnapshot snap = ClientStateSnapshot.INSTANCE;
		if (!snap.builderScanActive && !snap.builderBuildingActive && !snap.builderPreviewActive) {
			return;
		}
		String worldDim = client.world.getRegistryKey().getValue().toString();
		Vec3d camPos = camState.pos;
		float pulse = 0.86F + 0.14F * MathHelper.sin((System.currentTimeMillis() % 4000L) / 4000.0F * MathHelper.TAU);

		// 0. Blueprint Scanner 3D Selection Box (Cyan Pos1 / Violet Pos2 / Gold Entrance)
		if (snap.builderScanActive && worldDim.equals(snap.builderScanDim)) {
			renderScannerSelectionBox(matrices, queue, camPos, snap, pulse);
		}

		// 1. Active animated construction scanline box
		if (snap.builderBuildingActive && worldDim.equals(snap.builderBuildingDim)) {
			StructureEntry buildEntry = HouseBuilderCatalog.getById(snap.builderBuildingStructureId);
			if (buildEntry != null) {
				BlockPos origin = new BlockPos(snap.builderBuildingX, snap.builderBuildingY, snap.builderBuildingZ);
				if (origin.getSquaredDistance(camPos.x, camPos.y, camPos.z) <= 180.0D * 180.0D) {
					renderActiveBuildScanline(matrices, queue, camPos, buildEntry, origin,
							snap.builderBuildingRot, snap.builderBuildingLayer, pulse);
				}
			}
			return;
		}

		// 2. Pre-build 3D Ghost Structure Preview
		if (!snap.builderPreviewActive || !worldDim.equals(snap.builderPreviewDim)) {
			return;
		}
		StructureEntry entry = HouseBuilderCatalog.getById(snap.builderStructureId);
		if (entry == null) {
			return;
		}

		BlockPos origin = new BlockPos(snap.builderPreviewX, snap.builderPreviewY, snap.builderPreviewZ);
		if (origin.getSquaredDistance(camPos.x, camPos.y, camPos.z) > 168.0D * 168.0D) {
			return;
		}

		int rot = HouseBuilderCatalog.normalizeRotation(snap.builderPreviewRot);
		ensureCachedMesh(client, entry, rot);

		StructureModelMeshBuilder.TexturedMesh mesh = cachedTexturedMesh;
		if (mesh == null) {
			return;
		}

		BlockPos minWorld = HouseBuilderCatalog.computeWorldMinCorner(entry, origin, rot);
		float tx = (float) (minWorld.getX() - camPos.x);
		float ty = (float) (minWorld.getY() - camPos.y);
		float tz = (float) (minWorld.getZ() - camPos.z);

		float camLocalX = (float) (camPos.x - minWorld.getX());
		float camLocalY = (float) (camPos.y - minWorld.getY());
		float camLocalZ = (float) (camPos.z - minWorld.getZ());

		List<Box3D> frameCopy = cachedFrameBeams;
		RenderLayer ghostLayer = RenderLayers.entityTranslucent(mesh.atlasId());
		RenderLayer wireLayer = RenderLayers.entityTranslucent(HOLO_WHITE_TEX);

		matrices.push();
		matrices.translate(tx, ty, tz);
		if (mesh.quadCount() > 0) {
			queue.getBatchingQueue(2).submitCustom(matrices, ghostLayer, (matEntry, vc) ->
					emitSortedGhostMesh(matEntry, vc, mesh, camLocalX, camLocalY, camLocalZ));
		}
		if (frameCopy.isEmpty() && mesh.contourCount() == 0) {
			matrices.pop();
			return;
		}
		queue.getBatchingQueue(3).submitCustom(matrices, wireLayer, (matEntry, vc) -> {
			// Crisp translucent sky-blue Litematica state-contour lines framing every silhouette/material edge!
			emitContourBeams(matEntry, vc, mesh, HOLOGRAM_BLOCK_LINE_ARGB, GHOST_BLOCK_LIGHT);
			for (Box3D f : frameCopy) {
				emitShadedBoxLit(matEntry, vc, f, 1.0F, GHOST_BLOCK_LIGHT);
			}
		});
		matrices.pop();
	}

	private static void emitContourBeams(
			MatrixStack.Entry entry,
			VertexConsumer vc,
			StructureModelMeshBuilder.TexturedMesh mesh,
			int argb,
			int light
	) {
		float[] beams = mesh.contourBeams();
		int count = mesh.contourCount();
		for (int i = 0; i < count; i++) {
			int o = i * 6;
			float x0 = beams[o], y0 = beams[o + 1], z0 = beams[o + 2];
			float x1 = beams[o + 3], y1 = beams[o + 4], z1 = beams[o + 5];
			emitShadedBoxLit(entry, vc,
					makeFlatColoredBox(x0, y0, z0, x1, y1, z1, argb),
					1.0F, light);
		}
	}

	private static void renderScannerSelectionBox(
			MatrixStack matrices,
			OrderedRenderCommandQueue queue,
			Vec3d camPos,
			ClientStateSnapshot snap,
			float pulse
	) {
		if (!snap.builderScanHasPos1 && !snap.builderScanHasPos2 && !snap.builderScanHasEntrance) {
			return;
		}
		String key = (snap.builderScanHasPos1 ? (snap.builderScanX1 + "," + snap.builderScanY1 + "," + snap.builderScanZ1) : "-")
				+ "|" + (snap.builderScanHasPos2 ? (snap.builderScanX2 + "," + snap.builderScanY2 + "," + snap.builderScanZ2) : "-")
				+ "|" + (snap.builderScanHasEntrance ? (snap.builderScanEx + "," + snap.builderScanEy + "," + snap.builderScanEz) : "-");

		if (!key.equals(cachedScanKey)) {
			List<Box3D> boxes = new ArrayList<>();
			int baseX, baseY, baseZ;

			if (snap.builderScanHasPos1 && snap.builderScanHasPos2) {
				baseX = Math.min(snap.builderScanX1, snap.builderScanX2);
				baseY = Math.min(snap.builderScanY1, snap.builderScanY2);
				baseZ = Math.min(snap.builderScanZ1, snap.builderScanZ2);
				int sx = Math.abs(snap.builderScanX2 - snap.builderScanX1) + 1;
				int sy = Math.abs(snap.builderScanY2 - snap.builderScanY1) + 1;
				int sz = Math.abs(snap.builderScanZ2 - snap.builderScanZ1) + 1;
				boxes.addAll(buildWireframeBeams(sx, sy, sz, 0, 0xCC2AE4FF));
			} else if (snap.builderScanHasPos1) {
				baseX = snap.builderScanX1;
				baseY = snap.builderScanY1;
				baseZ = snap.builderScanZ1;
			} else if (snap.builderScanHasPos2) {
				baseX = snap.builderScanX2;
				baseY = snap.builderScanY2;
				baseZ = snap.builderScanZ2;
			} else {
				baseX = snap.builderScanEx;
				baseY = snap.builderScanEy;
				baseZ = snap.builderScanEz;
			}

			if (snap.builderScanHasPos1) {
				float x = snap.builderScanX1 - baseX;
				float y = snap.builderScanY1 - baseY;
				float z = snap.builderScanZ1 - baseZ;
				boxes.add(makeFlatColoredBox(x - 0.04F, y - 0.04F, z - 0.04F, x + 1.04F, y + 1.04F, z + 1.04F, 0x662AE4FF));
			}
			if (snap.builderScanHasPos2) {
				float x = snap.builderScanX2 - baseX;
				float y = snap.builderScanY2 - baseY;
				float z = snap.builderScanZ2 - baseZ;
				boxes.add(makeFlatColoredBox(x - 0.04F, y - 0.04F, z - 0.04F, x + 1.04F, y + 1.04F, z + 1.04F, 0x66C068FF));
			}
			if (snap.builderScanHasEntrance) {
				float x = snap.builderScanEx - baseX;
				float y = snap.builderScanEy - baseY;
				float z = snap.builderScanEz - baseZ;
				boxes.add(makeFlatColoredBox(x + 0.05F, y + 0.02F, z + 0.05F, x + 0.95F, y + 0.35F, z + 0.95F, 0xAAFFCC40));
			}

			cachedScanBaseX = baseX;
			cachedScanBaseY = baseY;
			cachedScanBaseZ = baseZ;
			cachedScanBoxes = boxes;
			cachedScanKey = key;
		}

		if (Math.hypot(cachedScanBaseX - camPos.x, cachedScanBaseZ - camPos.z) > 192.0D) {
			return;
		}

		List<Box3D> boxes = cachedScanBoxes;
		float tx = (float) (cachedScanBaseX - camPos.x);
		float ty = (float) (cachedScanBaseY - camPos.y);
		float tz = (float) (cachedScanBaseZ - camPos.z);

		RenderLayer layer = RenderLayers.entityTranslucentEmissive(HOLO_WHITE_TEX);
		matrices.push();
		matrices.translate(tx, ty, tz);
		queue.getBatchingQueue(2).submitCustom(matrices, layer, (matEntry, vc) -> {
			for (Box3D b : boxes) {
				emitShadedBox(matEntry, vc, b, pulse);
			}
		});
		matrices.pop();
	}

	private static void renderActiveBuildScanline(
			MatrixStack matrices,
			OrderedRenderCommandQueue queue,
			Vec3d camPos,
			StructureEntry entry,
			BlockPos origin,
			int rot,
			int activeLayer,
			float pulse
	) {
		BlockPos minWorld = HouseBuilderCatalog.computeWorldMinCorner(entry, origin, rot);
		String key = entry.id + "@" + rot + "@" + activeLayer;
		if (!key.equals(cachedBuildScanKey)) {
			int rx = HouseBuilderCatalog.rotatedSizeX(entry, rot);
			int ry = entry.sizeY;
			int rz = HouseBuilderCatalog.rotatedSizeZ(entry, rot);

			List<Box3D> scanBoxes = buildWireframeBeams(rx, ry, rz, entry.markerY, 0xCC23D17B);
			float scanY = MathHelper.clamp(activeLayer + 0.5F, 0.2F, ry);
			// Glowing horizontal construction laser plane + perimeter laser rim
			scanBoxes.add(makeFlatColoredBox(0.0F, scanY - 0.04F, 0.0F, rx, scanY + 0.04F, rz, 0x3623D17B));
			scanBoxes.add(makeFlatColoredBox(-0.04F, scanY - 0.08F, -0.04F, rx + 0.04F, scanY + 0.08F, 0.06F, 0xDD58F5A6));
			scanBoxes.add(makeFlatColoredBox(-0.04F, scanY - 0.08F, rz - 0.06F, rx + 0.04F, scanY + 0.08F, rz + 0.04F, 0xDD58F5A6));
			scanBoxes.add(makeFlatColoredBox(-0.04F, scanY - 0.08F, 0.0F, 0.06F, scanY + 0.08F, rz, 0xDD58F5A6));
			scanBoxes.add(makeFlatColoredBox(rx - 0.06F, scanY - 0.08F, 0.0F, rx + 0.04F, scanY + 0.08F, rz, 0xDD58F5A6));
			cachedBuildScanBoxes = scanBoxes;
			cachedBuildScanKey = key;
		}

		List<Box3D> scanBoxes = cachedBuildScanBoxes;
		float tx = (float) (minWorld.getX() - camPos.x);
		float ty = (float) (minWorld.getY() - camPos.y);
		float tz = (float) (minWorld.getZ() - camPos.z);

		RenderLayer layer = RenderLayers.entityTranslucentEmissive(HOLO_WHITE_TEX);
		matrices.push();
		matrices.translate(tx, ty, tz);
		queue.getBatchingQueue(2).submitCustom(matrices, layer, (matEntry, vc) -> {
			for (Box3D b : scanBoxes) {
				emitShadedBox(matEntry, vc, b, pulse);
			}
		});
		matrices.pop();
	}

	private static void ensureCachedMesh(MinecraftClient client, StructureEntry entry, int rot) {
		String key = entry.id + "@" + rot;
		if (key.equals(cachedMeshKey)) {
			return;
		}

		int sy = entry.sizeY;
		int rx = Math.max(1, HouseBuilderCatalog.rotatedSizeX(entry, rot));
		int rz = Math.max(1, HouseBuilderCatalog.rotatedSizeZ(entry, rot));

		// Compile semi-transparent real-textured ghost blocks + sky-blue contour wireframes!
		cachedTexturedMesh = StructureModelMeshBuilder.compile(client, entry, rot, false);

		List<Box3D> frame = buildWireframeBeams(rx, sy, rz, entry.markerY, HOLOGRAM_BOUNDS_WIRE_ARGB);

		// Add Glowing Golden Entrance Marker & Directional Arrow at rotated marker!
		int sx = entry.sizeX;
		int sz = entry.sizeZ;
		int rmx = HouseBuilderCatalog.rotateLocalX(entry.markerX, entry.markerZ, rot, sx, sz);
		int rmz = HouseBuilderCatalog.rotateLocalZ(entry.markerX, entry.markerZ, rot, sx, sz);
		float my = entry.markerY + 0.04F;
		frame.add(makeFlatColoredBox(rmx + 0.1F, my, rmz + 0.1F, rmx + 0.9F, my + 0.10F, rmz + 0.9F, 0xEEFFD24A));
		// Vertical beacon needle on entrance marker
		frame.add(makeFlatColoredBox(rmx + 0.44F, my, rmz + 0.44F, rmx + 0.56F, my + 2.4F, rmz + 0.56F, 0xAAFFD24A));
		// Inward arrow pointing into structure interior from marker
		float dirX = switch (rot) { case 90 -> -1.0F; case 270 -> 1.0F; default -> 0.0F; };
		float dirZ = switch (rot) { case 0 -> -1.0F; case 180 -> 1.0F; default -> 0.0F; };
		float ax0 = Math.min(rmx + 0.5F, rmx + 0.5F + dirX * 1.6F) - 0.10F;
		float ax1 = Math.max(rmx + 0.5F, rmx + 0.5F + dirX * 1.6F) + 0.10F;
		float az0 = Math.min(rmz + 0.5F, rmz + 0.5F + dirZ * 1.6F) - 0.10F;
		float az1 = Math.max(rmz + 0.5F, rmz + 0.5F + dirZ * 1.6F) + 0.10F;
		frame.add(makeFlatColoredBox(ax0, my + 0.02F, az0, ax1, my + 0.12F, az1, 0xEEFFE875));

		cachedFrameBeams = frame;
		cachedMeshKey = key;
	}

	/**
	 * Emits all Litematica-style translucent ghost-block quads sorted back-to-front
	 * (relative to the camera) into a single entity-translucent batch.
	 */
	private static void emitSortedGhostMesh(
			MatrixStack.Entry entry,
			VertexConsumer vc,
			StructureModelMeshBuilder.TexturedMesh mesh,
			float camX, float camY, float camZ
	) {
		int n = mesh.quadCount();
		float[] xyz = mesh.xyz();
		float[] norms = mesh.normals();
		int[] colors = mesh.ghostColors();
		float[] dist = distScratch;
		if (dist.length < n) {
			dist = new float[n];
			distScratch = dist;
		}

		if (bucketNext.length < n) {
			bucketNext = new int[Math.max(bucketNext.length * 2, n + 16)];
		}

		// Pass 1: quad-center → camera distances (center = midpoint of diagonal v0..v2)
		float maxD = 0.0F;
		for (int q = 0; q < n; q++) {
			int cx = q * 12;
			float dx = (xyz[cx] + xyz[cx + 6]) * 0.5F - camX;
			float dy = (xyz[cx + 1] + xyz[cx + 7]) * 0.5F - camY;
			float dz = (xyz[cx + 2] + xyz[cx + 8]) * 0.5F - camZ;
			float d = MathHelper.sqrt(dx * dx + dy * dy + dz * dz);
			dist[q] = d;
			if (d > maxD) maxD = d;
		}
		float bucketScale = maxD > 1.0E-4F ? (DEPTH_BUCKETS - 1) / maxD : 0.0F;

		// Pass 2: populate per-bucket linked lists.
		// BOTH head and tail must be reset every frame — a stale/zero tail made every bucket
		// look "non-empty", so no head was ever assigned and zero ghost quads were emitted.
		java.util.Arrays.fill(BUCKET_HEAD, -1);
		java.util.Arrays.fill(BUCKET_TAIL, -1);
		for (int q = 0; q < n; q++) {
			int bucket = (int) (dist[q] * bucketScale);
			if (bucket < 0) bucket = 0;
			if (bucket >= DEPTH_BUCKETS) bucket = DEPTH_BUCKETS - 1;
			int prevTail = BUCKET_TAIL[bucket];
			if (prevTail < 0) {
				BUCKET_HEAD[bucket] = q;
			} else {
				bucketNext[prevTail] = q;
			}
			bucketNext[q] = -1;
			BUCKET_TAIL[bucket] = q;
		}

		// Emit far-to-near
		float[] uvs = mesh.uv();
		for (int bucket = DEPTH_BUCKETS - 1; bucket >= 0; bucket--) {
			int q = BUCKET_HEAD[bucket];
			while (q >= 0) {
				int xyzBase = q * 12;
				int uvBase = q * 8;
				int color = colors[q];
				float nx = norms[q * 3];
				float ny = norms[q * 3 + 1];
				float nz = norms[q * 3 + 2];

				vc.vertex(entry, xyz[xyzBase], xyz[xyzBase + 1], xyz[xyzBase + 2]).color(color)
						.texture(uvs[uvBase], uvs[uvBase + 1])
						.overlay(OverlayTexture.DEFAULT_UV)
						.light(GHOST_BLOCK_LIGHT)
						.normal(entry, nx, ny, nz);
				vc.vertex(entry, xyz[xyzBase + 3], xyz[xyzBase + 4], xyz[xyzBase + 5]).color(color)
						.texture(uvs[uvBase + 2], uvs[uvBase + 3])
						.overlay(OverlayTexture.DEFAULT_UV)
						.light(GHOST_BLOCK_LIGHT)
						.normal(entry, nx, ny, nz);
				vc.vertex(entry, xyz[xyzBase + 6], xyz[xyzBase + 7], xyz[xyzBase + 8]).color(color)
						.texture(uvs[uvBase + 4], uvs[uvBase + 5])
						.overlay(OverlayTexture.DEFAULT_UV)
						.light(GHOST_BLOCK_LIGHT)
						.normal(entry, nx, ny, nz);
				vc.vertex(entry, xyz[xyzBase + 9], xyz[xyzBase + 10], xyz[xyzBase + 11]).color(color)
						.texture(uvs[uvBase + 6], uvs[uvBase + 7])
						.overlay(OverlayTexture.DEFAULT_UV)
						.light(GHOST_BLOCK_LIGHT)
						.normal(entry, nx, ny, nz);

				q = bucketNext[q];
			}
		}
	}

	private static void emitShadedBoxLit(
			MatrixStack.Entry entry,
			VertexConsumer vc,
			Box3D b,
			float alphaMult,
			int light
	) {
		int cTop = alphaMult == 1.0F ? b.cTop : scaleAlpha(b.cTop, alphaMult);
		int cBot = alphaMult == 1.0F ? b.cBottom : scaleAlpha(b.cBottom, alphaMult);
		int cNS = alphaMult == 1.0F ? b.cNorthSouth : scaleAlpha(b.cNorthSouth, alphaMult);
		int cEW = alphaMult == 1.0F ? b.cEastWest : scaleAlpha(b.cEastWest, alphaMult);

		// Top (+Y)
		vtxLit(entry, vc, b.x0, b.y1, b.z0, cTop, 0, 1, 0, light);
		vtxLit(entry, vc, b.x0, b.y1, b.z1, cTop, 0, 1, 0, light);
		vtxLit(entry, vc, b.x1, b.y1, b.z1, cTop, 0, 1, 0, light);
		vtxLit(entry, vc, b.x1, b.y1, b.z0, cTop, 0, 1, 0, light);

		// Bottom (-Y)
		vtxLit(entry, vc, b.x0, b.y0, b.z1, cBot, 0, -1, 0, light);
		vtxLit(entry, vc, b.x0, b.y0, b.z0, cBot, 0, -1, 0, light);
		vtxLit(entry, vc, b.x1, b.y0, b.z0, cBot, 0, -1, 0, light);
		vtxLit(entry, vc, b.x1, b.y0, b.z1, cBot, 0, -1, 0, light);

		// South (+Z)
		vtxLit(entry, vc, b.x0, b.y1, b.z1, cNS, 0, 0, 1, light);
		vtxLit(entry, vc, b.x0, b.y0, b.z1, cNS, 0, 0, 1, light);
		vtxLit(entry, vc, b.x1, b.y0, b.z1, cNS, 0, 0, 1, light);
		vtxLit(entry, vc, b.x1, b.y1, b.z1, cNS, 0, 0, 1, light);

		// North (-Z)
		vtxLit(entry, vc, b.x1, b.y1, b.z0, cNS, 0, 0, -1, light);
		vtxLit(entry, vc, b.x1, b.y0, b.z0, cNS, 0, 0, -1, light);
		vtxLit(entry, vc, b.x0, b.y0, b.z0, cNS, 0, 0, -1, light);
		vtxLit(entry, vc, b.x0, b.y1, b.z0, cNS, 0, 0, -1, light);

		// East (+X)
		vtxLit(entry, vc, b.x1, b.y1, b.z1, cEW, 1, 0, 0, light);
		vtxLit(entry, vc, b.x1, b.y0, b.z1, cEW, 1, 0, 0, light);
		vtxLit(entry, vc, b.x1, b.y0, b.z0, cEW, 1, 0, 0, light);
		vtxLit(entry, vc, b.x1, b.y1, b.z0, cEW, 1, 0, 0, light);

		// West (-X)
		vtxLit(entry, vc, b.x0, b.y1, b.z0, cEW, -1, 0, 0, light);
		vtxLit(entry, vc, b.x0, b.y0, b.z0, cEW, -1, 0, 0, light);
		vtxLit(entry, vc, b.x0, b.y0, b.z1, cEW, -1, 0, 0, light);
		vtxLit(entry, vc, b.x0, b.y1, b.z1, cEW, -1, 0, 0, light);
	}

	private static void vtxLit(
			MatrixStack.Entry entry,
			VertexConsumer vc,
			float x, float y, float z,
			int argb,
			float nx, float ny, float nz,
			int light
	) {
		vc.vertex(entry, x, y, z)
				.color(argb)
				.texture(0.5F, 0.5F)
				.overlay(OverlayTexture.DEFAULT_UV)
				.light(light)
				.normal(entry, nx, ny, nz);
	}

	private static List<Box3D> buildWireframeBeams(int rx, int ry, int rz, int groundLocalY, int edgeColor) {
		List<Box3D> out = new ArrayList<>(20);
		float t = 0.055F;
		// Bottom 4 edges
		out.add(makeFlatColoredBox(0, 0, 0, rx, t, t, edgeColor));
		out.add(makeFlatColoredBox(0, 0, rz - t, rx, t, rz, edgeColor));
		out.add(makeFlatColoredBox(0, 0, 0, t, t, rz, edgeColor));
		out.add(makeFlatColoredBox(rx - t, 0, 0, rx, t, rz, edgeColor));
		// Top 4 edges
		out.add(makeFlatColoredBox(0, ry - t, 0, rx, ry, t, edgeColor));
		out.add(makeFlatColoredBox(0, ry - t, rz - t, rx, ry, rz, edgeColor));
		out.add(makeFlatColoredBox(0, ry - t, 0, t, ry, rz, edgeColor));
		out.add(makeFlatColoredBox(rx - t, 0 + ry - t, 0, rx, ry, rz, edgeColor));
		// 4 Vertical corner pillars
		out.add(makeFlatColoredBox(0, 0, 0, t, ry, t, edgeColor));
		out.add(makeFlatColoredBox(rx - t, 0, 0, rx, ry, t, edgeColor));
		out.add(makeFlatColoredBox(0, 0, rz - t, t, ry, rz, edgeColor));
		out.add(makeFlatColoredBox(rx - t, 0, rz - t, rx, ry, rz, edgeColor));
		// Ground-level perimeter ring (where porch/grass sits!)
		if (groundLocalY > 0 && groundLocalY < ry) {
			float gy = groundLocalY + 0.02F;
			int groundCol = 0xAAFFD24A;
			out.add(makeFlatColoredBox(-0.02F, gy, -0.02F, rx + 0.02F, gy + 0.045F, 0.03F, groundCol));
			out.add(makeFlatColoredBox(-0.02F, gy, rz - 0.03F, rx + 0.02F, gy + 0.045F, rz + 0.02F, groundCol));
			out.add(makeFlatColoredBox(-0.02F, gy, 0, 0.03F, gy + 0.045F, rz, groundCol));
			out.add(makeFlatColoredBox(rx - 0.03F, gy, 0, rx + 0.02F, gy + 0.045F, rz, groundCol));
		}
		return out;
	}

	private static Box3D makeFlatColoredBox(float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
		return new Box3D(x0, y0, z0, x1, y1, z1, argb, argb, argb, argb);
	}

	private static int scaleAlpha(int argb, float mult) {
		int a = MathHelper.clamp(Math.round(((argb >>> 24) & 0xFF) * mult), 0, 255);
		return (argb & 0x00FFFFFF) | (a << 24);
	}

	private static void emitShadedBox(MatrixStack.Entry entry, VertexConsumer vc, Box3D b, float alphaMult) {
		int cTop = alphaMult == 1.0F ? b.cTop : scaleAlpha(b.cTop, alphaMult);
		int cBot = alphaMult == 1.0F ? b.cBottom : scaleAlpha(b.cBottom, alphaMult);
		int cNS = alphaMult == 1.0F ? b.cNorthSouth : scaleAlpha(b.cNorthSouth, alphaMult);
		int cEW = alphaMult == 1.0F ? b.cEastWest : scaleAlpha(b.cEastWest, alphaMult);

		// Top (+Y)
		vtx(entry, vc, b.x0, b.y1, b.z0, cTop, 0, 1, 0);
		vtx(entry, vc, b.x0, b.y1, b.z1, cTop, 0, 1, 0);
		vtx(entry, vc, b.x1, b.y1, b.z1, cTop, 0, 1, 0);
		vtx(entry, vc, b.x1, b.y1, b.z0, cTop, 0, 1, 0);

		// Bottom (-Y)
		vtx(entry, vc, b.x0, b.y0, b.z1, cBot, 0, -1, 0);
		vtx(entry, vc, b.x0, b.y0, b.z0, cBot, 0, -1, 0);
		vtx(entry, vc, b.x1, b.y0, b.z0, cBot, 0, -1, 0);
		vtx(entry, vc, b.x1, b.y0, b.z1, cBot, 0, -1, 0);

		// South (+Z)
		vtx(entry, vc, b.x0, b.y1, b.z1, cNS, 0, 0, 1);
		vtx(entry, vc, b.x0, b.y0, b.z1, cNS, 0, 0, 1);
		vtx(entry, vc, b.x1, b.y0, b.z1, cNS, 0, 0, 1);
		vtx(entry, vc, b.x1, b.y1, b.z1, cNS, 0, 0, 1);

		// North (-Z)
		vtx(entry, vc, b.x1, b.y1, b.z0, cNS, 0, 0, -1);
		vtx(entry, vc, b.x1, b.y0, b.z0, cNS, 0, 0, -1);
		vtx(entry, vc, b.x0, b.y0, b.z0, cNS, 0, 0, -1);
		vtx(entry, vc, b.x0, b.y1, b.z0, cNS, 0, 0, -1);

		// East (+X)
		vtx(entry, vc, b.x1, b.y1, b.z1, cEW, 1, 0, 0);
		vtx(entry, vc, b.x1, b.y0, b.z1, cEW, 1, 0, 0);
		vtx(entry, vc, b.x1, b.y0, b.z0, cEW, 1, 0, 0);
		vtx(entry, vc, b.x1, b.y1, b.z0, cEW, 1, 0, 0);

		// West (-X)
		vtx(entry, vc, b.x0, b.y1, b.z0, cEW, -1, 0, 0);
		vtx(entry, vc, b.x0, b.y0, b.z0, cEW, -1, 0, 0);
		vtx(entry, vc, b.x0, b.y0, b.z1, cEW, -1, 0, 0);
		vtx(entry, vc, b.x0, b.y1, b.z1, cEW, -1, 0, 0);
	}

	private static void vtx(
			MatrixStack.Entry entry,
			VertexConsumer vc,
			float x, float y, float z,
			int argb,
			float nx, float ny, float nz
	) {
		vc.vertex(entry, x, y, z)
				.color(argb)
				.texture(0.5F, 0.5F)
				.overlay(OverlayTexture.DEFAULT_UV)
				.light(FULLBRIGHT)
				.normal(entry, nx, ny, nz);
	}

	// ==================== IN-GAME HUD OVERLAY PILL ====================

	public static void renderHud(DrawContext ctx) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.player == null || mc.options.hudHidden || ReturnByDeathClientController.isActive()) {
			return;
		}
		if (mc.currentScreen != null) {
			return;
		}

		ClientStateSnapshot snap = ClientStateSnapshot.INSTANCE;
		if (!snap.builderBuildingActive) {
			return;
		}

		TextRenderer tr = mc.textRenderer;
		int sw = ctx.getScaledWindowWidth();
		StructureEntry entry = HouseBuilderCatalog.getById(snap.builderBuildingStructureId);
		String name = entry != null ? entry.nameEn : snap.builderBuildingStructureId;
		int cur = Math.min(snap.builderBuildingLayer + 1, snap.builderBuildingTotalLayers);
		int tot = Math.max(1, snap.builderBuildingTotalLayers);
		float ratio = MathHelper.clamp(cur / (float) tot, 0.0F, 1.0F);
		String label = "✦ Building " + name + " · Layer " + cur + " of " + tot + " (" + Math.round(ratio * 100.0F) + "%)";

		int boxW = Math.min(sw - 20, Math.max(180, tr.getWidth(label) + 20));
		int boxX = (sw - boxW) / 2;
		int boxY = 8;
		CrimsonTheme.drawRoundedRect(ctx, boxX, boxY, boxW, 24, 5.5F, 0xDC08131A);
		CrimsonTheme.drawRoundedOutline(ctx, boxX, boxY, boxW, 24, 5.5F, 0.6F, 0xCC23D17B);
		ctx.drawTextWithShadow(tr, label, boxX + (boxW - tr.getWidth(label)) / 2, boxY + 4, 0xFFE8FFF4);

		int barW = boxW - 16;
		CrimsonTheme.drawRoundedRect(ctx, boxX + 8, boxY + 16, barW, 4.0F, 2.0F, 0xAA10242E);
		if (ratio > 0.01F) {
			CrimsonTheme.drawRoundedGradient(ctx, boxX + 8, boxY + 16, Math.max(4.0F, barW * ratio), 4.0F, 2.0F,
					0xFF23D17B, 0xFF64FFBE);
		}
	}

	public static int countItemInInventory(PlayerInventory inv, Item target) {
		int count = 0;
		for (int i = 0; i <= PlayerInventory.OFF_HAND_SLOT; i++) {
			if (i >= 36 && i < PlayerInventory.OFF_HAND_SLOT) continue;
			ItemStack s = inv.getStack(i);
			if (!s.isEmpty() && s.isOf(target)) {
				count += s.getCount();
			}
		}
		return count;
	}

	private static Map<Item, Integer> getThrottledClientAvailCounts(PlayerInventory inv) {
		boolean pull = ClientStateSnapshot.INSTANCE.builderPullContainers;
		long now = System.currentTimeMillis();
		if (now - cachedAvailAtMs < 250L && pull == cachedAvailPullFlag && !cachedAvailCounts.isEmpty()) {
			return cachedAvailCounts;
		}
		Map<Item, Integer> tally = new java.util.HashMap<>(64);
		if (inv != null) {
			for (int i = 0; i <= PlayerInventory.OFF_HAND_SLOT; i++) {
				if (i >= 36 && i < PlayerInventory.OFF_HAND_SLOT) continue;
				ItemStack s = inv.getStack(i);
				if (!s.isEmpty() && !s.contains(net.minecraft.component.DataComponentTypes.CUSTOM_NAME)) {
					tally.merge(s.getItem(), s.getCount(), Integer::sum);
				}
			}
		}
		if (pull) {
			List<ItemStack> localBp = ClientStateSnapshot.INSTANCE.backpackItems;
			for (int i = 0, n = localBp.size(); i < n; i++) {
				ItemStack s = localBp.get(i);
				if (s != null && !s.isEmpty() && !s.contains(net.minecraft.component.DataComponentTypes.CUSTOM_NAME)) {
					tally.merge(s.getItem(), s.getCount(), Integer::sum);
				}
			}
		}
		cachedAvailCounts = tally;
		cachedAvailPullFlag = pull;
		cachedAvailAtMs = now;
		return tally;
	}

	public static int countItemAvailableClient(PlayerInventory inv, Item target) {
		if (target == null) return 0;
		return getThrottledClientAvailCounts(inv).getOrDefault(target, 0);
	}

	public static int computeBagPercent(PlayerInventory inv, StructureEntry entry) {
		Map<Item, Integer> req = entry.getRequiredMaterials();
		if (req.isEmpty()) return 100;
		Map<Item, Integer> avail = getThrottledClientAvailCounts(inv);
		long haveCapped = 0L;
		long totalNeed = 0L;
		for (Map.Entry<Item, Integer> e : req.entrySet()) {
			int need = e.getValue();
			totalNeed += need;
			haveCapped += Math.min(need, avail.getOrDefault(e.getKey(), 0));
		}
		if (totalNeed <= 0L) return 100;
		return (int) Math.min(100L, (haveCapped * 100L) / totalNeed);
	}
}
