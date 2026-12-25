package at.tpollheimer.greenhousetool.plants;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Which neighbours a new mutation used, ported from SkyShards' simulator (sim/decay.ts {@code creditInputs}, MIT):
 * for each {crop, count} of its recipe, plants of that kind in the ring of cells around it are credited (each once)
 * until they cover {@code count} ring cells; dry plants are skipped; surplus neighbours go in ring order (row by row
 * from the top-left). Each credited plant has helped one more time and has one mutation less to go. Pure.
 */
public final class MutationCredit {
	/** A plant on the plot: grid position, footprint size, crop name, and whether it's dry (water at -100). */
	public record Plant(String key, int x, int z, int size, String crop, boolean dry) {
		boolean covers(int cx, int cz) {
			return cx >= x && cx < x + size && cz >= z && cz < z + size;
		}
	}

	private static final long DAY = 24 * 3_600_000L;

	private MutationCredit() {
	}

	/** Keys of the plants credited for {@code spawned}, which needed {@code needs}; {@code others} = everything else on the plot. */
	public static List<String> credited(Plant spawned, List<MutationRecipes.Need> needs, List<Plant> others) {
		List<String> out = new ArrayList<>();
		if (needs.isEmpty()) return out;
		// The ring around the spawn, row by row from the top-left
		List<int[]> ring = new ArrayList<>();
		for (int z = spawned.z() - 1; z <= spawned.z() + spawned.size(); z++) {
			for (int x = spawned.x() - 1; x <= spawned.x() + spawned.size(); x++) {
				if (spawned.covers(x, z) || x < 0 || z < 0 || x > 9 || z > 9) continue;
				ring.add(new int[] {x, z});
			}
		}
		for (MutationRecipes.Need need : needs) {
			Map<Plant, Integer> cells = new LinkedHashMap<>(); // first seen = ring order
			for (int[] c : ring) {
				for (Plant q : others) {
					if (q == spawned || !q.crop().equals(need.crop()) || q.dry() || out.contains(q.key()) || !q.covers(c[0], c[1])) continue;
					cells.merge(q, 1, Integer::sum);
				}
			}
			int covered = 0;
			for (Map.Entry<Plant, Integer> e : cells.entrySet()) {
				if (covered >= need.count()) break;
				out.add(e.getKey().key());
				covered += e.getValue();
			}
		}
		return out;
	}

	/**
	 * May it decay when its timer runs out? SkyShards' {@code minimumMet}: unknown count (no minimum) yes; a plant
	 * that's fully grown and has helped at least once shares its kind's count on the plot (pool ≤ 0); otherwise its
	 * own count ≤ 0. Counts may go below 0.
	 */
	public static boolean minimumMet(boolean known, int own, boolean pooled, int pool) {
		if (!known) return true;
		return pooled ? pool <= 0 : own <= 0;
	}

	/** Timer ran out without the minimum: it's pushed back 24 h at a time. */
	public static long extended(long decayAt, long now) {
		return extended(decayAt, now, DAY);
	}

	/** The first decay attempt after {@code after}, when each one that fails moves it back by {@code step}. */
	public static long extended(long decayAt, long after, long step) {
		if (decayAt <= 0 || decayAt > after) return decayAt;
		return decayAt + ((after - decayAt) / step + 1) * step;
	}

	/** How far a failed attempt pushes the timer back: a day, 3 days for a Dead Plant. */
	public static long pushBack(String crop) {
		return "Dead Plant".equals(crop) ? 3 * DAY : DAY;
	}
}
