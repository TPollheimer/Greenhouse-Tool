package at.tpollheimer.greenhousetool.plants;

import java.util.HashMap;
import java.util.Map;

/**
 * One chat line per greenhouse for all its Magic Jellybeans ("Plot 9: 10/12 Magic Jellybeans are at 108/120 or more"),
 * each time more of them got there or are done. What was said is saved, so it isn't said again. Pure.
 */
final class JellyProgress {
	/** What was last said for a plot: how many at 108 or more (the done ones too), and how many done. */
	static final class Said {
		int reached, done;
	}

	/** {@code allReached}: the last one just got to 108, the moment to switch the layout. */
	record Say(String text, boolean allReached) {
	}

	/** The numbers have to hold this long: plants load and grow one by one. */
	static final long STEADY_MS = 5_000;

	private final Map<String, Said> said;
	private String counted;
	private long since;

	JellyProgress(Map<String, Said> said) {
		this.said = said == null ? new HashMap<>() : new HashMap<>(said);
	}

	Map<String, Said> said() {
		return said;
	}

	/** The jellybeans on the plot you're on, fully loaded. What to say, or null. */
	Say on(String key, int plot, int total, int reached, int done, long now) {
		String count = key + "|" + total + "|" + reached + "|" + done;
		if (!count.equals(counted)) {
			counted = count;
			since = now;
		}
		if (now - since < STEADY_MS) return null;
		Said s = said.get(key);
		int reachedBefore = s == null ? 0 : s.reached, doneBefore = s == null ? 0 : s.done;
		if (reached == reachedBefore && done == doneBefore) return null;
		if (s == null) said.put(key, s = new Said());
		// Fewer: harvested. Nothing to say, but the next ones count again
		s.reached = reached;
		s.done = done;
		if (reached <= reachedBefore && done <= doneBefore) return null;
		return new Say("Plot " + plot + ": " + text(total, reached, done), reached == total && reached > reachedBefore && done < total);
	}

	static String text(int total, int reached, int done) {
		String of = "/" + total + " Magic Jellybean" + (total == 1 ? "" : "s");
		if (done == total) return done + of + (total == 1 ? " is done" : " are done");
		return reached + of + (total == 1 ? " is" : " are") + " at 108/120 or more" + (done > 0 ? ", " + done + " done" : "");
	}
}
