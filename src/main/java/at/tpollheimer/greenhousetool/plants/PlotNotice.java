package at.tpollheimer.greenhousetool.plants;

/**
 * When to say "Analysing plot 4…" and "Done analysing plot 4" in chat. Only on a visit where something can have changed
 * since the last one, once each; not while you only run across a plot, and not on plots without plants. Pure.
 */
final class PlotNotice {
	enum Say {
		NOTHING, START, DONE
	}

	static final long STAY_MS = 1_500;

	private String plot;
	private long since;
	private boolean started, done;

	/** Every tick on a plot. {@code needed}: it can have changed since last time; {@code analysed}: read, fully loaded. */
	Say on(String where, boolean hasPlants, boolean needed, boolean analysed, long now) {
		if (!where.equals(plot)) {
			plot = where;
			since = now;
			started = false;
			done = !needed;
		}
		if (done || !hasPlants || now - since < STAY_MS) return Say.NOTHING;
		if (!started) {
			started = true;
			return Say.START;
		}
		if (!analysed) return Say.NOTHING;
		done = true;
		return Say.DONE;
	}

	/** Left the Garden, the server or the SkyBlock profile. */
	void leave() {
		plot = null;
	}
}
