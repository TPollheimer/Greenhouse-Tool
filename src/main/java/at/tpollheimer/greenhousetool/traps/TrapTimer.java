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
	/** 1: saved by 1.22.1 or newer. */
	public int rule;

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
			} else if (!noBait && took > fillMs) {
				// Should be full, but isn't. Emptied for sure at that time: yours take longer (one more pest at least).
				// Else somebody may have emptied it when it wasn't quite full, which the tab list doesn't show: start over
				if (t.known) learn(took + took / 4);
				else t.since = now;
				changed = true;
			}
			changed |= t.noBait != noBait;
			t.noBait = noBait;
		}
		return changed;
	}

	/**
	 * You opened a trap's menu ({@code trap}: its number, 0 if unknown: any of them). The tab list only shows when a
	 * full trap is emptied, not one with 3 of 4 pests, so from here it counts as emptied. Full ones stay full until the
	 * tab list says otherwise.
	 */
	public boolean opened(int trap, long now) {
		boolean changed = false;
		for (var e : traps.entrySet()) {
			Trap t = e.getValue();
			if ((trap != 0 && e.getKey() != trap) || t.full) continue;
			t.since = t.emptiedAt = now;
			t.known = false; // maybe you only looked: nothing to learn from
			changed = true;
		}
		return changed;
	}

	private static final Pattern LABEL = Pattern.compile("(?:PEST|MOUSE|VERMIN) TRAP #(\\d{1,2})");

	/** The number in "VERMIN TRAP #3", the text over a trap; 0 if it's something else. */
	public static int labelNumber(String text) {
		Matcher m = LABEL.matcher(text);
		return m.find() ? Integer.parseInt(m.group(1)) : 0;
	}

	/** Fill times learned before 1.22.1 can be wrong: they counted from traps emptied unnoticed. */
	void afterLoad() {
		if (rule < 1) {
			fillMs = DEFAULT_FILL;
			learned = false;
			traps.values().forEach(t -> t.known = false);
		}
		rule = 1;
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
