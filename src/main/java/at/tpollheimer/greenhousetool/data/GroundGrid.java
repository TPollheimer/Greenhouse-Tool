package at.tpollheimer.greenhousetool.data;

/**
 * Which ground block each greenhouse cell needs for a layout, in Skyblocker's orientation: indexed {@code [x][z]}
 * from the north-west corner, layout columns along +x and rows along +z (see Skyblocker's SkyShardsLayout).
 * Rotating and mirroring use Skyblocker's formulas, so the grid can follow its preview.
 */
public final class GroundGrid {
	public static final int SIZE = Layout.SIZE;

	/** Ground block id per cell, or null where the layout places nothing. */
	public final String[][] ground;
	/** -1 nothing, 0 mutation spot (target), 1 planted crop: the same shape as Skyblocker's target grid. */
	public final int[][] kind;

	private GroundGrid(String[][] ground, int[][] kind) {
		this.ground = ground;
		this.kind = kind;
	}

	public static GroundGrid of(Layout layout) {
		String[][] ground = new String[SIZE][SIZE];
		int[][] kind = new int[SIZE][SIZE];
		for (int row = 0; row < SIZE; row++) {
			for (int col = 0; col < SIZE; col++) {
				Layout.Placement p = layout.at(row, col);
				if (p == null) {
					kind[col][row] = -1;
					continue;
				}
				kind[col][row] = p.target() ? 0 : 1;
				ground[col][row] = GameData.ground(p.itemId());
			}
		}
		return new GroundGrid(ground, kind);
	}

	/** Skyblocker's "rotate right": new[9 - z][x] = old[x][z]. */
	public GroundGrid rotateRight() {
		String[][] g = new String[SIZE][SIZE];
		int[][] k = new int[SIZE][SIZE];
		for (int x = 0; x < SIZE; x++) {
			for (int z = 0; z < SIZE; z++) {
				g[SIZE - 1 - z][x] = ground[x][z];
				k[SIZE - 1 - z][x] = kind[x][z];
			}
		}
		return new GroundGrid(g, k);
	}

	/** Skyblocker's "mirror": new[9 - x][z] = old[x][z]. */
	public GroundGrid mirror() {
		String[][] g = new String[SIZE][SIZE];
		int[][] k = new int[SIZE][SIZE];
		for (int x = 0; x < SIZE; x++) {
			for (int z = 0; z < SIZE; z++) {
				g[SIZE - 1 - x][z] = ground[x][z];
				k[SIZE - 1 - x][z] = kind[x][z];
			}
		}
		return new GroundGrid(g, k);
	}

	/** Mirror first (if {@code mirrored}), then turn right {@code turns} times: how Hologram replays a paste. */
	public GroundGrid transformed(int turns, boolean mirrored) {
		GroundGrid g = mirrored ? mirror() : this;
		for (int i = 0; i < Math.floorMod(turns, 4); i++) g = g.rotateRight();
		return g;
	}

	/**
	 * The orientation of this layout that matches Skyblocker's target grid (cells -1 empty, 0 mutation spot,
	 * otherwise a crop), trying the expected one first. Null if none matches (a different layout is pasted).
	 */
	public GroundGrid matching(int[][] skyblockerTarget, int turns, boolean mirrored) {
		GroundGrid expected = transformed(turns, mirrored);
		if (expected.sameShape(skyblockerTarget)) return expected;
		for (int m = 0; m < 2; m++) {
			for (int t = 0; t < 4; t++) {
				GroundGrid g = transformed(t, m == 1);
				if (g.sameShape(skyblockerTarget)) return g;
			}
		}
		return null;
	}

	private boolean sameShape(int[][] target) {
		if (target == null || target.length != SIZE) return false;
		for (int x = 0; x < SIZE; x++) {
			if (target[x] == null || target[x].length != SIZE) return false;
			for (int z = 0; z < SIZE; z++) {
				int t = target[x][z] < 0 ? -1 : target[x][z] == 0 ? 0 : 1;
				if (t != kind[x][z]) return false;
			}
		}
		return true;
	}
}
