package at.tpollheimer.greenhousetool.integration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.function.IntUnaryOperator;

/** The steps of a layout switch, worked out from two crop grids. Pure: no game or Skyblocker classes. */
public final class LayoutPlan {
	/** One thing to do at a cell (x/z in the 10x10 grid, row = z + 1, column = x + 1). */
	public record Step(int x, int z, boolean remove, String crop) {
		public String where() {
			return "row " + (z + 1) + ", col " + (x + 1);
		}
	}

	/** The plan right now: steps to remove (in order), crops to plant (counted), and the next step. */
	public record Plan(List<Step> removes, Map<String, Integer> plants, int soil, Step next, boolean soilNext) {
		public boolean done() {
			return removes.isEmpty() && plants.isEmpty() && soil == 0;
		}
	}

	private LayoutPlan() {
	}

	/**
	 * The steps, same rules as Skyblocker's paste: -1 = don't care; 0 = must be empty (a mutation spot); otherwise that
	 * crop (the two mushrooms count as the same). Big crops fill all their cells in both grids, so touching cells of the
	 * same crop are counted as cells / footprint plants ({@code cellsOf}: footprint size of a crop id, 1 if unknown).
	 * Order: take out first (row by row), then soil, then plant.
	 */
	public static Plan of(int[][] current, int[][] target, int soil, IntFunction<String> names, IntUnaryOperator cellsOf) {
		boolean[][] out = new boolean[10][10], in = new boolean[10][10];
		for (int x = 0; x < 10; x++) {
			for (int z = 0; z < 10; z++) {
				int want = target[x][z], have = current[x][z];
				if (want == -1) continue;
				if (want == 0 ? have != 0 : have != want && !(isMushroom(have) && isMushroom(want))) {
					if (have != 0) out[x][z] = true;
					else in[x][z] = true;
				}
			}
		}
		List<Step> removes = new ArrayList<>();
		Map<String, Integer> plants = new LinkedHashMap<>();
		Step firstPlant = null;
		boolean[][] seenOut = new boolean[10][10], seenIn = new boolean[10][10];
		for (int z = 0; z < 10; z++) {
			for (int x = 0; x < 10; x++) {
				if (out[x][z] && !seenOut[x][z]) {
					int id = current[x][z];
					int n = group(current, out, seenOut, x, z, id);
					String name = names.apply(id);
					for (int k = 0; k < count(n, cellsOf.applyAsInt(id)); k++) removes.add(new Step(x, z, true, name));
				}
				if (in[x][z] && !seenIn[x][z]) {
					int id = target[x][z];
					int n = group(target, in, seenIn, x, z, id);
					String name = names.apply(id);
					plants.merge(name, count(n, cellsOf.applyAsInt(id)), Integer::sum);
					if (firstPlant == null) firstPlant = new Step(x, z, false, name);
				}
			}
		}
		Step next = !removes.isEmpty() ? removes.getFirst() : soil > 0 ? null : firstPlant;
		return new Plan(removes, plants, soil, next, removes.isEmpty() && soil > 0);
	}

	private static int count(int cells, int footprint) {
		return Math.max(1, (cells + Math.max(1, footprint) - 1) / Math.max(1, footprint));
	}

	/** Cells touching (x, z) with the same id that need the same action; marks them seen. */
	private static int group(int[][] grid, boolean[][] todo, boolean[][] seen, int x0, int z0, int id) {
		int n = 0;
		java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();
		queue.add(new int[] {x0, z0});
		seen[x0][z0] = true;
		while (!queue.isEmpty()) {
			int[] c = queue.poll();
			n++;
			int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
			for (int[] d : dirs) {
				int x = c[0] + d[0], z = c[1] + d[1];
				if (x < 0 || z < 0 || x > 9 || z > 9 || seen[x][z] || !todo[x][z] || !same(grid[x][z], id)) continue;
				seen[x][z] = true;
				queue.add(new int[] {x, z});
			}
		}
		return n;
	}

	private static boolean same(int a, int b) {
		return a == b || (isMushroom(a) && isMushroom(b));
	}

	private static boolean isMushroom(int id) {
		return id == 48 || id == 49;
	}

}
