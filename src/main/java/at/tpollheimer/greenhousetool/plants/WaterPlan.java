package at.tpollheimer.greenhousetool.plants;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * One watering trip instead of a time per plant. You have to be there before the first plant stops growing. On that
 * trip it's worth watering everything that would stop before the ones you just filled up do: that saves a second trip.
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

	/** The next trip, or null if nothing will need water. */
	public static Plan of(List<Drinker> drinkers) {
		int first = Integer.MAX_VALUE;
		for (Drinker d : drinkers) if (d.stops() >= 0) first = Math.min(first, d.stops());
		if (first == Integer.MAX_VALUE) return null;
		int there = Math.max(0, first - 1); // ticks that have passed when you water at the last moment
		List<Drinker> trip = new ArrayList<>(), later = new ArrayList<>();
		for (Drinker d : drinkers) if (d.stops() >= 0) (d.stops() <= first ? trip : later).add(d);
		// Take along whatever would stop before the watered ones do (or for good, if those never need water again)
		while (true) {
			int refill = Integer.MAX_VALUE;
			for (Drinker d : trip) if (d.stopsIfFilled(there) >= 0) refill = Math.min(refill, d.stopsIfFilled(there));
			List<Drinker> more = new ArrayList<>();
			for (Drinker d : later) if (d.stops() < refill) more.add(d);
			if (more.isEmpty()) {
				for (Drinker d : later) refill = Math.min(refill, d.stops());
				TreeSet<Integer> plots = new TreeSet<>();
				for (Drinker d : trip) plots.add(d.plot());
				return new Plan(first, trip.size(), List.copyOf(plots), refill == Integer.MAX_VALUE ? -1 : refill);
			}
			trip.addAll(more);
			later.removeAll(more);
		}
	}
}
