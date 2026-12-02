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
import net.minecraft.client.render.command.RenderCommandQueue;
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
	private static final int MAX_PREVIEW_CUBOIDS = 1200;

	// Litematica-style uniform translucent light-blue hologram palette
	private static final int HOLOGRAM_LIGHT_BLUE_RGB = 0xFF42C6FF;
	private static final int HOLOGRAM_FACE_ALPHA = 84;
	private static final int HOLOGRAM_BOUNDS_WIRE_ARGB = 0xCC5CE1FF;

	private record Box3D(
			float x0, float y0, float z0,
			float x1, float y1, float z1,
			int cTop, int cBottom, int cNorthSouth, int cEastWest
	) {
	}

	private static String cachedMeshKey = "";
	private static List<Box3D> cachedGhostBoxes = List.of();
	private static List<Box3D> cachedFrameBeams = List.of();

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
		ensureCachedMesh(entry, rot);

		BlockPos minWorld = HouseBuilderCatalog.computeWorldMinCorner(entry, origin, rot);
		float tx = (float) (minWorld.getX() - camPos.x);
		float ty = (float) (minWorld.getY() - camPos.y);
		float tz = (float) (minWorld.getZ() - camPos.z);

		List<Box3D> ghostCopy = cachedGhostBoxes;
		List<Box3D> frameCopy = cachedFrameBeams;
		RenderLayer layer = RenderLayers.entityTranslucentEmissive(HOLO_WHITE_TEX);
		RenderCommandQueue bq = queue.getBatchingQueue(2);

		matrices.push();
		matrices.translate(tx, ty, tz);
		bq.submitCustom(matrices, layer, (matEntry, vc) -> {
			for (Box3D b : ghostCopy) {
				emitShadedBox(matEntry, vc, b, pulse);
			}
			for (Box3D f : frameCopy) {
				emitShadedBox(matEntry, vc, f, 1.0F);
			}
		});
		matrices.pop();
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

	private static void ensureCachedMesh(StructureEntry entry, int rot) {
		String key = entry.id + "@" + rot;
		if (key.equals(cachedMeshKey)) {
			return;
		}

		int sx = entry.sizeX;
		int sy = entry.sizeY;
		int sz = entry.sizeZ;
		int rx = HouseBuilderCatalog.rotatedSizeX(entry, rot);
		int rz = HouseBuilderCatalog.rotatedSizeZ(entry, rot);

		// Collect solid cuboids; if huge, prioritize larger structural volumes first
		int totalCuboids = entry.cuboidCount();
		List<Integer> solidIndices = new ArrayList<>(Math.min(totalCuboids, 2048));
		for (int i = 0; i < totalCuboids; i++) {
			int sid = entry.stateIdAt(i);
			if (sid > 0 && HouseBuilderCatalog.getPreviewColor(sid) != 0) {
				solidIndices.add(i);
			}
		}
		if (solidIndices.size() > MAX_PREVIEW_CUBOIDS) {
			solidIndices.sort((a, b) -> Integer.compare(cuboidVolume(entry, b), cuboidVolume(entry, a)));
			solidIndices = solidIndices.subList(0, MAX_PREVIEW_CUBOIDS);
		}

		int cHoloTop = shadeArgb(HOLOGRAM_LIGHT_BLUE_RGB, HOLOGRAM_FACE_ALPHA, 1.06F);
		int cHoloBot = shadeArgb(HOLOGRAM_LIGHT_BLUE_RGB, HOLOGRAM_FACE_ALPHA, 0.68F);
		int cHoloNS = shadeArgb(HOLOGRAM_LIGHT_BLUE_RGB, HOLOGRAM_FACE_ALPHA, 0.90F);
		int cHoloEW = shadeArgb(HOLOGRAM_LIGHT_BLUE_RGB, HOLOGRAM_FACE_ALPHA, 0.78F);

		List<Box3D> ghosts = new ArrayList<>(solidIndices.size());
		for (int idx : solidIndices) {
			int lx0 = entry.x0(idx), ly0 = entry.y0(idx), lz0 = entry.z0(idx);
			int lx1 = entry.x1(idx), ly1 = entry.y1(idx), lz1 = entry.z1(idx);

			int px0 = HouseBuilderCatalog.rotateLocalX(lx0, lz0, rot, sx, sz);
			int pz0 = HouseBuilderCatalog.rotateLocalZ(lx0, lz0, rot, sx, sz);
			int px1 = HouseBuilderCatalog.rotateLocalX(lx1, lz1, rot, sx, sz);
			int pz1 = HouseBuilderCatalog.rotateLocalZ(lx1, lz1, rot, sx, sz);

			float x0 = Math.min(px0, px1) + 0.015F;
			float y0 = ly0 + 0.015F;
			float z0 = Math.min(pz0, pz1) + 0.015F;
			float x1 = Math.max(px0, px1) + 0.985F;
			float y1 = ly1 + 0.985F;
			float z1 = Math.max(pz0, pz1) + 0.985F;

			// Uniform Litematica-style translucent light-blue hologram with directional face shading
			ghosts.add(new Box3D(
					x0, y0, z0, x1, y1, z1,
					cHoloTop,
					cHoloBot,
					cHoloNS,
					cHoloEW
			));
		}

		List<Box3D> frame = buildWireframeBeams(rx, sy, rz, entry.markerY, HOLOGRAM_BOUNDS_WIRE_ARGB);

		// Add Glowing Golden Entrance Marker & Directional Arrow at rotated marker!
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

		cachedGhostBoxes = ghosts;
		cachedFrameBeams = frame;
		cachedMeshKey = key;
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

	private static int cuboidVolume(StructureEntry e, int i) {
		return (e.x1(i) - e.x0(i) + 1) * (e.y1(i) - e.y0(i) + 1) * (e.z1(i) - e.z0(i) + 1);
	}

	private static Box3D makeFlatColoredBox(float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
		return new Box3D(x0, y0, z0, x1, y1, z1, argb, argb, argb, argb);
	}

	private static int shadeArgb(int baseArgb, int alpha, float brightness) {
		int r = MathHelper.clamp(Math.round(((baseArgb >>> 16) & 0xFF) * brightness), 0, 255);
		int g = MathHelper.clamp(Math.round(((baseArgb >>> 8) & 0xFF) * brightness), 0, 255);
		int b = MathHelper.clamp(Math.round((baseArgb & 0xFF) * brightness), 0, 255);
		return ((alpha & 0xFF) << 24) | (r << 16) | (g << 8) | b;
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
