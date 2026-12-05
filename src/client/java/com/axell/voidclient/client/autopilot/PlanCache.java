package com.axell.voidclient.client.autopilot;

/**
 * Per-search memo of everything the path finder asks about a block: passable / standable /
 * lava / water / bridgeable, "lava within one block" and the dig cost. A* reaches the same cell
 * from many neighbours, and without this every visit re-read the world (the "lava nearby" check
 * alone is 27 block reads) — hundreds of thousands of reads per tick on the render thread.
 *
 * <p>Open addressing on primitive arrays (no boxing, no garbage per lookup). Lives only as long
 * as one search, so a block changing mid-plan just means a slightly stale route that the
 * executor already handles by re-planning.
 */
final class PlanCache {
	static final int PASS = 1, STAND = 1 << 1, LAVA = 1 << 2, WATER = 1 << 3, BRIDGE = 1 << 4;
	private static final int KNOWN = 1 << 5, NL_KNOWN = 1 << 6, NL = 1 << 7;
	private static final long EMPTY = Long.MIN_VALUE;

	private final WorldModel w;
	private long[] keys;
	private byte[] flags;
	private float[] cost;
	private int size;
	private int mask;

	PlanCache(WorldModel w) {
		this.w = w;
		alloc(1 << 15);
	}

	private void alloc(int cap) {
		keys = new long[cap];
		flags = new byte[cap];
		cost = new float[cap];
		java.util.Arrays.fill(keys, EMPTY);
		java.util.Arrays.fill(cost, Float.NaN);
		mask = cap - 1;
		size = 0;
	}

	private static int hash(long k) {
		long h = k * 0x9E3779B97F4A7C15L;
		return (int) (h ^ (h >>> 29));
	}

	/** Slot of the cell, inserting an empty record if new. */
	private int slot(int x, int y, int z) {
		long k = net.minecraft.util.math.BlockPos.asLong(x, y, z);
		int i = hash(k) & mask;
		while (true) {
			long cur = keys[i];
			if (cur == k) return i;
			if (cur == EMPTY) {
				if ((size + 1) * 2 > keys.length) {
					grow();
					return slot(x, y, z);
				}
				keys[i] = k;
				size++;
				return i;
			}
			i = (i + 1) & mask;
		}
	}

	private void grow() {
		long[] ok = keys;
		byte[] of = flags;
		float[] oc = cost;
		alloc(ok.length * 2);
		for (int j = 0; j < ok.length; j++) {
			long k = ok[j];
			if (k == EMPTY) continue;
			int i = hash(k) & mask;
			while (keys[i] != EMPTY) i = (i + 1) & mask;
			keys[i] = k;
			flags[i] = of[j];
			cost[i] = oc[j];
			size++;
		}
	}

	private int flagsAt(int i, int x, int y, int z) {
		int f = flags[i] & 0xFF;
		if ((f & KNOWN) == 0) {
			f |= KNOWN;
			if (w.isPassable(x, y, z)) f |= PASS;
			if (w.isStandable(x, y, z)) f |= STAND;
			if (w.isLava(x, y, z)) f |= LAVA;
			if (w.isWater(x, y, z)) f |= WATER;
			if (w.isBridgeable(x, y, z)) f |= BRIDGE;
			flags[i] = (byte) f;
		}
		return f;
	}

	boolean is(int x, int y, int z, int flag) {
		return (flagsAt(slot(x, y, z), x, y, z) & flag) != 0;
	}

	/** Lava within one block (3x3x3), built from cached lava flags. */
	boolean nearLava(int x, int y, int z) {
		int i = slot(x, y, z);
		int f = flagsAt(i, x, y, z);
		if ((f & NL_KNOWN) != 0) return (f & NL) != 0;
		boolean near = false;
		for (int dx = -1; dx <= 1 && !near; dx++) {
			for (int dz = -1; dz <= 1 && !near; dz++) {
				for (int dy = -1; dy <= 1 && !near; dy++) {
					near = is(x + dx, y + dy, z + dz, LAVA);
				}
			}
		}
		i = slot(x, y, z); // the table may have grown meanwhile
		flags[i] = (byte) ((flags[i] & 0xFF) | NL_KNOWN | (near ? NL : 0));
		return near;
	}

	/** {@link WorldModel#clearCost}, memoised. */
	double clearCost(int x, int y, int z) {
		int i = slot(x, y, z);
		float c = cost[i];
		if (Float.isNaN(c)) {
			double v = w.clearCost(x, y, z);
			c = v >= WorldModel.INF ? Float.POSITIVE_INFINITY : (float) v;
			cost[slot(x, y, z)] = c;
		}
		return c == Float.POSITIVE_INFINITY ? WorldModel.INF : c;
	}
}
