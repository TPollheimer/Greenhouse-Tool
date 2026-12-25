package at.tpollheimer.greenhousetool.plants;

/**
 * When has a plot fully loaded after you arrive? Plants show up one by one (their armor stands come late), and one
 * that's only late mustn't be taken for new. So: as soon as what's there stopped changing for a moment AND every
 * plant known from last time is back; a plot never read before has to stay the same a little longer. If something
 * known stays missing (harvested meanwhile, or it keeps changing), after 20 seconds at the latest. Pure.
 */
final class Settle {
	static final long SAME_MS = 2_000, FIRST_SAME_MS = 5_000, LATEST_MS = 20_000;

	private long arrived, sameSince;
	private int last;
	private boolean any, done, unchanged;

	/** {@code unchanged}: nothing can have grown or decayed since last time, so it's done once all known plants are back. */
	void arrive(long now, boolean unchanged) {
		this.unchanged = unchanged;
		arrived = now;
		any = false;
		done = false;
	}

	/**
	 * After each reading. {@code look}: a hash of what's there; {@code missing}: known plants that aren't there (-1:
	 * never read before); {@code loaded}: its chunks are there. Stays true until you arrive somewhere else.
	 */
	boolean read(int look, boolean plants, int missing, boolean loaded, long now) {
		if (done) return true;
		if (!any || look != last) {
			any = true;
			last = look;
			sameSince = now;
		}
		if (!loaded) return false;
		long same = now - sameSince;
		boolean quick = plants && (missing == 0 && (unchanged || same >= SAME_MS) || missing < 0 && same >= FIRST_SAME_MS);
		done = quick || now - arrived >= LATEST_MS;
		return done;
	}

	boolean done() {
		return done;
	}
}
