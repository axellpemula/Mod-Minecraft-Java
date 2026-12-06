package com.axell.voidclient.client.autopilot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import com.axell.voidclient.autopilot.AutoPilotOre;

/**
 * "X-ray knowledge" for the Auto Pilot: incrementally scans loaded chunks around the player for
 * the selected ore families. Uses the section palette ({@link LevelChunkSection#maybeHas}) to skip
 * sections without any target ore, and spreads the work over several ticks.
 */
final class OreScanner {
	record OreHit(BlockPos pos, AutoPilotOre ore) {
	}

	private static final int CHUNKS_PER_TICK = 3;

	private final Map<Long, List<OreHit>> byChunk = new HashMap<>();
	private final List<long[]> order = new ArrayList<>();
	private int cursor = 0;
	private int builtRadiusChunks = -1;
	private int lastMask = -1;
	private int lastMinY = Integer.MIN_VALUE;
	private int lastMaxY = Integer.MIN_VALUE;
	private int fullPasses = 0;

	void reset() {
		byChunk.clear();
		order.clear();
		cursor = 0;
		builtRadiusChunks = -1;
		lastMask = -1;
		fullPasses = 0;
	}

	/** True once every chunk in range has been scanned at least once since the last settings change. */
	boolean hasFullPass() {
		return fullPasses > 0;
	}

	void tick(ClientLevel world, BlockPos center, int radius, int mask, int minY, int maxY) {
		int rc = Math.max(1, (radius + 15) >> 4);
		if (rc != builtRadiusChunks) {
			buildSpiral(rc);
		}
		if (mask != lastMask || minY != lastMinY || maxY != lastMaxY) {
			byChunk.clear();
			cursor = 0;
			fullPasses = 0;
			lastMask = mask;
			lastMinY = minY;
			lastMaxY = maxY;
		}
		if (mask == 0) {
			return;
		}
		int ccx = center.getX() >> 4;
		int ccz = center.getZ() >> 4;
		long deadline = System.nanoTime() + 1_200_000L; // ≤ ~1.2 ms per tick (at least one chunk)
		for (int n = 0; n < CHUNKS_PER_TICK && !order.isEmpty() && (n == 0 || System.nanoTime() < deadline); n++) {
			long[] off = order.get(cursor);
			scanChunk(world, ccx + (int) off[0], ccz + (int) off[1], mask, minY, maxY);
			cursor++;
			if (cursor >= order.size()) {
				cursor = 0;
				fullPasses++;
			}
		}
		// forget far-away chunks
		if ((world.getGameTime() & 63) == 0) {
			byChunk.keySet().removeIf(key -> {
				int cx = ChunkPos.getX(key);
				int cz = ChunkPos.getZ(key);
				return Math.abs(cx - ccx) > rc + 2 || Math.abs(cz - ccz) > rc + 2;
			});
		}
	}

	private void buildSpiral(int rc) {
		order.clear();
		for (int dx = -rc; dx <= rc; dx++) {
			for (int dz = -rc; dz <= rc; dz++) {
				order.add(new long[]{dx, dz, (long) dx * dx + (long) dz * dz});
			}
		}
		order.sort((a, b) -> Long.compare(a[2], b[2]));
		builtRadiusChunks = rc;
		cursor = 0;
	}

	private void scanChunk(ClientLevel world, int cx, int cz, int mask, int minY, int maxY) {
		long key = ChunkPos.asLong(cx, cz);
		LevelChunk chunk = world.getChunkSource().getChunkNow(cx, cz);
		if (chunk == null) {
			byChunk.remove(key);
			return;
		}
		LevelChunkSection[] sections = chunk.getSections();
		List<OreHit> hits = new ArrayList<>();
		for (int i = 0; i < sections.length; i++) {
			LevelChunkSection section = sections[i];
			if (section == null || section.hasOnlyAir()) continue;
			int baseY = world.getSectionYFromSectionIndex(i) << 4;
			if (baseY + 15 < minY || baseY > maxY) continue;
			if (!section.maybeHas(st -> matches(st, mask))) continue;
			for (int y = 0; y < 16; y++) {
				int wy = baseY + y;
				if (wy < minY || wy > maxY) continue;
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						BlockState st = section.getBlockState(x, y, z);
						if (matches(st, mask)) {
							hits.add(new OreHit(new BlockPos((cx << 4) + x, wy, (cz << 4) + z), AutoPilotOre.byBlock(st.getBlock())));
						}
					}
				}
			}
		}
		if (hits.isEmpty()) {
			byChunk.remove(key);
		} else {
			byChunk.put(key, hits);
		}
	}

	private static boolean matches(BlockState st, int mask) {
		AutoPilotOre ore = AutoPilotOre.byBlock(st.getBlock());
		return ore != null && ore.in(mask);
	}

	/** Forces a fresh scan pass (used after moving to a new area while exploring). */
	void restartPass() {
		fullPasses = 0;
		cursor = 0;
	}

	/**
	 * Removes known ores near {@code center} that no longer exist (e.g. taken by Vein Miner)
	 * and returns how many were removed, excluding {@code center} itself.
	 */
	int sweepGone(ClientLevel world, BlockPos center, int radius) {
		int removed = 0;
		int r2 = radius * radius;
		for (List<OreHit> list : byChunk.values()) {
			java.util.Iterator<OreHit> it = list.iterator();
			while (it.hasNext()) {
				OreHit h = it.next();
				if (h.pos().equals(center) || h.pos().distSqr(center) > r2) continue;
				if (AutoPilotOre.byBlock(world.getBlockState(h.pos()).getBlock()) == null) {
					it.remove();
					removed++;
				}
			}
		}
		return removed;
	}

	/** Drops a single position (e.g. after it was mined). */
	void forget(BlockPos pos) {
		List<OreHit> list = byChunk.get(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4));
		if (list != null) {
			list.removeIf(h -> h.pos().equals(pos));
		}
	}

	Iterable<List<OreHit>> chunks() {
		return byChunk.values();
	}

	int knownCount() {
		int n = 0;
		for (List<OreHit> l : byChunk.values()) n += l.size();
		return n;
	}
}
