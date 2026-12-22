package at.tpollheimer.greenhousetool.plants;

import java.util.ArrayList;
import java.util.List;

/**
 * Teleporting Chorus Fruit, for the next growth-stage tick (rules from MagicAddons, GPL-3.0): every growing chorus
 * jumps to a random free tile. When there are more jumping chorus than free tiles, each one left over lands on a
 * random occupied tile (another plant, a ripe chorus or a dead plant) and destroys it. A tile freed by a jumping
 * chorus doesn't count as free in that same tick.
 * <p>
 * For one tick the chance is exact: with m chorus left over, o occupied tiles and p of them your plants, nothing of
 * yours is lost with probability C(o − p, m) / C(o, m).
 */
public final class ChorusRisk {
	public enum Tile {
		EMPTY, PLANT, RIPE, DEAD, YOUNG
	}

	/** One step of the break order: harvest a ripe chorus or break a young one at (x, z); the chance after it. */
	public record Step(int x, int z, boolean harvestRipe, int stage, double chanceAfter) {
	}

	private ChorusRisk() {
	}

	/** Chance to lose at least one plant at the next tick. */
	public static double nextTick(int free, int young, int occupied, int plants) {
		int left = young - free;
		if (left <= 0 || plants <= 0) return 0;
		if (left > occupied - plants) return 1;
		// C(o − p, m) / C(o, m) = Π (o − p − i) / (o − i)
		double safe = 1;
		for (int i = 0; i < left; i++) safe *= (double) (occupied - plants - i) / (occupied - i);
		return 1 - safe;
	}

	/** Chance for a 10x10 grid given as tiles[x][z]. */
	public static double nextTick(Tile[][] tiles) {
		int free = 0, young = 0, occupied = 0, plants = 0;
		for (Tile[] col : tiles) {
			for (Tile t : col) {
				switch (t) {
					case EMPTY -> free++;
					case YOUNG -> young++;
					case PLANT -> {
						occupied++;
						plants++;
					}
					case RIPE, DEAD -> occupied++;
				}
			}
		}
		return nextTick(free, young, occupied, plants);
	}

	/**
	 * Which chorus to harvest or break, in order, to get the chance at or under {@code tolerance}: each step takes
	 * whatever lowers the chance most; on a tie a ripe one is harvested (it drops something) before a young one is
	 * broken, and of young ones the youngest goes first. {@code stages[x][z]} is the chorus' stage (young ones).
	 */
	public static List<Step> breakOrder(Tile[][] tiles, int[][] stages, double tolerance) {
		Tile[][] t = new Tile[tiles.length][];
		for (int i = 0; i < tiles.length; i++) t[i] = tiles[i].clone();
		List<Step> out = new ArrayList<>();
		double chance = nextTick(t);
		while (chance > tolerance) {
			int bx = -1, bz = -1;
			double best = Double.MAX_VALUE;
			boolean bestRipe = false;
			int bestStage = Integer.MAX_VALUE;
			for (int x = 0; x < t.length; x++) {
				for (int z = 0; z < t[x].length; z++) {
					if (t[x][z] != Tile.RIPE && t[x][z] != Tile.YOUNG) continue;
					Tile was = t[x][z];
					t[x][z] = Tile.EMPTY;
					double c = nextTick(t);
					t[x][z] = was;
					boolean ripe = was == Tile.RIPE;
					int stage = ripe ? Integer.MAX_VALUE : stages[x][z];
					boolean better = c < best - 1e-12 || (Math.abs(c - best) <= 1e-12 && ((ripe && !bestRipe) || (ripe == bestRipe && stage < bestStage)));
					if (better) {
						best = c;
						bx = x;
						bz = z;
						bestRipe = ripe;
						bestStage = stage;
					}
				}
			}
			if (bx < 0) break;
			t[bx][bz] = Tile.EMPTY;
			chance = best;
			out.add(new Step(bx, bz, bestRipe, bestRipe ? -1 : bestStage, best));
		}
		return out;
	}
}
