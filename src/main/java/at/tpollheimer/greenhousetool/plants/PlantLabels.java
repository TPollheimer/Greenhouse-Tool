package at.tpollheimer.greenhousetool.plants;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The words over the plants, one label per kind instead of one per plant: "14× Sunflower 7–8/15" and what the kind
 * needs. It hangs over a plant near the middle of its kind, away from the other labels. Pure.
 */
public final class PlantLabels {
	/** Labels of different kinds keep this many blocks apart, if they can. */
	static final double APART = 3;

	/**
	 * A growing plant. {@code max} 0: no stage to show. {@code dryIn}: ms until it stops for lack of water (0: it has,
	 * -1: it needs water, but when isn't known, {@link #ENOUGH}: it doesn't need any); {@code unread}: water never seen.
	 */
	public record Plant(String crop, double x, double z, int from, int to, int max, double level, boolean guess, long dryIn, boolean unread) {
		boolean thirsty() {
			return !unread && dryIn != ENOUGH;
		}
	}

	public static final long ENOUGH = -2;

	/** {@code at}: index of the plant it hangs over; {@code water} is empty when there's nothing to say. */
	public record Group(int at, String head, String water) {
	}

	private PlantLabels() {
	}

	public static List<Group> groups(List<Plant> plants) {
		Map<String, List<Integer>> kinds = new LinkedHashMap<>();
		for (int i = 0; i < plants.size(); i++) {
			Plant p = plants.get(i);
			if (p.max() > 0 || p.thirsty() || p.unread()) kinds.computeIfAbsent(p.crop(), k -> new ArrayList<>()).add(i);
		}
		List<Group> out = new ArrayList<>();
		for (List<Integer> kind : kinds.values()) out.add(new Group(anchor(plants, kind, out), head(plants, kind), water(plants, kind)));
		return out;
	}

	/** "14× Sunflower 7–8/15" */
	static String head(List<Plant> plants, List<Integer> kind) {
		int from = Integer.MAX_VALUE, to = 0, max = 0;
		for (int i : kind) {
			Plant p = plants.get(i);
			if (p.max() <= 0) continue;
			from = Math.min(from, p.from());
			to = Math.max(to, p.to());
			max = p.max();
		}
		String name = plants.get(kind.getFirst()).crop();
		return (kind.size() > 1 ? kind.size() + "× " : "") + name + (max <= 0 ? "" : " " + stage(from, to, max));
	}

	public static String stage(int from, int to, int max) {
		return (from == to ? from : from + "–" + to) + "/" + max;
	}

	/** The one that needs water first, how many that is, and how many aren't known. */
	static String water(List<Plant> plants, List<Integer> kind) {
		Plant first = null;
		int thirsty = 0, unread = 0;
		for (int i : kind) {
			Plant p = plants.get(i);
			if (p.unread()) unread++;
			if (!p.thirsty()) continue;
			thirsty++;
			if (first == null || when(p) < when(first) || when(p) == when(first) && p.level() < first.level()) first = p;
		}
		String unknown = unread == 0 ? "" : unread == kind.size() ? "Water ?" : unread + "× water ?";
		if (first == null) return unknown;
		return WaterModel.text(first.level(), first.guess(), first.dryIn()) + (thirsty < kind.size() ? " (" + thirsty + " of " + kind.size() + ")" : "")
				+ (unknown.isEmpty() ? "" : " · " + unknown);
	}

	private static long when(Plant p) {
		return p.dryIn() < 0 ? Long.MAX_VALUE : p.dryIn();
	}

	/** The plant closest to the middle of its kind that isn't right beside another label; else the one furthest from them. */
	private static int anchor(List<Plant> plants, List<Integer> kind, List<Group> others) {
		double cx = 0, cz = 0;
		for (int i : kind) {
			cx += plants.get(i).x() / kind.size();
			cz += plants.get(i).z() / kind.size();
		}
		int best = -1, furthest = kind.getFirst();
		double bestD = Double.MAX_VALUE, far = -1;
		for (int i : kind) {
			Plant p = plants.get(i);
			double toLabels = Double.MAX_VALUE;
			for (Group o : others) toLabels = Math.min(toLabels, Math.hypot(p.x() - plants.get(o.at()).x(), p.z() - plants.get(o.at()).z()));
			double d = Math.hypot(p.x() - cx, p.z() - cz);
			if (toLabels >= APART && d < bestD) {
				best = i;
				bestD = d;
			}
			if (toLabels > far) {
				furthest = i;
				far = toLabels;
			}
		}
		return best >= 0 ? best : furthest;
	}
}
