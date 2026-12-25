package at.tpollheimer.greenhousetool.plants;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

/**
 * One watering trip instead of a time per plant. You have to be there before the first plant stops growing. On that
 * trip it's worth watering plants that would stop a bit later too, if that gives you a longer break until the next.
 * Counted in growth ticks. Pure.
 */
public final class WaterPlan {
	/** A growing plant whose water is known. {@code left}: stages to go. */
	public record Drinker(int plot, double water, double loss, int soggy, int left) {
		int stops() {
			return WaterModel.ticksUntilStopped(water, loss, soggy, left);
		}

		/** Filled up after {@code ticks} ticks (it grew on each of them): the tick that stops it then, or -1 if it's grown by then. */
		int stopsIfFilled(int ticks) {
			int n = WaterModel.ticksUntilStopped(WaterModel.FULL, loss, soggy, left - ticks);
			return n < 0 ? -1 : ticks + n;
		}
	}

	/**
	 * {@code tick}: be there before this growth tick (0: something has stopped already); {@code plants} on {@code plots}
	 * to water then; {@code next}: the tick the next trip has to be before, -1 if there's none.
	 */
	public record Plan(int tick, int plants, List<Integer> plots, int next) {
	}

	private WaterPlan() {
	}

	/**
	 * The next trip, or null if nothing will need water. Whatever stops first has to be on it; of the others, the ones
	 * that stop soonest come along as far as that gives you the longest break (with the fewest plants to water).
	 */
	public static Plan of(List<Drinker> drinkers) {
		List<Drinker> thirsty = new ArrayList<>();
		for (Drinker d : drinkers) if (d.stops() >= 0) thirsty.add(d);
		if (thirsty.isEmpty()) return null;
		thirsty.sort(Comparator.comparingInt(Drinker::stops));
		int first = thirsty.getFirst().stops();
		int there = Math.max(0, first - 1); // ticks that have passed when you water at the last moment
		int refill = Integer.MAX_VALUE, bestNext = -1, bestCount = 0;
		for (int i = 0; i < thirsty.size(); i++) {
			int lasts = thirsty.get(i).stopsIfFilled(there);
			if (lasts >= 0) refill = Math.min(refill, lasts);
			int after = i + 1 < thirsty.size() ? thirsty.get(i + 1).stops() : Integer.MAX_VALUE;
			if (after == thirsty.get(i).stops()) continue; // the ones that stop together go together
			int next = Math.min(refill, after);
			if (next > bestNext) {
				bestNext = next;
				bestCount = i + 1;
			}
		}
		TreeSet<Integer> plots = new TreeSet<>();
		for (Drinker d : thirsty.subList(0, bestCount)) plots.add(d.plot());
		return new Plan(first, bestCount, List.copyOf(plots), bestNext == Integer.MAX_VALUE ? -1 : bestNext);
	}
}
