package at.tpollheimer.greenhousetool.flow;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import at.tpollheimer.greenhousetool.data.Layout;

/**
 * How well what's on a plot fits a layout. Pure: no game classes. The layout may have been placed turned or mirrored
 * (Skyblocker's preview can be), so all eight ways are tried and the best one counts.
 * <ul>
 * <li>Each plant the layout has you place is there (same plant, same top-left cell) or missing.</li>
 * <li>A plant standing where the layout wants another plant, or in a target spot meant for a different mutation, is in
 * the way (take it out). So is a base crop on a cell the layout leaves empty.</li>
 * <li>A mutation that spawned on a cell the layout leaves empty is a stray: it happens, it hardly counts.</li>
 * <li>A target spot holding its mutation is filled.</li>
 * </ul>
 */
public final class PlotMatch {
	/** A plant on the plot: item id, top-left cell (row = z, col = x), footprint, stage. */
	public record Plant(String id, int row, int col, int size, int stage, int max, boolean mutation, boolean placed) {
		public boolean grown() {
			return placed || stage >= max;
		}
	}

	/** One way of fitting (transform 0..7: mirrored when ≥ 4, then turned right {@code t % 4} times). */
	public record Result(int transform, int inputs, int good, Map<String, Integer> missing, List<Plant> inTheWay, int stray, int targets,
			int filled, double score, List<Layout.Placement> placed) {
		/** Everything the layout has you place is there and nothing is in the way. */
		public boolean matches() {
			return missing.isEmpty() && inTheWay.isEmpty();
		}

		public int toPlant() {
			int n = 0;
			for (int v : missing.values()) n += v;
			return n;
		}
	}

	private PlotMatch() {
	}

	/**
	 * Which way to turn a layout so it fits what's already planted (0..7), or 0 when nothing on the plot speaks for
	 * one: empty, or no plant of the layout in its place either way.
	 */
	public static int turnFor(Layout layout, List<Plant> plants) {
		if (layout == null || plants.isEmpty()) return 0;
		Result r = best(layout, plants);
		return r.good() + r.filled() == 0 ? 0 : r.transform();
	}

	/**
	 * Which way a plot is turned (0..7), from everything its flow has: each way, every step's layout is laid over the
	 * plot (plants and ground) and the best step counts. One step alone can fit two ways: Buffies has the Jellybeans
	 * of the Chorus step, but they also fit mirrored; only the Chorus step tells which is right. {@code shown} breaks
	 * ties. {@code soil[x][z]}: ground block ids, or null.
	 */
	public static int turnFor(List<Layout> steps, Layout shown, List<Plant> plants, String[][] soil) {
		int turn = 0;
		double best = -1, bestShown = -1;
		for (int t = 0; t < 8; t++) {
			double fit = 0;
			for (Layout l : steps) if (l != null) fit = Math.max(fit, match(l, plants, t).score() + GROUND * groundFit(l, soil, t));
			double own = shown == null ? 0 : match(shown, plants, t).score() + GROUND * groundFit(shown, soil, t);
			if (fit > best + 1e-9 || (fit > best - 1e-9 && own > bestShown + 1e-9)) {
				turn = t;
				best = fit;
				bestShown = own;
			}
		}
		return turn;
	}

	/** How much the ground counts next to the plants: it stays when plants are harvested or chorus jumps. */
	private static final double GROUND = 0.5;

	/** Share of the layout's cells that already have the ground they need, 0..1. */
	static double groundFit(Layout layout, String[][] soil, int transform) {
		if (soil == null) return 0;
		int cells = 0, right = 0;
		for (Layout.Placement p : transform(layout.placements(), transform)) {
			String want = at.tpollheimer.greenhousetool.data.GameData.ground(p.itemId());
			for (int r = p.row(); r < Math.min(Layout.SIZE, p.row() + p.size()); r++) {
				for (int c = p.col(); c < Math.min(Layout.SIZE, p.col() + p.size()); c++) {
					cells++;
					if (want != null && soil[c][r] != null && want.equals(soil[c][r].replace("minecraft:", ""))) right++;
				}
			}
		}
		return cells == 0 ? 0 : right / (double) cells;
	}

	/** The best of the eight ways the layout can lie on the plot (the untransformed one wins ties). */
	public static Result best(Layout layout, List<Plant> plants) {
		Result best = null;
		for (int t = 0; t < 8; t++) {
			Result r = match(layout, plants, t);
			if (best == null || r.score() > best.score() + 1e-9) best = r;
		}
		return best;
	}

	public static Result match(Layout layout, List<Plant> plants, int transform) {
		List<Layout.Placement> placed = transform(layout.placements(), transform);
		Layout.Placement[][] cover = new Layout.Placement[Layout.SIZE][Layout.SIZE];
		for (Layout.Placement p : placed) {
			for (int dr = 0; dr < p.size(); dr++)
				for (int dc = 0; dc < p.size(); dc++)
					if (in(p.row() + dr, p.col() + dc)) cover[p.row() + dr][p.col() + dc] = p;
		}
		Plant[][] topLeft = new Plant[Layout.SIZE][Layout.SIZE];
		for (Plant q : plants) if (in(q.row(), q.col())) topLeft[q.row()][q.col()] = q;

		int inputs = 0, good = 0, targets = 0, filled = 0, stray = 0;
		Map<String, Integer> missing = new LinkedHashMap<>();
		for (Layout.Placement p : placed) {
			Plant q = topLeft[p.row()][p.col()];
			boolean there = q != null && same(q.id(), p.itemId());
			if (p.target()) {
				targets++;
				if (there) filled++;
			} else {
				inputs++;
				if (there) good++;
				else missing.merge(p.itemId(), 1, Integer::sum);
			}
		}
		List<Plant> inTheWay = new ArrayList<>();
		for (Plant q : plants) {
			if (!in(q.row(), q.col())) continue;
			Layout.Placement p = cover[q.row()][q.col()];
			if (p == null) {
				// An empty cell in the layout: a base crop was planted there, a mutation (usually) spawned there
				if (q.mutation()) stray++;
				else inTheWay.add(q);
			} else if (!(same(q.id(), p.itemId()) && p.row() == q.row() && p.col() == q.col())) {
				inTheWay.add(q);
			}
		}
		double num = good + 0.5 * filled;
		double den = inputs + 0.5 * filled + inTheWay.size() + 0.25 * stray;
		double score = den == 0 ? 1 : num / den;
		return new Result(transform, inputs, good, missing, inTheWay, stray, targets, filled, score, placed);
	}

	/** The placements turned and mirrored the same way the whole 10x10 grid would be. */
	public static List<Layout.Placement> transform(List<Layout.Placement> placements, int transform) {
		if (transform == 0) return placements;
		List<Layout.Placement> out = new ArrayList<>(placements.size());
		for (Layout.Placement p : placements) {
			int last = p.size() - 1;
			int[] a = cell(p.row(), p.col(), transform), b = cell(p.row() + last, p.col() + last, transform);
			out.add(new Layout.Placement(p.itemId(), p.target(), Math.min(a[0], b[0]), Math.min(a[1], b[1]), p.size()));
		}
		return out;
	}

	/** Where a cell ends up: mirrored left-right first (when {@code t ≥ 4}), then turned right {@code t % 4} times. */
	public static int[] cell(int row, int col, int t) {
		int r = row, c = col;
		if (t >= 4) c = Layout.SIZE - 1 - c;
		for (int i = 0; i < t % 4; i++) {
			int nr = c, nc = Layout.SIZE - 1 - r;
			r = nr;
			c = nc;
		}
		return new int[] {r, c};
	}

	/** Same plant for a layout: the two mushrooms stand in for each other (Skyblocker's paste does the same). */
	static boolean same(String a, String b) {
		return a.equals(b) || (mushroom(a) && mushroom(b));
	}

	private static boolean mushroom(String id) {
		return id.equals("red_mushroom") || id.equals("brown_mushroom");
	}

	private static boolean in(int row, int col) {
		return row >= 0 && col >= 0 && row < Layout.SIZE && col < Layout.SIZE;
	}
}
