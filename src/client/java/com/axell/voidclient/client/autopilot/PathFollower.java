/* Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later. */
package com.axell.voidclient.client.autopilot;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Turns the A* cell path into smooth walking, the way a player walks: aim at a point a little ahead on the route
 * (pure pursuit) instead of at the middle of the next block, cut corners wherever the whole body (±0.3 blocks) can
 * walk the straight line, and look at the ground a few blocks ahead.
 *
 * <p>A 4-neighbour grid path to a diagonal goal is a staircase; following it cell by cell means a 90° turn every
 * block. With line of sight over the walkable cells the bot walks the diagonal straight, and because the pursuit point
 * slides along the route continuously (arc length from the player) the camera target never jumps.
 */
final class PathFollower {
	/** Pursuit distance along the route (blocks). */
	static final double LOOKAHEAD = 2.2;
	/** How many path steps ahead the line of sight is tested. */
	static final int MAX_CHAIN = 10;
	/** Distance (blocks) of the gaze point — where the eyes rest while walking. */
	static final double GAZE = 3.0;

	/**
	 * @param aim      where to walk / turn to (feet level)
	 * @param gaze     where to look (a point on the route ahead, knee height)
	 * @param chainLen straight distance to the aim (blocks) — sprint only on a long one
	 * @param aimIdx   path index of the step whose cell is aimed at, −1 for a fallback point
	 */
	record Plan(Vec3 aim, Vec3 gaze, double chainLen, int aimIdx) {
	}

	private PathFollower() {
	}

	static Vec3 center(BlockPos b) {
		return new Vec3(b.getX() + 0.5, b.getY(), b.getZ() + 0.5);
	}

	/**
	 * String pulling over the next {@link #MAX_CHAIN} plain-walk steps: aim at the furthest step cell that the body
	 * can reach in a straight line from where it is now. Earlier cells don't have to be visible (the line is walkable,
	 * that is all that matters). The previous aim is kept while it is still reachable (hysteresis), so the target
	 * doesn't flicker between two cells at the edge of visibility.
	 *
	 * @param stickyIdx the previous plan's aimIdx (or −1)
	 * @param needsWork true when a step still needs digging (it can't be walked through yet)
	 */
	static Plan plan(WorldModel w, List<PathFinder.Step> path, int idx, Vec3 pos, boolean onGround, int stickyIdx,
			Predicate<PathFinder.Step> needsWork) {
		PathFinder.Step st = path.get(idx);
		Vec3 cur = center(st.to());
		Vec3 gaze = gazePoint(path, idx, pos);
		if (st.type() != PathFinder.MoveType.WALK || !onGround || Math.abs(pos.y - st.to().getY()) > 0.6) {
			return new Plan(cur, gaze, dist2d(pos, cur), -1);
		}
		int y = st.to().getY();
		int end = idx; // last index of the plain-walk run at our height
		while (end + 1 < path.size() && end + 1 - idx < MAX_CHAIN) {
			PathFinder.Step n = path.get(end + 1);
			if (n.type() != PathFinder.MoveType.WALK || n.to().getY() != y || needsWork.test(n)) break;
			end++;
		}
		int far = -1;
		int from = stickyIdx >= idx && stickyIdx <= end
				&& corridorClear(w, pos.x, pos.z, center(path.get(stickyIdx).to()).x, center(path.get(stickyIdx).to()).z, y)
				? stickyIdx : idx;
		if (from != idx) far = from;
		for (int j = end; j >= from; j--) { // furthest first: one hit is enough
			if (j == far) break;
			Vec3 c = center(path.get(j).to());
			if (corridorClear(w, pos.x, pos.z, c.x, c.z, y)) {
				far = j;
				break;
			}
		}
		if (far < 0) {
			// nothing reachable in a straight line (we stand beside a wall corner): middle of our own cell first
			Vec3 own = center(st.from());
			double ox = own.x - pos.x, oz = own.z - pos.z;
			Vec3 aim = ox * ox + oz * oz > 0.09 ? own : cur;
			return new Plan(aim, gaze, 0.0, -1);
		}
		Vec3 aim = center(path.get(far).to());
		double farDist = dist2d(pos, aim);
		if (farDist < LOOKAHEAD && far < end) {
			// close to the aim cell: slide on along the route instead of slowing down onto it
			List<Vec3> pts = new ArrayList<>();
			for (int j = far; j <= end; j++) pts.add(center(path.get(j).to()));
			Vec3 slide = pointAlong(pos, pts, LOOKAHEAD);
			if (corridorClear(w, pos.x, pos.z, slide.x, slide.z, y)) aim = slide;
		}
		return new Plan(aim, gaze, farDist, far);
	}

	/** Point at knee height on the route about {@link #GAZE} blocks ahead (follows slopes up and down). */
	static Vec3 gazePoint(List<PathFinder.Step> path, int idx, Vec3 pos) {
		BlockPos last = path.get(idx).to();
		for (int k = idx; k < path.size() && k - idx < MAX_CHAIN; k++) {
			BlockPos b = path.get(k).to();
			last = b;
			double dx = b.getX() + 0.5 - pos.x, dz = b.getZ() + 0.5 - pos.z;
			if (dx * dx + dz * dz >= GAZE * GAZE) break;
		}
		return new Vec3(last.getX() + 0.5, last.getY() + 0.9, last.getZ() + 0.5);
	}

	/**
	 * Can the player's hitbox (0.6 × 0.6) walk the straight line a→b at feet level {@code y}: every cell under the
	 * swept body has room for feet and head, a floor, and no lava?
	 */
	static boolean corridorClear(WorldModel w, double ax, double az, double bx, double bz, int y) {
		double dx = bx - ax, dz = bz - az;
		double len = Math.sqrt(dx * dx + dz * dz);
		Set<Long> seen = new HashSet<>();
		int n = Math.max(1, (int) Math.ceil(len / 0.2));
		for (int i = 0; i <= n; i++) {
			double t = (double) i / n;
			double cx = ax + dx * t, cz = az + dz * t;
			// the hitbox is an axis-aligned square: its centre and four corners (a corner reaches √2·0.3 diagonally)
			for (int k = 0; k < 5; k++) {
				double ox = k == 0 ? 0.0 : (k == 1 || k == 2 ? HALF : -HALF);
				double oz = k == 0 ? 0.0 : (k == 1 || k == 3 ? HALF : -HALF);
				int x = Mth.floor(cx + ox), z = Mth.floor(cz + oz);
				if (!seen.add(BlockPos.asLong(x, y, z))) continue;
				if (!cellWalkable(w, x, y, z)) return false;
			}
		}
		return true;
	}

	/** Half the player's width plus a hair of margin. */
	private static final double HALF = 0.31;

	static boolean cellWalkable(WorldModel w, int x, int y, int z) {
		return w.isPassable(x, y, z) && w.isPassable(x, y + 1, z) && w.isStandable(x, y - 1, z)
				&& !w.isLava(x, y, z) && !w.isLava(x, y + 1, z) && !w.isLava(x, y - 1, z);
	}

	// ------------------------------------------------------------------ polyline geometry (horizontal)

	static double polylineLength(Vec3 start, List<Vec3> pts) {
		double total = 0.0;
		Vec3 prev = start;
		for (Vec3 c : pts) {
			total += dist2d(prev, c);
			prev = c;
		}
		return total;
	}

	/** The point at arc length {@code l} along start → pts[0] → pts[1]…; the last point when the line is shorter. */
	static Vec3 pointAlong(Vec3 start, List<Vec3> pts, double l) {
		Vec3 prev = start;
		for (Vec3 c : pts) {
			double seg = dist2d(prev, c);
			if (seg >= l && seg > 1.0E-9) {
				double t = l / seg;
				return new Vec3(prev.x + (c.x - prev.x) * t, c.y, prev.z + (c.z - prev.z) * t);
			}
			l -= seg;
			prev = c;
		}
		return pts.get(pts.size() - 1);
	}

	/** The last polyline vertex at arc length ≤ {@code l} (at least the first one). */
	static Vec3 lastVertexBefore(Vec3 start, List<Vec3> pts, double l) {
		Vec3 prev = start;
		Vec3 best = pts.get(0);
		for (Vec3 c : pts) {
			l -= dist2d(prev, c);
			if (l < 0.0) break;
			best = c;
			prev = c;
		}
		return best;
	}

	static double dist2d(Vec3 a, Vec3 b) {
		double dx = b.x - a.x, dz = b.z - a.z;
		return Math.sqrt(dx * dx + dz * dz);
	}

	/** CI: polyline geometry against known values (null = fine). */
	static String selfTest() {
		List<Vec3> pts = List.of(new Vec3(1, 0, 0), new Vec3(1, 0, 2));
		Vec3 s = Vec3.ZERO;
		if (Math.abs(polylineLength(s, pts) - 3.0) > 1.0E-9) return "polylineLength";
		Vec3 a = pointAlong(s, pts, 2.0);
		if (Math.abs(a.x - 1.0) > 1.0E-9 || Math.abs(a.z - 1.0) > 1.0E-9) return "pointAlong " + a;
		Vec3 b = pointAlong(s, pts, 0.5);
		if (Math.abs(b.x - 0.5) > 1.0E-9 || Math.abs(b.z) > 1.0E-9) return "pointAlong start " + b;
		if (pointAlong(s, pts, 9.0) != pts.get(1)) return "pointAlong end";
		if (lastVertexBefore(s, pts, 2.0) != pts.get(0)) return "lastVertexBefore";
		return null;
	}
}
