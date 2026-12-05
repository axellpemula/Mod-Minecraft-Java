package com.axell.voidclient.client.autopilot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

import net.minecraft.util.math.BlockPos;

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
		if (finished) return true;
		for (int i = 0; i < budget; i++) {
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

	/** Feet position from which the ore can be mined (adjacent at feet/head height, above head, or below feet). */
	boolean isGoal(int x, int y, int z) {
		int ox = ore.getX(), oy = ore.getY(), oz = ore.getZ();
		int adx = Math.abs(ox - x), adz = Math.abs(oz - z);
		if (adx + adz == 1 && (oy == y || oy == y + 1)) return true;
		if (ox == x && oz == z && oy == y + 2) return true;
		if (ox == x && oz == z && oy == y - 1) {
			// mining the block we stand on: only if we would land safely one block lower
			return w.isStandable(x, y - 2, z) && !w.nearLava(x, y - 1, z);
		}
		return false;
	}

	static boolean isGoalFor(BlockPos ore, BlockPos feet) {
		int adx = Math.abs(ore.getX() - feet.getX()), adz = Math.abs(ore.getZ() - feet.getZ());
		int dy = ore.getY() - feet.getY();
		if (adx + adz == 1 && (dy == 0 || dy == 1)) return true;
		return adx + adz == 0 && (dy == 2 || dy == -1);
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
		if (avoid.contains(BlockPos.asLong(x, y, z))) return;
		Node n = node(x, y, z);
		if (n.closed) return;
		double g = from.g + cost;
		if (g < n.g) {
			n.g = g;
			n.h = heuristic(x, y, z);
			n.f = g + n.h * HEURISTIC_WEIGHT;
			n.parent = from;
			n.type = type;
			n.dx = dx;
			n.dz = dz;
			n.bridges = from.bridges + (type == MoveType.BRIDGE || type == MoveType.PILLAR ? 1 : 0);
			open.add(n);
		}
	}

	private double cell(int x, int y, int z) {
		if (avoid.contains(BlockPos.asLong(x, y, z))) return WorldModel.INF;
		return w.clearCost(x, y, z);
	}

	/** Our floor is real, or a block the plan already placed (bridge / pillar). */
	private boolean hasFloor(Node n) {
		return n.type == MoveType.BRIDGE || n.type == MoveType.PILLAR || w.isStandable(n.x, n.y - 1, n.z);
	}

	private void expand(Node n) {
		int x = n.x, y = n.y, z = n.z;

		// --- DIG_DOWN: mine the block we stand on, only when we land on a real floor one block lower
		if (n.type != MoveType.PILLAR && !w.isPassable(x, y - 1, z) && w.isStandable(x, y - 2, z)
				&& !w.isLava(x, y - 2, z) && !w.isLava(x, y - 3, z) && !w.nearLava(x, y - 1, z) && w.inWorld(y - 1)) {
			double c = cell(x, y - 1, z);
			if (c < WorldModel.INF) {
				relax(n, x, y - 1, z, WALK_COST + c, MoveType.DIG_DOWN, 0, 0);
			}
		}

		// --- PILLAR: jump and place a block under our feet → one block higher, same column
		if (bridgeBudget > 0 && n.bridges < bridgeBudget && n.type != MoveType.FALL && hasFloor(n)
				&& !w.isWater(x, y, z) && w.inWorld(y + 2) && !w.isLava(x, y + 2, z) && !w.isLava(x, y + 3, z)) {
			double head = cell(x, y + 2, z);
			if (head < WorldModel.INF) {
				relax(n, x, y + 1, z, JUMP_COST + PILLAR_COST + head, MoveType.PILLAR, 0, 0);
			}
		}
		for (int[] d : DIRS) {
			int cx = x + d[0], cz = z + d[1];
			double lavaPen = 0.0;

			// --- ASCEND: jump onto the block in front (it must stay as our new floor)
			if (w.isStandable(cx, y, cz)) {
				double c = cell(x, y + 2, z) + cell(cx, y + 1, cz) + cell(cx, y + 2, cz);
				if (c < WorldModel.INF) {
					if (w.nearLava(cx, y + 1, cz)) lavaPen = LAVA_NEAR_PENALTY;
					relax(n, cx, y + 1, cz, WALK_COST + JUMP_COST + c + lavaPen, MoveType.ASCEND, d[0], d[1]);
				}
			}

			// body cells in front at our current height (shared by WALK / DESCEND / FALL)
			double upper = cell(cx, y + 1, cz);
			if (!(upper < WorldModel.INF)) continue;
			double lower = cell(cx, y, cz);
			if (!(lower < WorldModel.INF)) continue;
			double body = upper + lower;

			// --- WALK: same level
			if (w.isStandable(cx, y - 1, cz)) {
				lavaPen = w.nearLava(cx, y, cz) ? LAVA_NEAR_PENALTY : 0.0;
				relax(n, cx, y, cz, WALK_COST + body + lavaPen, MoveType.WALK, d[0], d[1]);
				continue;
			}

			// --- BRIDGE: place a floor block over a gap / lava and walk onto it
			if (bridgeBudget > 0 && n.bridges < bridgeBudget && n.type != MoveType.FALL
					&& hasFloor(n)
					&& w.isBridgeable(cx, y - 1, cz) && !w.isLava(cx, y, cz) && !w.isLava(cx, y + 1, cz)) {
				double pen = w.isLava(cx, y - 1, cz) ? 10.0 : 0.0;
				if (w.nearLava(cx, y, cz)) pen += LAVA_NEAR_PENALTY * 0.5;
				relax(n, cx, y, cz, WALK_COST + BRIDGE_COST + body + pen, MoveType.BRIDGE, d[0], d[1]);
			}

			// --- DESCEND one block (dig the step if needed => staircase down)
			if (w.isStandable(cx, y - 2, cz)) {
				double c = cell(cx, y - 1, cz);
				if (c < WorldModel.INF) {
					lavaPen = w.nearLava(cx, y - 1, cz) ? LAVA_NEAR_PENALTY : 0.0;
					relax(n, cx, y - 1, cz, WALK_COST + 1.5 + body + c + lavaPen, MoveType.DESCEND, d[0], d[1]);
				}
				continue;
			}

			// --- FALL 2..3 blocks through open air (never dig a shaft)
			if (!w.isPassable(cx, y - 1, cz)) continue;
			for (int k = 2; k <= 3; k++) {
				int fy = y - k;
				if (!w.isPassable(cx, fy, cz)) break;
				if (w.isLava(cx, fy, cz) || w.isLava(cx, fy - 1, cz)) break;
				boolean landWater = w.isWater(cx, fy, cz);
				if (w.isStandable(cx, fy - 1, cz) || landWater) {
					lavaPen = w.nearLava(cx, fy, cz) ? LAVA_NEAR_PENALTY : 0.0;
					relax(n, cx, fy, cz, WALK_COST + k * 2.0 + body + lavaPen, MoveType.FALL, d[0], d[1]);
					break;
				}
			}
		}
	}
}
