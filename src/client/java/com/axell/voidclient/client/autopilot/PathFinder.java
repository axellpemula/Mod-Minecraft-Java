package com.axell.voidclient.client.autopilot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;

/**
 * Incremental weighted A* over "feet positions". Moves can walk, jump up one block, drop
 * down (up to 3 blocks), dig through blocks (cost = estimated break time) and, when the bot
 * carries junk blocks, bridge over gaps or lava by placing a floor block, or tower straight up
 * (jump + place a block under its feet) to climb out of pits / onto 2+ block ledges or up to
 * ores high on cave walls. It can also mine the block under its feet when a safe floor is
 * directly below (how players take a pillar back down). The search is
 * spread over several ticks ({@link #step(int)}) so it never freezes the game.
 *
 * <p>Costs are expressed in game ticks so digging and walking are directly comparable.
 */
final class PathFinder {
	enum MoveType { WALK, ASCEND, DESCEND, FALL, BRIDGE, PILLAR, DIG_DOWN }

	static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

	static final double WALK_COST = 4.6;
	static final double JUMP_COST = 6.0;
	static final double LAVA_NEAR_PENALTY = 30.0;
	static final double HEURISTIC_WEIGHT = 1.35;
	static final double BRIDGE_COST = 14.0;
	static final double PILLAR_COST = 12.0;
	static final int MAX_BRIDGE = 10;
	/**
	 * Tie-breaker (per block of distance from the straight start→goal line). On a 4-neighbour grid every monotone path
	 * to a diagonal goal costs the same; without it A* returns an "L" (all of x, then all of z). With it the cheapest
	 * of the equal paths is the staircase hugging the diagonal, which the path follower then walks as a straight line.
	 */
	static final double LINE_TIE = 0.4;
	/** A lateral drop of this many blocks or more makes a cell a cliff edge (a knockback from a fatal fall). */
	static final int CLIFF_DROP = 4;
	/** Per-step cost of walking beside a {@link #CLIFF_DROP}-block drop: one block of detour is cheaper. */
	static final double EDGE_PENALTY = 7.0;

	/** One step of a finished path. {@code to} is the feet position after the move. */
	record Step(BlockPos from, BlockPos to, MoveType type, int dx, int dz) {
	}

	static final class Node {
		final int x, y, z;
		double g, f, h;
		Node parent;
		MoveType type;
		int dx, dz;
		int bridges;
		boolean closed;

		Node(int x, int y, int z) {
			this.x = x;
			this.y = y;
			this.z = z;
		}
	}

	private final WorldModel w;
	private final PlanCache cache;
	private final BlockPos start;
	private final BlockPos ore;
	private final int maxRange;
	private final Set<Long> avoid;
	private final Map<Long, Node> nodes = new HashMap<>();
	private final PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> Double.compare(a.f, b.f));
	private final int maxNodes;
	private int bridgeBudget;
	private Node best;
	private Node goal;
	private boolean finished;
	private int expanded;

	PathFinder(WorldModel w, BlockPos start, BlockPos ore, int maxRange, int maxNodes, Set<Long> avoid) {
		this.w = w;
		this.cache = new PlanCache(w);
		this.start = start;
		this.ore = ore;
		this.maxRange = maxRange;
		this.maxNodes = maxNodes;
		this.avoid = avoid;
		Node s = node(start.getX(), start.getY(), start.getZ());
		s.g = 0;
		s.h = heuristic(s.x, s.y, s.z);
		s.f = s.h * HEURISTIC_WEIGHT;
		open.add(s);
		best = s;
	}

	/** How many floor blocks the planner may place along the route (0 = no bridging). */
	PathFinder withBridgeBlocks(int blocks) {
		this.bridgeBudget = Math.min(MAX_BRIDGE, Math.max(0, blocks - 2)); // keep 2 for emergencies
		return this;
	}

	boolean isFinished() {
		return finished;
	}

	boolean foundGoal() {
		return goal != null;
	}

	int expandedCount() {
		return expanded;
	}

	/** Runs up to {@code budget} node expansions. Returns true when the search has ended. */
	boolean step(int budget) {
		return step(budget, Long.MAX_VALUE);
	}

	/**
	 * Runs node expansions until {@code budget} expansions or {@code nanos} of time are used up
	 * (whichever comes first), so planning never eats a whole frame. Returns true when done.
	 */
	boolean step(int budget, long nanos) {
		if (finished) return true;
		long deadline = nanos == Long.MAX_VALUE ? Long.MAX_VALUE : System.nanoTime() + nanos;
		for (int i = 0; i < budget; i++) {
			if ((i & 31) == 31 && System.nanoTime() > deadline) return false;
			Node cur = open.poll();
			if (cur == null) {
				finished = true;
				return true;
			}
			if (cur.closed) continue;
			cur.closed = true;
			expanded++;
			if (cur.h < best.h) best = cur;
			if (isGoal(cur.x, cur.y, cur.z)) {
				goal = cur;
				finished = true;
				return true;
			}
			if (expanded >= maxNodes) {
				finished = true;
				return true;
			}
			expand(cur);
		}
		return false;
	}

	/** Full path to the goal, or the most promising partial path if the search ran out of budget. */
	List<Step> buildPath(boolean allowPartial) {
		Node end = goal;
		if (end == null) {
			if (!allowPartial || best == null || best.parent == null) return List.of();
			// only accept partial paths that make real progress
			double startH = heuristic(start.getX(), start.getY(), start.getZ());
			if (best.h > startH - 6.0) return List.of();
			end = best;
		}
		List<Step> steps = new ArrayList<>();
		Node n = end;
		while (n.parent != null) {
			Node p = n.parent;
			steps.add(new Step(new BlockPos(p.x, p.y, p.z), new BlockPos(n.x, n.y, n.z), n.type, n.dx, n.dz));
			n = p;
		}
		Collections.reverse(steps);
		return steps;
	}

	// ------------------------------------------------------------------ goal

	/**
	 * Feet position from which the ore can be mined: adjacent at feet/head height, above head or below feet —
	 * or a few blocks away with a clear line to it (mining range), so the bot does not walk right up to the face
	 * when it can already reach it.
	 */
	boolean isGoal(int x, int y, int z) {
		int ox = ore.getX(), oy = ore.getY(), oz = ore.getZ();
		int adx = Math.abs(ox - x), adz = Math.abs(oz - z);
		if (adx + adz == 1 && (oy == y || oy == y + 1)) return true;
		if (ox == x && oz == z && oy == y + 2) return true;
		if (ox == x && oz == z && oy == y - 1) {
			// mining the block we stand on: only if we would land safely one block lower
			return stand(x, y - 2, z) && !cache.nearLava(x, y - 1, z);
		}
		// never relax the "ore under our feet" case: standing on it while mining needs the safe-landing check above
		if (adx + adz == 0 && oy == y - 1) return false;
		return inMiningRange(w, ore, x, y, z);
	}

	static boolean isGoalFor(WorldModel w, BlockPos ore, BlockPos feet) {
		int adx = Math.abs(ore.getX() - feet.getX()), adz = Math.abs(ore.getZ() - feet.getZ());
		int dy = ore.getY() - feet.getY();
		if (adx + adz == 1 && (dy == 0 || dy == 1)) return true;
		if (adx + adz == 0 && (dy == 2 || dy == -1)) return true;
		return inMiningRange(w, ore, feet.getX(), feet.getY(), feet.getZ());
	}

	/**
	 * The eye at this feet cell can reach the ore: within block interaction range and the straight line to its
	 * centre passes only through open cells (the ore itself excluded). Half-block samples, so a one-block wall
	 * cannot slip between them.
	 */
	private static boolean inMiningRange(WorldModel w, BlockPos ore, int x, int y, int z) {
		double ex = x + 0.5, ey = y + 1.62, ez = z + 0.5;
		double dx = ore.getX() + 0.5 - ex, dy = ore.getY() + 0.5 - ey, dz = ore.getZ() + 0.5 - ez;
		double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (len > 4.2 || len < 1.0E-6) return false;
		int steps = (int) Math.ceil(len * 2.0);
		for (int i = 1; i < steps; i++) {
			double t = i / (double) steps;
			int cx = Mth.floor(ex + dx * t), cy = Mth.floor(ey + dy * t), cz = Mth.floor(ez + dz * t);
			if (cx == ore.getX() && cy == ore.getY() && cz == ore.getZ()) continue;
			if (!w.isPassable(cx, cy, cz)) return false;
		}
		return true;
	}

	/** Horizontal distance (blocks) of a cell from the straight line start → ore. */
	private double offLine(int x, int z) {
		double lx = ore.getX() - start.getX(), lz = ore.getZ() - start.getZ();
		double len = Math.sqrt(lx * lx + lz * lz);
		if (len < 1.0E-6) return 0.0;
		return Math.abs((x - start.getX()) * lz - (z - start.getZ()) * lx) / len;
	}

	private double heuristic(int x, int y, int z) {
		double dx = Math.abs(ore.getX() - x);
		double dz = Math.abs(ore.getZ() - z);
		double dy = ore.getY() - y;
		double horiz = Math.max(0.0, dx + dz - 1.0);
		double vert = dy > 0 ? Math.max(0.0, dy - 1.0) * 5.5 : -dy * 3.0;
		return horiz * WALK_COST + vert;
	}

	// ------------------------------------------------------------------ expansion

	private Node node(int x, int y, int z) {
		long k = BlockPos.asLong(x, y, z);
		Node n = nodes.get(k);
		if (n == null) {
			n = new Node(x, y, z);
			n.g = Double.POSITIVE_INFINITY;
			nodes.put(k, n);
		}
		return n;
	}

	private void relax(Node from, int x, int y, int z, double cost, MoveType type, int dx, int dz) {
		if (!(cost < WorldModel.INF)) return;
		if (Math.abs(x - start.getX()) > maxRange || Math.abs(z - start.getZ()) > maxRange
				|| Math.abs(y - start.getY()) > maxRange) return;
		if (!w.inWorld(y) || !w.inWorld(y + 1)) return;
		if (!avoid.isEmpty() && avoid.contains(BlockPos.asLong(x, y, z))) return;
		Node n = node(x, y, z);
		if (n.closed) return;
		double g = from.g + cost;
		if (g < n.g) {
			n.g = g;
			n.h = heuristic(x, y, z);
			n.f = g + n.h * HEURISTIC_WEIGHT + offLine(x, z) * LINE_TIE;
			n.parent = from;
			n.type = type;
			n.dx = dx;
			n.dz = dz;
			n.bridges = from.bridges + (type == MoveType.BRIDGE || type == MoveType.PILLAR ? 1 : 0);
			open.add(n);
		}
	}

	private double cell(int x, int y, int z) {
		if (!avoid.isEmpty() && avoid.contains(BlockPos.asLong(x, y, z))) return WorldModel.INF;
		return cache.clearCost(x, y, z);
	}

	// cached world questions (one world read per block per search)
	private boolean pass(int x, int y, int z) {
		return cache.is(x, y, z, PlanCache.PASS);
	}

	private boolean stand(int x, int y, int z) {
		return cache.is(x, y, z, PlanCache.STAND);
	}

	private boolean lava(int x, int y, int z) {
		return cache.is(x, y, z, PlanCache.LAVA);
	}

	private boolean water(int x, int y, int z) {
		return cache.is(x, y, z, PlanCache.WATER);
	}

	/** Our floor is real, or a block the plan already placed (bridge / pillar). */
	private boolean hasFloor(Node n) {
		return n.type == MoveType.BRIDGE || n.type == MoveType.PILLAR || stand(n.x, n.y - 1, n.z);
	}

	private void expand(Node n) {
		int x = n.x, y = n.y, z = n.z;

		// --- DIG_DOWN: mine the block we stand on, only when we land on a real floor one block lower
		if (n.type != MoveType.PILLAR && !pass(x, y - 1, z) && stand(x, y - 2, z)
				&& !lava(x, y - 2, z) && !lava(x, y - 3, z) && !cache.nearLava(x, y - 1, z) && w.inWorld(y - 1)) {
			double c = cell(x, y - 1, z);
			if (c < WorldModel.INF) {
				relax(n, x, y - 1, z, WALK_COST + c, MoveType.DIG_DOWN, 0, 0);
			}
		}

		// --- PILLAR: jump and place a block under our feet → one block higher, same column
		if (bridgeBudget > 0 && n.bridges < bridgeBudget && n.type != MoveType.FALL && hasFloor(n)
				&& !water(x, y, z) && w.inWorld(y + 2) && !lava(x, y + 2, z) && !lava(x, y + 3, z)) {
			double head = cell(x, y + 2, z);
			if (head < WorldModel.INF) {
				relax(n, x, y + 1, z, JUMP_COST + PILLAR_COST + head, MoveType.PILLAR, 0, 0);
			}
		}
		for (int[] d : DIRS) {
			int cx = x + d[0], cz = z + d[1];
			double lavaPen = 0.0;

			// --- ASCEND: jump onto the block in front (it must stay as our new floor)
			if (stand(cx, y, cz)) {
				double c = cell(x, y + 2, z) + cell(cx, y + 1, cz) + cell(cx, y + 2, cz);
				if (c < WorldModel.INF) {
					if (cache.nearLava(cx, y + 1, cz)) lavaPen = LAVA_NEAR_PENALTY;
					double edgePen = byCliff(w, cx, y + 1, cz) ? EDGE_PENALTY : 0.0;
					relax(n, cx, y + 1, cz, WALK_COST + JUMP_COST + c + lavaPen + edgePen, MoveType.ASCEND, d[0], d[1]);
				}
			}

			// body cells in front at our current height (shared by WALK / DESCEND / FALL)
			double upper = cell(cx, y + 1, cz);
			if (!(upper < WorldModel.INF)) continue;
			double lower = cell(cx, y, cz);
			if (!(lower < WorldModel.INF)) continue;
			double body = upper + lower;

			// --- WALK: same level
			if (stand(cx, y - 1, cz)) {
				lavaPen = cache.nearLava(cx, y, cz) ? LAVA_NEAR_PENALTY : 0.0;
				double edgePen = byCliff(w, cx, y, cz) ? EDGE_PENALTY : 0.0;
				relax(n, cx, y, cz, WALK_COST + body + lavaPen + edgePen, MoveType.WALK, d[0], d[1]);
				continue;
			}

			// --- BRIDGE: place a floor block over a gap / lava and walk onto it
			if (bridgeBudget > 0 && n.bridges < bridgeBudget && n.type != MoveType.FALL
					&& hasFloor(n)
					&& cache.is(cx, y - 1, cz, PlanCache.BRIDGE) && !lava(cx, y, cz) && !lava(cx, y + 1, cz)) {
				double pen = lava(cx, y - 1, cz) ? 10.0 : 0.0;
				if (cache.nearLava(cx, y, cz)) pen += LAVA_NEAR_PENALTY * 0.5;
				relax(n, cx, y, cz, WALK_COST + BRIDGE_COST + body + pen, MoveType.BRIDGE, d[0], d[1]);
			}

			// --- DESCEND one block (dig the step if needed => staircase down)
			if (stand(cx, y - 2, cz)) {
				double c = cell(cx, y - 1, cz);
				if (c < WorldModel.INF) {
					lavaPen = cache.nearLava(cx, y - 1, cz) ? LAVA_NEAR_PENALTY : 0.0;
					double edgePen = byCliff(w, cx, y - 1, cz) ? EDGE_PENALTY : 0.0;
					relax(n, cx, y - 1, cz, WALK_COST + 1.5 + body + c + lavaPen + edgePen, MoveType.DESCEND, d[0], d[1]);
				}
				continue;
			}

			// --- FALL 2..3 blocks through open air (never dig a shaft)
			if (!pass(cx, y - 1, cz)) continue;
			for (int k = 2; k <= 3; k++) {
				int fy = y - k;
				if (!pass(cx, fy, cz)) break;
				if (lava(cx, fy, cz) || lava(cx, fy - 1, cz)) break;
				boolean landWater = water(cx, fy, cz);
				if (stand(cx, fy - 1, cz) || landWater) {
					lavaPen = cache.nearLava(cx, fy, cz) ? LAVA_NEAR_PENALTY : 0.0;
					relax(n, cx, fy, cz, WALK_COST + k * 2.0 + body + lavaPen, MoveType.FALL, d[0], d[1]);
					break;
				}
			}
		}
	}

	// ------------------------------------------------------------------ hazard evaluation

	/**
	 * True when a lateral neighbour of the feet cell {@code (x, y, z)} drops {@link #CLIFF_DROP} blocks or more —
	 * standing there means hugging a cliff edge, one knockback away from a fatal fall. Pure predicate: the
	 * planner uses it as a per-step hazard cost and the CI self-test uses it to count edge steps in a route.
	 */
	static boolean byCliff(WorldModel w, int x, int y, int z) {
		for (int[] d : DIRS) {
			int nx = x + d[0], nz = z + d[1];
			if (!w.isPassable(nx, y, nz)) continue; // wall at our height: nothing to fall off there
			int floor = Integer.MIN_VALUE;
			for (int k = 1; k <= 5; k++) {
				int fy = y - k;
				if (!w.inWorld(fy)) break;
				if (w.isStandable(nx, fy, nz)) {
					floor = fy;
					break;
				}
				if (!w.isPassable(nx, fy, nz)) break; // solid mid-column: a pillar, not a drop
			}
			if (floor == Integer.MIN_VALUE) return true; // no floor within 5: deep pit right beside us
			if ((y - 1) - floor >= CLIFF_DROP) return true;
		}
		return false;
	}

	/**
	 * CI self-test: digs a 6-deep pit across the direct line between a start and a goal marker, runs a full
	 * search over it and reports the route it picked — {@code edge} counts how many steps hug the pit rim.
	 * Without hazard costs the planner takes the shorter rim route (edge &gt; 0); with them on it detours one
	 * block wider (edge = 0). Returns {@code "FAIL …"} only when the fixture itself is broken.
	 */
	static String hazardSelfTest(ClientLevel level, LocalPlayer player) {
		int ground = Integer.MIN_VALUE;
		for (int y = 32; y > -80; y--) {
			if (!level.getBlockState(new BlockPos(0, y, -49)).isAir()) {
				ground = y + 1;
				break;
			}
		}
		if (ground == Integer.MIN_VALUE) return "FAIL no ground under the fixture";
		int g = ground;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		// clear the workspace above the surface
		for (int x = -2; x <= 16; x++) {
			for (int z = -50; z <= -33; z++) {
				for (int y = g; y <= g + 3; y++) {
					level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
				}
			}
		}
		// the pit: 6 deep, cutting the direct start→goal line (no floor within FALL reach, so it is impassable)
		for (int x = 0; x <= 14; x++) {
			for (int z = -45; z <= -37; z++) {
				for (int y = g - 6; y <= g - 1; y++) {
					level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
				}
			}
		}
		// goal marker: plain stone (the ore scanner ignores it), standing at feet level north of the pit
		level.setBlock(pos.set(7, g, -34), Blocks.STONE.defaultBlockState(), 2);

		WorldModel model = new WorldModel(level, player);
		BlockPos start = new BlockPos(7, g, -49);
		BlockPos ore = new BlockPos(7, g, -34);
		PathFinder pf = new PathFinder(model, start, ore, 64, 8000, Set.of());
		while (!pf.step(500)) {
			// bounded by maxNodes: the loop always terminates
		}
		if (!pf.foundGoal()) return "FAIL no path (expanded=" + pf.expandedCount() + ")";
		List<Step> steps = pf.buildPath(false);
		if (steps.isEmpty()) return "FAIL empty path";
		double walked = 0.0;
		int edge = 0;
		BlockPos prev = start;
		for (Step s : steps) {
			BlockPos to = s.to();
			walked += Math.hypot(to.getX() - prev.getX(), to.getZ() - prev.getZ());
			if (byCliff(model, to.getX(), to.getY(), to.getZ())) edge++;
			prev = to;
		}
		double walked10 = Math.round(walked * 10.0) / 10.0;
		return "ok steps=" + steps.size() + " walked=" + walked10 + "m edge=" + edge;
	}
}
