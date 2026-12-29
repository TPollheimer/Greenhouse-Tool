package at.tpollheimer.greenhousetool.traps;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * When your pest traps are full. In the Garden the tab list says so ("Full Traps: #1, #2"). Everywhere else it's worked
 * out: when a trap was emptied, plus how long yours take. That starts at 40 minutes (4 pests, about 10 minutes each, by
 * players' experience; Hypixel doesn't say) and is corrected by what the tab list shows. Pure: no game classes.
 */
public final class TrapTimer {
	/** The three trap lines of the Garden's tab list. */
	public record Reading(int placed, Set<Integer> full, Set<Integer> noBait) {
		private static final Pattern PLACED = Pattern.compile("^Pest Traps: (\\d+)/\\d+");
		private static final Pattern FULL = Pattern.compile("^Full Traps: (.+)$");
		private static final Pattern NO_BAIT = Pattern.compile("^No Bait: (.+)$");

		/** {@code lines}: the tab list without formatting codes. Null unless all three lines are there. */
		public static Reading parse(Collection<String> lines) {
			Integer placed = null;
			Set<Integer> full = null, noBait = null;
			for (String raw : lines) {
				String line = raw.trim();
				Matcher m;
				if ((m = PLACED.matcher(line)).find()) placed = Integer.parseInt(m.group(1));
				else if ((m = FULL.matcher(line)).find()) full = numbers(m.group(1));
				else if ((m = NO_BAIT.matcher(line)).find()) noBait = numbers(m.group(1));
			}
			return placed == null || full == null || noBait == null ? null : new Reading(placed, full, noBait);
		}

		private static Set<Integer> numbers(String s) {
			Set<Integer> out = new TreeSet<>();
			Matcher m = Pattern.compile("#(\\d{1,2})").matcher(s);
			while (m.find()) out.add(Integer.parseInt(m.group(1)));
			return out;
		}
	}

	/** One trap as last seen. */
	public static final class Trap {
		public boolean full, noBait;
		/** Catching since (emptied, bait put in, or first seen), and when it was emptied. */
		public long since, emptiedAt;
		/** You were there when it was emptied: {@code since} is exact, so it can teach the fill time. */
		public boolean known;
	}

	/** What to say: the traps, and whether that was seen (or is worked out). */
	public record Alert(Set<Integer> traps, boolean seen) {
	}

	public static final long MINUTE = 60_000L, DEFAULT_FILL = 40 * MINUTE;
	private static final long WATCHING = 30_000L, SOON = 90_000L;

	// Saved
	public Map<Integer, Trap> traps = new TreeMap<>();
	public long fillMs = DEFAULT_FILL;
	/** The fill time comes from your own traps. */
	public boolean learned;

	private transient long lastRead;
	private transient Set<Integer> said = new HashSet<>();
	private transient long saidAt;
	private transient boolean stopped;

	/** A reading of the tab list in the Garden. True if something changed (worth saving). */
	public boolean read(Reading r, long now) {
		boolean watching = lastRead > 0 && now - lastRead < WATCHING, changed = false;
		lastRead = now;
		Set<Integer> there = new TreeSet<>(r.full());
		there.addAll(r.noBait());
		for (int i = 1; there.size() < r.placed() && i <= 99; i++) there.add(i);
		if (r.placed() == 0) there.clear();
		changed |= traps.keySet().retainAll(there);
		for (int i : there) {
			Trap t = traps.get(i);
			boolean full = r.full().contains(i), noBait = r.noBait().contains(i);
			if (t == null) {
				t = new Trap();
				t.since = now; // could be nearly full already: at the latest then
				t.full = full;
				t.noBait = noBait;
				traps.put(i, t);
				changed = true;
				continue;
			}
			long took = now - t.since;
			if (full) {
				// Filled while you watched: exactly that long. Full when you came: at most that long
				if (!t.full && t.known && !t.noBait && (watching || took < fillMs)) learn(took);
				changed |= !t.full;
				t.full = true;
			} else if (t.full) {
				t.full = false;
				t.since = t.emptiedAt = now;
				t.known = watching;
				changed = true;
			} else if (t.noBait && !noBait) {
				t.since = now;
				t.known = t.known && now - t.emptiedAt < 5 * MINUTE; // else there may be pests in it already
				changed = true;
			} else if (!noBait && t.known && took > fillMs) {
				learn(took + MINUTE); // still not full: yours take longer
				changed = true;
			}
			changed |= t.noBait != noBait;
			t.noBait = noBait;
		}
		return changed;
	}

	private void learn(long took) {
		fillMs = Math.max(3 * MINUTE, Math.min(12 * 60 * MINUTE, took));
		learned = true;
	}

	/** When this trap is full: 0 if it was seen full, -1 without bait. */
	public long fullAt(Trap t) {
		return t.full ? 0 : t.noBait ? -1 : t.since + fillMs;
	}

	/**
	 * What to say now, or null. Once when traps are full (a few filling within 90 seconds of each other are one
	 * message), then every {@code remindMs} until they're emptied; 0: only once.
	 */
	public Alert due(long now, boolean inGarden, long remindMs) {
		Set<Integer> full = new TreeSet<>();
		boolean seen = true, moreSoon = false;
		for (var e : traps.entrySet()) {
			long at = fullAt(e.getValue());
			if (at == 0) full.add(e.getKey());
			else if (!inGarden && at > 0) {
				if (at <= now) {
					full.add(e.getKey());
					seen = false;
				} else if (at - now <= SOON) moreSoon = true;
			}
		}
		said.retainAll(full);
		if (full.isEmpty()) return null;
		if (!said.containsAll(full)) {
			if (moreSoon) return null;
			stopped = false;
		} else if (stopped || remindMs <= 0 || now - saidAt < remindMs) return null;
		said = new HashSet<>(full);
		saidAt = now;
		return new Alert(full, seen);
	}

	/** No more reminders for the traps that are full now. */
	public void stop() {
		stopped = true;
	}

	/** Left the Garden: the next reading isn't "watching" any more. */
	public void left() {
		lastRead = 0;
	}

	/** "#1", "#1 and #3", "#1, #2 and #3". */
	public static String names(Collection<Integer> traps) {
		List<String> n = traps.stream().sorted().map(i -> "#" + i).toList();
		if (n.size() < 2) return String.join("", n);
		return String.join(", ", n.subList(0, n.size() - 1)) + " and " + n.getLast();
	}
}
