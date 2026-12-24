package at.tpollheimer.greenhousetool.plants;

import java.util.HashMap;
import java.util.Map;

/**
 * When to say "Analysing plot 4…" and "Done analysing plot 4" in chat. Once per visit: not while you only run across
 * a plot, not on plots without plants, and not again when you're back on a plot that was done a few minutes ago.
 * Pure: no game classes.
 */
final class PlotNotice {
	enum Say {
		NOTHING, START, DONE
	}

	static final long STAY_MS = 1_500, AGAIN_MS = 5 * 60_000;

	private String plot;
	private long since;
	private boolean started, done;
	/** When each plot was last seen after it was done. */
	private final Map<String, Long> doneAt = new HashMap<>();

	/** Every tick on a plot. {@code analysed}: it has been read once fully loaded on this visit. */
	Say on(String where, boolean hasPlants, boolean analysed, long now) {
		if (!where.equals(plot)) {
			plot = where;
			since = now;
			started = false;
			Long last = doneAt.get(where);
			done = last != null && now - last < AGAIN_MS;
		}
		if (done) {
			doneAt.put(where, now);
			return Say.NOTHING;
		}
		if (!hasPlants || now - since < STAY_MS) return Say.NOTHING;
		if (!started) {
			started = true;
			return Say.START;
		}
		if (!analysed) return Say.NOTHING;
		done = true;
		doneAt.put(where, now);
		return Say.DONE;
	}

	/** Left the Garden (or the server). */
	void leave() {
		plot = null;
	}

	/** Another SkyBlock profile: other greenhouses. */
	void reset() {
		plot = null;
		doneAt.clear();
	}
}
