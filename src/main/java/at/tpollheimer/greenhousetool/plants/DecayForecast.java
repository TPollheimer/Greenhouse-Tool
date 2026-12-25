package at.tpollheimer.greenhousetool.plants;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * When the mutations a kind still has to help are used up. Every new spawn takes some off the shared count, and a new
 * one can only spawn once the old one is grown and broken. So: per spot, the growth ticks until its plant is grown,
 * the ticks an empty spot waits on average for a spawn, and what each spawn uses; repeated until the count is at 0.
 * Assumes you harvest as soon as something is grown (the soonest it can go); once the mod has watched the real pace
 * for two days, it uses that instead. Pure: no game classes.
 */
public final class DecayForecast {
	/** {@code first}: ticks until it's free; {@code empty}: ticks until a spawn; {@code grow}: ticks from spawn to grown. */
	public record Spot(double first, double empty, double grow, Map<String, Double> uses) {
	}

	/** One spawn (or a gap found by a reading) seen by the mod: when, and how much it took off the count. */
	public static final class Used {
		public long at;
		public int n;

		Used() {
		}

		Used(long at, int n) {
			this.at = at;
			this.n = n;
		}
	}

	static final long HOUR = 3_600_000L;
	static final long KEEP_MS = 5 * 24 * HOUR;
	private static final long WATCHED_MS = 48 * HOUR;
	private static final int WATCHED_SPAWNS = 3;
	private static final double MAX_TICKS = 2_000;

	private DecayForecast() {
	}

	/** Growth ticks until {@code left} mutations are used up, or -1 if nothing here uses them up. */
	static double ticksUntilUsed(int left, String crop, List<Spot> spots) {
		if (left <= 0) return 0;
		List<double[]> next = new ArrayList<>(); // {when, every, uses}
		for (Spot s : spots) {
			double uses = s.uses().getOrDefault(crop, 0.0);
			if (uses > 0) next.add(new double[] {s.first() + s.empty(), Math.max(1, s.empty() + s.grow()), uses});
		}
		double sum = 0;
		while (!next.isEmpty()) {
			double[] soonest = next.getFirst();
			for (double[] n : next) if (n[0] < soonest[0]) soonest = n;
			if (soonest[0] > MAX_TICKS) return -1;
			sum += soonest[2];
			if (sum >= left - 1e-6) return soonest[0];
			soonest[0] += soonest[1];
		}
		return -1;
	}

	/** Watched since {@code since}: ms one mutation of the count lasts, or -1 if that's too little to go by. */
	static double msPerUse(List<Used> used, long since, long now) {
		long from = Math.max(since, now - KEEP_MS);
		if (since <= 0 || now - from < WATCHED_MS || used == null) return -1;
		int n = 0, spawns = 0;
		for (Used u : used) {
			if (u.at < from) continue;
			n += u.n;
			spawns++;
		}
		return spawns < WATCHED_SPAWNS || n <= 0 ? -1 : (now - from) / (double) n;
	}

	/** When the count is used up (epoch ms), or -1 if it isn't going down. {@code nextTick}: the next growth tick, or ≤ 0. */
	static long usedUpAt(int left, String crop, List<Spot> spots, List<Used> used, long since, long now, long nextTick, long cycle) {
		if (left <= 0) return now;
		double each = msPerUse(used, since, now);
		if (each > 0) return now + (long) (left * each);
		double ticks = ticksUntilUsed(left, crop, spots);
		if (ticks < 0) return -1;
		return (nextTick > now ? nextTick : now + cycle) + (long) (Math.max(0, Math.ceil(ticks) - 1) * cycle);
	}

	/** The attempt that can succeed: the first one once the count is used up. */
	static long decayAt(long attempt, long usedUpAt, long now, String crop) {
		if (attempt <= 0 || usedUpAt < 0) return -1;
		return MutationCredit.extended(attempt, Math.max(now, usedUpAt), MutationCredit.pushBack(crop));
	}

	/**
	 * The spots of a plot where mutations spawn again and again: under each one that's there to harvest, and empty ones
	 * with everything a mutation needs around them. {@code stages}: {now, last} per plant.
	 */
	static List<Spot> spots(List<Usage.Plant> plants, List<Usage.Use> uses, int[][] stages, List<Usage.Kind> kinds, String[][] soil) {
		int[][] at = new int[10][10];
		for (int[] col : at) java.util.Arrays.fill(col, -1);
		List<MutationCredit.Plant> all = new ArrayList<>();
		for (int i = 0; i < plants.size(); i++) {
			Usage.Plant p = plants.get(i);
			for (int x = p.x(); x < Math.min(10, p.x() + p.w()); x++) for (int z = p.z(); z < Math.min(10, p.z() + p.h()); z++) at[x][z] = i;
			all.add(new MutationCredit.Plant(String.valueOf(i), p.x(), p.z(), Math.max(p.w(), p.h()), p.crop(), false));
		}
		List<Spot> out = new ArrayList<>();
		for (int i = 0; i < plants.size(); i++) {
			Usage.Plant p = plants.get(i);
			if (!p.mutation() || uses.get(i).ingredient() || Usage.notHarvested(p.crop())) continue; // stays: nothing new comes there
			Spot s = spot(p.x(), p.z(), Math.max(p.w(), p.h()), i, Math.max(0, stages[i][1] - stages[i][0]), at, all, kinds, soil);
			if (s != null) out.add(s);
		}
		for (int x = 0; x < 10; x++) {
			for (int z = 0; z < 10; z++) {
				if (at[x][z] != -1) continue;
				for (int size = 1; size <= 3; size++) {
					Spot s = spot(x, z, size, -1, 0, at, all, kinds, soil);
					if (s == null) continue;
					out.add(s);
					for (int a = x; a < x + size; a++) for (int b = z; b < z + size; b++) at[a][b] = -2; // taken: big spots don't overlap
					break;
				}
			}
		}
		return out;
	}

	/** What can spawn at a spot (as if the plant {@code me} on it was gone), averaged by weight; null if nothing can. */
	private static Spot spot(int x0, int z0, int size, int me, int first, int[][] at, List<MutationCredit.Plant> all, List<Usage.Kind> kinds,
			String[][] soil) {
		if (x0 + size > 10 || z0 + size > 10) return null;
		for (int x = x0; x < x0 + size; x++) for (int z = z0; z < z0 + size; z++) if (at[x][z] != -1 && at[x][z] != me) return null;
		double total = 0, grow = 0;
		Map<String, Double> uses = new HashMap<>();
		for (Usage.Kind k : kinds) {
			double w = MutationRecipes.weight(k.name());
			if (k.size() != size || w <= 0 || !soilFits(k, x0, z0, soil) || !hasAll(k, x0, z0, me, at, all)) continue;
			total += w;
			StageTable.Crop c = StageTable.named(k.name());
			grow += w * (c == null ? 0 : Math.max(0, c.maxStage() - 1));
			MutationCredit.Plant spawn = new MutationCredit.Plant("new", x0, z0, size, k.name(), false);
			List<MutationCredit.Plant> others = me < 0 ? all : all.stream().filter(q -> !q.key().equals(String.valueOf(me))).toList();
			for (String key : MutationCredit.credited(spawn, k.needs(), others)) uses.merge(all.get(Integer.parseInt(key)).crop(), w, Double::sum);
		}
		if (total <= 0) return null;
		double sum = total;
		uses.replaceAll((crop, w) -> w / sum);
		return new Spot(first, Math.max(1, 100 / total), grow / total, uses);
	}

	private static boolean soilFits(Usage.Kind k, int x0, int z0, String[][] soil) {
		if (soil == null || k.soils().isEmpty()) return true;
		for (int x = x0; x < x0 + k.size(); x++) for (int z = z0; z < z0 + k.size(); z++) if (soil[x][z] != null && !k.soils().contains(soil[x][z])) return false;
		return true;
	}

	/** Enough cells of each ingredient in the ring around the spot. */
	private static boolean hasAll(Usage.Kind k, int x0, int z0, int me, int[][] at, List<MutationCredit.Plant> all) {
		for (MutationRecipes.Need n : k.needs()) {
			int cells = 0;
			for (int x = Math.max(0, x0 - 1); x <= Math.min(9, x0 + k.size()); x++) {
				for (int z = Math.max(0, z0 - 1); z <= Math.min(9, z0 + k.size()); z++) {
					if (at[x][z] >= 0 && at[x][z] != me && all.get(at[x][z]).crop().equals(n.crop())) cells++;
				}
			}
			if (cells < n.count()) return false;
		}
		return true;
	}
}
