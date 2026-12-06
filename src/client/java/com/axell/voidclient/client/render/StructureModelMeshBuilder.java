package com.axell.voidclient.client.render;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
//? if >=26.1 {
/*import com.mojang.blaze3d.vertex.QuadInstance;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
*///?} else {
import net.minecraft.client.renderer.block.model.BlockModelPart;
//?}
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GrassBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WaterlilyBlock;
import net.minecraft.world.level.block.state.BlockState;
import com.axell.voidclient.builder.HouseBuilderCatalog;
import com.axell.voidclient.builder.HouseBuilderCatalog.StructureEntry;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Compiles {@link StructureEntry} blueprints into high-performance textured 3D meshes
 * directly from Minecraft's block state models / Block Atlas:
 * <ul>
 *   <li><b>Studio Showcase Mesh</b>: 100% real-textured, sunlit opaque Minecraft house for UI turntables.</li>
 *   <li><b>World Litematica Mesh</b>: Semi-transparent (~44% alpha) real ghost blocks paired with
 *       crisp sky-blue state-contour wireframe lines.</li>
 * </ul>
 */
public final class StructureModelMeshBuilder {
	private static final Direction[] DIRECTIONS = Direction.values();
	private static final int MAX_WORLD_QUADS = 36_000;
	private static final int MAX_STUDIO_QUADS = 18_000;
	private static final int MAX_CONTOUR_SEGMENTS = 14_000;

	public record TexturedMesh(
			Identifier atlasId,
			int quadCount,
			float[] xyz,       // 12 floats per quad (4 vertices * x,y,z)
			float[] uv,        // 8 floats per quad (4 vertices * u,v)
			float[] normals,   // 3 floats per quad (nx, ny, nz)
			int[] studioColors,// ARGB opaque sunlit color per quad
			int[] ghostColors, // ARGB translucent Litematica ghost color per quad
			boolean[] translucentPass,
			float[] contourBeams, // 6 floats per merged contour box (x0, y0, z0, x1, y1, z1)
			int contourCount,
			int sizeX,
			int sizeY,
			int sizeZ
	) {
	}

	private record RawQuadTemplate(
			float x0, float y0, float z0, float u0, float v0,
			float x1, float y1, float z1, float u1, float v1,
			float x2, float y2, float z2, float u2, float v2,
			float x3, float y3, float z3, float u3, float v3,
			float nx, float ny, float nz,
			int studioArgb,
			int ghostArgb,
			boolean translucent
	) {
	}

	private static final class ExtractedBlockModel {
		@SuppressWarnings("unchecked")
		final List<RawQuadTemplate>[] sideQuads = new List[6];
		final List<RawQuadTemplate> unculledQuads = new ArrayList<>(4);
		final boolean opaqueFullCube;
		final boolean translucentBlock;

		ExtractedBlockModel(boolean opaqueFullCube, boolean translucentBlock) {
			this.opaqueFullCube = opaqueFullCube;
			this.translucentBlock = translucentBlock;
			for (int i = 0; i < 6; i++) {
				sideQuads[i] = new ArrayList<>(2);
			}
		}
	}

	private static final class QuadCapture implements VertexConsumer {
		final float[] vx = new float[4];
		final float[] vy = new float[4];
		final float[] vz = new float[4];
		final float[] vu = new float[4];
		final float[] vv = new float[4];
		float nx, ny, nz;
		int idx = 0;

		void reset() {
			this.idx = 0;
			this.nx = 0.0F;
			this.ny = 1.0F;
			this.nz = 0.0F;
		}

		@Override
		public void addVertex(
				float x, float y, float z,
				int color,
				float u, float v,
				int overlay, int light,
				float normalX, float normalY, float normalZ
		) {
			if (this.idx < 4) {
				this.vx[this.idx] = x;
				this.vy[this.idx] = y;
				this.vz[this.idx] = z;
				this.vu[this.idx] = u;
				this.vv[this.idx] = v;
				this.nx = normalX;
				this.ny = normalY;
				this.nz = normalZ;
				this.idx++;
			}
		}

		@Override
		public VertexConsumer addVertex(PoseStack.Pose entry, float x, float y, float z) {
			// Identity entry is always used, so no matrix transform is required.
			return addVertex(x, y, z);
		}

		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			if (this.idx < 4) {
				this.vx[this.idx] = x;
				this.vy[this.idx] = y;
				this.vz[this.idx] = z;
				this.idx++;
			}
			return this;
		}

		@Override
		public VertexConsumer setColor(int rgba) {
			return this;
		}

		@Override
		public VertexConsumer setColor(int red, int green, int blue, int alpha) {
			return this;
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			if (this.idx < 4) {
				this.vu[this.idx] = u;
				this.vv[this.idx] = v;
			}
			return this;
		}

		@Override
		public VertexConsumer setOverlay(int uv) {
			return this;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			return this;
		}

		@Override
		public VertexConsumer setLight(int uv) {
			return this;
		}

		@Override
		public VertexConsumer setUv2(int sky, int block) {
			return this;
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			this.nx = x;
			this.ny = y;
			this.nz = z;
			return this;
		}

		@Override
		public VertexConsumer setNormal(PoseStack.Pose entry, float x, float y, float z) {
			this.nx = x;
			this.ny = y;
			this.nz = z;
			return this;
		}

		//? if >=1.21.11 {
		@Override
		public VertexConsumer setLineWidth(float width) {
			return this;
		}
		//?}
	}

	private static final class FloatBuilder {
		float[] data;
		int size = 0;

		FloatBuilder(int initialCap) {
			this.data = new float[initialCap];
		}

		void ensure(int extra) {
			if (size + extra > data.length) {
				int next = Math.max(data.length * 2, size + extra);
				float[] copy = new float[next];
				System.arraycopy(data, 0, copy, 0, size);
				data = copy;
			}
		}

		void add6(float a, float b, float c, float d, float e, float f) {
			ensure(6);
			data[size++] = a;
			data[size++] = b;
			data[size++] = c;
			data[size++] = d;
			data[size++] = e;
			data[size++] = f;
		}

		float[] toArray() {
			float[] out = new float[size];
			System.arraycopy(data, 0, out, 0, size);
			return out;
		}
	}

	private StructureModelMeshBuilder() {
	}

	public static TexturedMesh compile(Minecraft client, StructureEntry entry, int rot, boolean forStudioOnly) {
		TextureAtlasSprite stoneSprite = particleSprite(client, Blocks.STONE.defaultBlockState());
		Identifier atlasId = stoneSprite.atlasLocation();

		int sx = entry.sizeX;
		int sy = entry.sizeY;
		int sz = entry.sizeZ;
		int rx = Math.max(1, HouseBuilderCatalog.rotatedSizeX(entry, rot));
		int ry = Math.max(1, sy);
		int rz = Math.max(1, HouseBuilderCatalog.rotatedSizeZ(entry, rot));

		// Downsample grid only if volume is enormous (> 196k cells)
		long rawVol = (long) rx * ry * rz;
		int maxVol = forStudioOnly ? 96_000 : 196_000;
		int step = 1;
		while ((rawVol / ((long) step * step * step)) > maxVol) {
			step++;
		}

		int gx = Math.max(1, (rx + step - 1) / step);
		int gy = Math.max(1, (ry + step - 1) / step);
		int gz = Math.max(1, (rz + step - 1) / step);
		int strideZ = 1;
		int strideY = gz;
		int strideX = gy * gz;
		int[] stateGrid = new int[gx * gy * gz];

		int cuboidCount = entry.cuboidCount();
		for (int i = 0; i < cuboidCount; i++) {
			int sid = entry.stateIdAt(i);
			if (sid <= 0) continue;

			int lx0 = entry.x0(i), ly0 = entry.y0(i), lz0 = entry.z0(i);
			int lx1 = entry.x1(i), ly1 = entry.y1(i), lz1 = entry.z1(i);

			int px0 = HouseBuilderCatalog.rotateLocalX(lx0, lz0, rot, sx, sz);
			int pz0 = HouseBuilderCatalog.rotateLocalZ(lx0, lz0, rot, sx, sz);
			int px1 = HouseBuilderCatalog.rotateLocalX(lx1, lz1, rot, sx, sz);
			int pz1 = HouseBuilderCatalog.rotateLocalZ(lx1, lz1, rot, sx, sz);

			int minX = Math.max(0, Math.min(px0, px1) / step);
			int maxX = Math.min(gx - 1, Math.max(px0, px1) / step);
			int minY = Math.max(0, ly0 / step);
			int maxY = Math.min(gy - 1, ly1 / step);
			int minZ = Math.max(0, Math.min(pz0, pz1) / step);
			int maxZ = Math.min(gz - 1, Math.max(pz0, pz1) / step);

			for (int x = minX; x <= maxX; x++) {
				int baseX = x * strideX;
				for (int y = minY; y <= maxY; y++) {
					int baseXY = baseX + y * strideY;
					for (int z = minZ; z <= maxZ; z++) {
						stateGrid[baseXY + z] = sid;
					}
				}
			}
		}

		Map<Integer, ExtractedBlockModel> modelCache = new IdentityHashMap<>();
		PoseStack.Pose identityEntry = new PoseStack().last();
		QuadCapture capturer = new QuadCapture();
		RandomSource rng = RandomSource.create(42L);

		// Pre-extract unique BlockState models used in this blueprint
		boolean[] opaqueGrid = new boolean[stateGrid.length];
		for (int cell = 0; cell < stateGrid.length; cell++) {
			int sid = stateGrid[cell];
			if (sid <= 0) continue;
			Integer boxed = sid;
			ExtractedBlockModel ext = modelCache.get(boxed);
			if (ext == null) {
				BlockState bs = HouseBuilderCatalog.getRotatedState(sid, rot);
				ext = extractBlockModel(bs, client, identityEntry, capturer, rng);
				modelCache.put(boxed, ext);
			}
			opaqueGrid[cell] = ext.opaqueFullCube;
		}

		int maxQuads = forStudioOnly ? MAX_STUDIO_QUADS : MAX_WORLD_QUADS;
		FloatBuilder xyzBuf = new FloatBuilder(8192 * 12);
		FloatBuilder uvBuf = new FloatBuilder(8192 * 8);
		FloatBuilder normBuf = new FloatBuilder(8192 * 3);
		int[] studioColors = new int[8192];
		int[] ghostColors = new int[8192];
		boolean[] transFlags = new boolean[8192];
		int quadCount = 0;

		float cellScale = (float) step;

		outerLoop:
		for (int x = 0; x < gx; x++) {
			int baseX = x * strideX;
			float wx = x * cellScale;
			for (int y = 0; y < gy; y++) {
				int baseXY = baseX + y * strideY;
				float wy = y * cellScale;
				for (int z = 0; z < gz; z++) {
					int idx = baseXY + z;
					int sid = stateGrid[idx];
					if (sid <= 0) continue;
					ExtractedBlockModel ext = modelCache.get(sid);
					if (ext == null) continue;

					float wz = z * cellScale;

					// 1. Directional culled faces
					for (int d = 0; d < 6; d++) {
						List<RawQuadTemplate> dirQuads = ext.sideQuads[d];
						if (dirQuads.isEmpty()) continue;

						Direction dir = DIRECTIONS[d];
						int nx = x + dir.getStepX();
						int ny = y + dir.getStepY();
						int nz = z + dir.getStepZ();
						if (nx >= 0 && nx < gx && ny >= 0 && ny < gy && nz >= 0 && nz < gz) {
							int nIdx = nx * strideX + ny * strideY + nz * strideZ;
							if (opaqueGrid[nIdx] || (ext.translucentBlock && stateGrid[nIdx] == sid)) {
								continue;
							}
						}

						for (int q = 0, qn = dirQuads.size(); q < qn; q++) {
							if (quadCount >= maxQuads) break outerLoop;
							if (quadCount >= studioColors.length) {
								int nextCap = studioColors.length * 2;
								int[] sc2 = new int[nextCap];
								int[] gc2 = new int[nextCap];
								boolean[] tf2 = new boolean[nextCap];
								System.arraycopy(studioColors, 0, sc2, 0, quadCount);
								System.arraycopy(ghostColors, 0, gc2, 0, quadCount);
								System.arraycopy(transFlags, 0, tf2, 0, quadCount);
								studioColors = sc2;
								ghostColors = gc2;
								transFlags = tf2;
							}
							appendQuad(dirQuads.get(q), wx, wy, wz, cellScale,
									xyzBuf, uvBuf, normBuf, studioColors, ghostColors, transFlags, quadCount++);
						}
					}

					// 2. Non-culled interior quads (stairs, fences, doors, flowers, lanterns, roofs!)
					if (!ext.unculledQuads.isEmpty()) {
						// Skip if completely entombed inside 6 opaque neighbors
						boolean buried = x > 0 && x < gx - 1 && y > 0 && y < gy - 1 && z > 0 && z < gz - 1
								&& opaqueGrid[(x - 1) * strideX + y * strideY + z]
								&& opaqueGrid[(x + 1) * strideX + y * strideY + z]
								&& opaqueGrid[x * strideX + (y - 1) * strideY + z]
								&& opaqueGrid[x * strideX + (y + 1) * strideY + z]
								&& opaqueGrid[x * strideX + y * strideY + (z - 1)]
								&& opaqueGrid[x * strideX + y * strideY + (z + 1)];
						if (!buried) {
							List<RawQuadTemplate> uq = ext.unculledQuads;
							for (int q = 0, qn = uq.size(); q < qn; q++) {
								if (quadCount >= maxQuads) break outerLoop;
								if (quadCount >= studioColors.length) {
									int nextCap = studioColors.length * 2;
									int[] sc2 = new int[nextCap];
									int[] gc2 = new int[nextCap];
									boolean[] tf2 = new boolean[nextCap];
									System.arraycopy(studioColors, 0, sc2, 0, quadCount);
									System.arraycopy(ghostColors, 0, gc2, 0, quadCount);
									System.arraycopy(transFlags, 0, tf2, 0, quadCount);
									studioColors = sc2;
									ghostColors = gc2;
									transFlags = tf2;
								}
								appendQuad(uq.get(q), wx, wy, wz, cellScale,
										xyzBuf, uvBuf, normBuf, studioColors, ghostColors, transFlags, quadCount++);
							}
						}
					}
				}
			}
		}

		// Build Litematica Sky-Blue Contour Wireframe Segments (only needed for in-world hologram!)
		FloatBuilder contourBuf = new FloatBuilder(forStudioOnly ? 6 : 2048);
		int contourCount = 0;
		if (!forStudioOnly) {
			contourCount = buildLitematicaContourBeams(stateGrid, gx, gy, gz, strideX, strideY, cellScale, contourBuf);
		}

		int[] finalStudio = new int[quadCount];
		int[] finalGhost = new int[quadCount];
		boolean[] finalTrans = new boolean[quadCount];
		System.arraycopy(studioColors, 0, finalStudio, 0, quadCount);
		System.arraycopy(ghostColors, 0, finalGhost, 0, quadCount);
		System.arraycopy(transFlags, 0, finalTrans, 0, quadCount);

		return new TexturedMesh(
				atlasId,
				quadCount,
				xyzBuf.toArray(),
				uvBuf.toArray(),
				normBuf.toArray(),
				finalStudio,
				finalGhost,
				finalTrans,
				contourBuf.toArray(),
				contourCount,
				rx, ry, rz
		);
	}

	private static void appendQuad(
			RawQuadTemplate t,
			float wx, float wy, float wz, float scale,
			FloatBuilder xyz, FloatBuilder uv, FloatBuilder norm,
			int[] studioCols, int[] ghostCols, boolean[] transFlags, int qIdx
	) {
		xyz.ensure(12);
		xyz.data[xyz.size++] = wx + t.x0 * scale;
		xyz.data[xyz.size++] = wy + t.y0 * scale;
		xyz.data[xyz.size++] = wz + t.z0 * scale;
		xyz.data[xyz.size++] = wx + t.x1 * scale;
		xyz.data[xyz.size++] = wy + t.y1 * scale;
		xyz.data[xyz.size++] = wz + t.z1 * scale;
		xyz.data[xyz.size++] = wx + t.x2 * scale;
		xyz.data[xyz.size++] = wy + t.y2 * scale;
		xyz.data[xyz.size++] = wz + t.z2 * scale;
		xyz.data[xyz.size++] = wx + t.x3 * scale;
		xyz.data[xyz.size++] = wy + t.y3 * scale;
		xyz.data[xyz.size++] = wz + t.z3 * scale;

		uv.ensure(8);
		uv.data[uv.size++] = t.u0;
		uv.data[uv.size++] = t.v0;
		uv.data[uv.size++] = t.u1;
		uv.data[uv.size++] = t.v1;
		uv.data[uv.size++] = t.u2;
		uv.data[uv.size++] = t.v2;
		uv.data[uv.size++] = t.u3;
		uv.data[uv.size++] = t.v3;

		norm.ensure(3);
		norm.data[norm.size++] = t.nx;
		norm.data[norm.size++] = t.ny;
		norm.data[norm.size++] = t.nz;

		studioCols[qIdx] = t.studioArgb;
		ghostCols[qIdx] = t.ghostArgb;
		transFlags[qIdx] = t.translucent;
	}

	private static ExtractedBlockModel extractBlockModel(
			BlockState state,
			Minecraft client,
			PoseStack.Pose identityEntry,
			QuadCapture cap,
			RandomSource rng
	) {
		if (state == null || state.isAir()) {
			return new ExtractedBlockModel(false, false);
		}
		Block block = state.getBlock();
		boolean translucent = (block instanceof StainedGlassBlock)
				|| (block instanceof StainedGlassPaneBlock)
				|| (block instanceof LiquidBlock)
				|| (block instanceof TransparentBlock && !state.isSolidRender());

		ExtractedBlockModel out = new ExtractedBlockModel(state.isSolidRender(), translucent);

		// Special case for Water & Lava (FluidBlock has empty BlockStateModel)
		if (block instanceof LiquidBlock) {
			TextureAtlasSprite sp = particleSprite(client, state);
			boolean water = state.is(Blocks.WATER);
			int tintRgb = water ? 0x3F76E4 : 0xFF8C24;
			int studioAlpha = water ? 185 : 255;
			int ghostAlpha = water ? 105 : 130;
			addSyntheticSpriteCube(out, sp, tintRgb, studioAlpha, ghostAlpha, true);
			return out;
		}

		rng.setSeed(42L);
		var parts = collectParts(client, state, rng);
		int biomeTintRgb = resolveBiomeTintRgb(block);

		int totalExtracted = 0;
		for (int p = 0, pn = parts.size(); p < pn; p++) {
			var part = parts.get(p);
			for (int d = 0; d < 6; d++) {
				Direction dir = DIRECTIONS[d];
				List<BakedQuad> quads = part.getQuads(dir);
				for (int q = 0, qn = quads.size(); q < qn; q++) {
					RawQuadTemplate tpl = captureBakedQuad(quads.get(q), identityEntry, cap, biomeTintRgb, translucent);
					if (tpl != null) {
						out.sideQuads[d].add(tpl);
						totalExtracted++;
					}
				}
			}
			List<BakedQuad> unculled = part.getQuads(null);
			for (int q = 0, qn = unculled.size(); q < qn; q++) {
				RawQuadTemplate tpl = captureBakedQuad(unculled.get(q), identityEntry, cap, biomeTintRgb, translucent);
				if (tpl != null) {
					out.unculledQuads.add(tpl);
					totalExtracted++;
				}
			}
		}

		// Fallback for Entity-rendered blocks (Chests, Beds, Banners, Signs) so they still appear cleanly!
		if (totalExtracted == 0) {
			TextureAtlasSprite sp = particleSprite(client, state);
			if (sp != null) {
				addSyntheticSpriteCube(out, sp, 0xFFFFFF, 255, 114, false);
			}
		}

		return out;
	}

	// ------------------------------------------------------------------ block model access (26.1 replaced the block renderer)

	private static TextureAtlasSprite particleSprite(Minecraft client, BlockState state) {
		//? if >=26.1 {
		/*return client.getModelManager().getBlockStateModelSet().get(state).particleMaterial().sprite();
		*///?} else {
		return client.getBlockRenderer().getBlockModelShaper().getParticleIcon(state);
		//?}
	}

	//? if >=26.1 {
	/*private static List<BlockStateModelPart> collectParts(Minecraft client, BlockState state, RandomSource rng) {
		List<BlockStateModelPart> parts = new ArrayList<>();
		client.getModelManager().getBlockStateModelSet().get(state).collectParts(rng, parts);
		return parts;
	}
	*///?} else {
	private static List<BlockModelPart> collectParts(Minecraft client, BlockState state, RandomSource rng) {
		return client.getBlockRenderer().getBlockModel(state).collectParts(rng);
	}
	//?}

	private static boolean isTinted(BakedQuad quad) {
		//? if >=26.1 {
		/*return quad.materialInfo().isTinted();
		*///?} else {
		return quad.isTinted();
		//?}
	}

	private static RawQuadTemplate captureBakedQuad(
			BakedQuad quad,
			PoseStack.Pose identityEntry,
			QuadCapture cap,
			int biomeTintRgb,
			boolean translucent
	) {
		cap.reset();
		//? if >=26.1 {
		/*QuadInstance instance = new QuadInstance();
		instance.setColor(-1);
		instance.setLightCoords(0x00F000F0);
		instance.setOverlayCoords(OverlayTexture.NO_OVERLAY);
		cap.putBakedQuad(identityEntry, quad, instance);
		*///?} else {
		cap.putBulkData(identityEntry, quad, 1.0F, 1.0F, 1.0F, 1.0F, 0x00F000F0, OverlayTexture.NO_OVERLAY);
		//?}
		if (cap.idx < 4) {
			return null;
		}

		Direction face = quad.direction();
		float shade = switch (face) {
			case UP -> 1.00F;
			case DOWN -> 0.56F;
			case NORTH, SOUTH -> 0.85F;
			case EAST, WEST -> 0.72F;
		};

		int baseRgb = isTinted(quad) ? biomeTintRgb : 0xFFFFFF;
		int r = Math.round(((baseRgb >>> 16) & 0xFF) * shade);
		int g = Math.round(((baseRgb >>> 8) & 0xFF) * shade);
		int b = Math.round((baseRgb & 0xFF) * shade);

		int studioAlpha = translucent ? 175 : 255;
		int studioArgb = (studioAlpha << 24)
				| (Mth.clamp(r, 0, 255) << 16)
				| (Mth.clamp(g, 0, 255) << 8)
				| Mth.clamp(b, 0, 255);

		// Litematica Ghost Block: natural block texture with soft translucent alpha (~44%) & subtle cool tint
		int gr = Mth.clamp(Math.round(r * 0.92F), 0, 255);
		int gg = Mth.clamp(Math.round(g * 0.97F), 0, 255);
		int gb = Mth.clamp(Math.round(b * 1.04F), 0, 255);
		int ghostAlpha = translucent ? 88 : 114;
		int ghostArgb = (ghostAlpha << 24) | (gr << 16) | (gg << 8) | gb;

		return new RawQuadTemplate(
				cap.vx[0], cap.vy[0], cap.vz[0], cap.vu[0], cap.vv[0],
				cap.vx[1], cap.vy[1], cap.vz[1], cap.vu[1], cap.vv[1],
				cap.vx[2], cap.vy[2], cap.vz[2], cap.vu[2], cap.vv[2],
				cap.vx[3], cap.vy[3], cap.vz[3], cap.vu[3], cap.vv[3],
				face.getStepX(), face.getStepY(), face.getStepZ(),
				studioArgb,
				ghostArgb,
				translucent
		);
	}

	private static void addSyntheticSpriteCube(
			ExtractedBlockModel out,
			TextureAtlasSprite sp,
			int tintRgb,
			int studioAlpha,
			int ghostAlpha,
			boolean fluidHeight
	) {
		float u0 = sp.getU0(), u1 = sp.getU1();
		float v0 = sp.getV0(), v1 = sp.getV1();
		float topY = fluidHeight ? 0.88F : 1.0F;

		float[] shades = { 0.56F, 1.00F, 0.85F, 0.85F, 0.72F, 0.72F };
		for (int d = 0; d < 6; d++) {
			float sh = shades[d];
			int r = Mth.clamp(Math.round(((tintRgb >>> 16) & 0xFF) * sh), 0, 255);
			int g = Mth.clamp(Math.round(((tintRgb >>> 8) & 0xFF) * sh), 0, 255);
			int b = Mth.clamp(Math.round((tintRgb & 0xFF) * sh), 0, 255);
			int sCol = (studioAlpha << 24) | (r << 16) | (g << 8) | b;
			int gCol = (ghostAlpha << 24) | (r << 16) | (g << 8) | b;

			RawQuadTemplate q = switch (DIRECTIONS[d]) {
				case UP -> new RawQuadTemplate(
						0, topY, 0, u0, v0,
						0, topY, 1, u0, v1,
						1, topY, 1, u1, v1,
						1, topY, 0, u1, v0,
						0, 1, 0, sCol, gCol, studioAlpha < 255
				);
				case DOWN -> new RawQuadTemplate(
						0, 0, 1, u0, v0,
						0, 0, 0, u0, v1,
						1, 0, 0, u1, v1,
						1, 0, 1, u1, v0,
						0, -1, 0, sCol, gCol, studioAlpha < 255
				);
				case SOUTH -> new RawQuadTemplate(
						0, topY, 1, u0, v0,
						0, 0, 1, u0, v1,
						1, 0, 1, u1, v1,
						1, topY, 1, u1, v0,
						0, 0, 1, sCol, gCol, studioAlpha < 255
				);
				case NORTH -> new RawQuadTemplate(
						1, topY, 0, u0, v0,
						1, 0, 0, u0, v1,
						0, 0, 0, u1, v1,
						0, topY, 0, u1, v0,
						0, 0, -1, sCol, gCol, studioAlpha < 255
				);
				case EAST -> new RawQuadTemplate(
						1, topY, 1, u0, v0,
						1, 0, 1, u0, v1,
						1, 0, 0, u1, v1,
						1, topY, 0, u1, v0,
						1, 0, 0, sCol, gCol, studioAlpha < 255
				);
				case WEST -> new RawQuadTemplate(
						0, topY, 0, u0, v0,
						0, 0, 0, u0, v1,
						0, 0, 1, u1, v1,
						0, topY, 1, u1, v0,
						-1, 0, 0, sCol, gCol, studioAlpha < 255
				);
			};
			out.sideQuads[d].add(q);
		}
	}

	private static int resolveBiomeTintRgb(Block block) {
		if (block instanceof GrassBlock) {
			return 0x79C05A;
		}
		if (block instanceof LeavesBlock || block instanceof VineBlock || block instanceof WaterlilyBlock) {
			String path = BuiltInRegistries.BLOCK.getKey(block).getPath().toLowerCase(Locale.ROOT);
			if (path.contains("spruce")) return 0x619961;
			if (path.contains("birch")) return 0x80A755;
			if (path.contains("mangrove")) return 0x92C648;
			return 0x59AE30;
		}
		if (block instanceof RedStoneWireBlock) {
			return 0xCC1818;
		}
		String path = BuiltInRegistries.BLOCK.getKey(block).getPath().toLowerCase(Locale.ROOT);
		if (path.contains("grass") || path.contains("fern") || path.contains("sugar_cane") || path.contains("stem")) {
			return 0x79C05A;
		}
		return 0xFFFFFF;
	}

	/**
	 * Builds merged Litematica-style sky-blue contour beams along every silhouette edge
	 * and material boundary (skipping buried edges and flat identical-block wall seams).
	 */
	private static int buildLitematicaContourBeams(
			int[] grid,
			int gx, int gy, int gz,
			int strideX, int strideY,
			float scale,
			FloatBuilder out
	) {
		float r = 0.011F;
		int count = 0;

		// 1. X-axis contour edges
		for (int y = 0; y <= gy && count < MAX_CONTOUR_SEGMENTS; y++) {
			for (int z = 0; z <= gz && count < MAX_CONTOUR_SEGMENTS; z++) {
				int runStart = -1;
				for (int x = 0; x <= gx; x++) {
					boolean edge = false;
					if (x < gx) {
						int s00 = cell(grid, gx, gy, gz, strideX, strideY, x, y - 1, z - 1);
						int s01 = cell(grid, gx, gy, gz, strideX, strideY, x, y - 1, z);
						int s10 = cell(grid, gx, gy, gz, strideX, strideY, x, y, z - 1);
						int s11 = cell(grid, gx, gy, gz, strideX, strideY, x, y, z);
						edge = isContour4(s00, s01, s10, s11);
					}
					if (edge) {
						if (runStart < 0) runStart = x;
					} else if (runStart >= 0) {
						float wy = y * scale;
						float wz = z * scale;
						out.add6(runStart * scale, wy - r, wz - r, x * scale, wy + r, wz + r);
						count++;
						runStart = -1;
						if (count >= MAX_CONTOUR_SEGMENTS) break;
					}
				}
			}
		}

		// 2. Z-axis contour edges
		for (int y = 0; y <= gy && count < MAX_CONTOUR_SEGMENTS; y++) {
			for (int x = 0; x <= gx && count < MAX_CONTOUR_SEGMENTS; x++) {
				int runStart = -1;
				for (int z = 0; z <= gz; z++) {
					boolean edge = false;
					if (z < gz) {
						int s00 = cell(grid, gx, gy, gz, strideX, strideY, x - 1, y - 1, z);
						int s01 = cell(grid, gx, gy, gz, strideX, strideY, x, y - 1, z);
						int s10 = cell(grid, gx, gy, gz, strideX, strideY, x - 1, y, z);
						int s11 = cell(grid, gx, gy, gz, strideX, strideY, x, y, z);
						edge = isContour4(s00, s01, s10, s11);
					}
					if (edge) {
						if (runStart < 0) runStart = z;
					} else if (runStart >= 0) {
						float wx = x * scale;
						float wy = y * scale;
						out.add6(wx - r, wy - r, runStart * scale, wx + r, wy + r, z * scale);
						count++;
						runStart = -1;
						if (count >= MAX_CONTOUR_SEGMENTS) break;
					}
				}
			}
		}

		// 3. Y-axis vertical contour edges
		for (int x = 0; x <= gx && count < MAX_CONTOUR_SEGMENTS; x++) {
			for (int z = 0; z <= gz && count < MAX_CONTOUR_SEGMENTS; z++) {
				int runStart = -1;
				for (int y = 0; y <= gy; y++) {
					boolean edge = false;
					if (y < gy) {
						int s00 = cell(grid, gx, gy, gz, strideX, strideY, x - 1, y, z - 1);
						int s01 = cell(grid, gx, gy, gz, strideX, strideY, x - 1, y, z);
						int s10 = cell(grid, gx, gy, gz, strideX, strideY, x, y, z - 1);
						int s11 = cell(grid, gx, gy, gz, strideX, strideY, x, y, z);
						edge = isContour4(s00, s01, s10, s11);
					}
					if (edge) {
						if (runStart < 0) runStart = y;
					} else if (runStart >= 0) {
						float wx = x * scale;
						float wz = z * scale;
						out.add6(wx - r, runStart * scale, wz - r, wx + r, y * scale, wz + r);
						count++;
						runStart = -1;
						if (count >= MAX_CONTOUR_SEGMENTS) break;
					}
				}
			}
		}

		return count;
	}

	private static int cell(int[] grid, int gx, int gy, int gz, int strideX, int strideY, int x, int y, int z) {
		if (x < 0 || x >= gx || y < 0 || y >= gy || z < 0 || z >= gz) {
			return 0;
		}
		return grid[x * strideX + y * strideY + z];
	}

	private static boolean isContour4(int s00, int s01, int s10, int s11) {
		if (s00 != 0 && s01 != 0 && s10 != 0 && s11 != 0) {
			return false;
		}
		return !(s00 == s01 && s10 == s11) && !(s00 == s10 && s01 == s11);
	}
}
