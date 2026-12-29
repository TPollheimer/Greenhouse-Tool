package at.tpollheimer.greenhousetool.plants;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import at.tpollheimer.greenhousetool.util.Fmt;

/**
 * When every Magic Jellybean on all greenhouses is fully grown, and the next Sugar Cane contest from then on. The
 * contests come from Skyblocker's event calendar (this SkyBlock year; Hypixel draws the next year's crops when it
 * starts). Pure.
 */
public final class JellyContest {
	/** A farming contest, epoch ms, with its crops ("Sugar Cane"). */
	public record Contest(long start, long end, List<String> crops) {
	}

	/** The jellybeans of one plot. */
	public record PlotJelly(int plot, int total, int done, long doneAt) {
	}

	/** {@code doneAt}: when the last one is grown (now if all are), -1 without a growth timer. */
	public record Jelly(int total, int done, long doneAt, List<PlotJelly> plots) {
	}

	public static final String CROP = "Sugar Cane";
	/** A contest that's nearly over when the last one is grown is no use. */
	private static final long ENOUGH_LEFT = 5 * 60_000L;

	private JellyContest() {
	}

	/** {@code nextTick}: the next growth tick, or ≤ 0 if unknown. Null without jellybeans. Placed ones don't grow. */
	public static Jelly jelly(List<Greenhouses.Snapshot> plots, long now, long nextTick, long cycle) {
		int total = 0, done = 0;
		long last = now;
		List<PlotJelly> each = new ArrayList<>();
		for (Greenhouses.Snapshot s : plots) {
			int n = 0, d = 0;
			long at = now;
			for (Greenhouses.PlantSnap p : s.plants) {
				if (!JellyAlert.CROP.equals(p.crop) || p.placed) continue;
				n++;
				int left = p.max - Greenhouses.stageNow(s, p, now);
				if (left <= 0) d++;
				else at = nextTick <= 0 || at < 0 ? -1 : Math.max(at, nextTick + (left - 1L) * cycle);
			}
			if (n == 0) continue;
			each.add(new PlotJelly(s.number, n, d, at));
			total += n;
			done += d;
			last = last < 0 || at < 0 ? -1 : Math.max(last, at);
		}
		return total == 0 ? null : new Jelly(total, done, last, each);
	}

	/** The first contests with {@code crop} you can still take part in at {@code from}, soonest first. */
	public static List<Contest> next(List<Contest> contests, String crop, long from, int max) {
		return contests.stream().filter(c -> c.crops().contains(crop) && c.end() - from >= ENOUGH_LEFT)
				.sorted(java.util.Comparator.comparingLong(Contest::start)).limit(max).toList();
	}

	/** "Magic Jellybean: 24 of 32 done, all in 8h 45m" / "all 32 done". */
	public static String jellyText(Jelly j, long now) {
		if (j.done() == j.total()) return "Magic Jellybean: all " + j.total() + " done";
		return "Magic Jellybean: " + j.done() + " of " + j.total() + " done, " + (j.doneAt() < 0 ? "no growth timer yet" : "all in " + Fmt.duration(j.doneAt() - now));
	}

	/** "Sugar Cane contest after that: Wed 14:15 (in 9h 10m)"; null without a growth timer. */
	public static String contestText(Jelly j, List<Contest> contests, long now, ZoneId zone) {
		if (j.doneAt() < 0) return null;
		boolean all = j.done() == j.total();
		if (contests.isEmpty()) return "Contest times not loaded yet (they come from Skyblocker)";
		List<Contest> next = next(contests, CROP, j.doneAt(), 1);
		if (next.isEmpty()) {
			long until = contests.stream().mapToLong(Contest::start).max().orElse(now);
			return "No " + CROP + " contest " + (all ? "left" : "after that") + " this SkyBlock year (known until " + clock(until, now, zone) + ")";
		}
		Contest c = next.getFirst();
		if (c.start() <= now) return CROP + " contest is on NOW, " + Fmt.duration(c.end() - now) + " left";
		return (all ? "Next " + CROP + " contest: " : CROP + " contest after that: ") + clock(c.start(), now, zone) + " (in " + Fmt.duration(c.start() - now) + ")";
	}

	/** "14:15", or "Wed 14:15" if it isn't today. */
	public static String clock(long at, long now, ZoneId zone) {
		var t = Instant.ofEpochMilli(at).atZone(zone);
		String time = t.format(DateTimeFormatter.ofPattern("HH:mm"));
		return t.toLocalDate().equals(Instant.ofEpochMilli(now).atZone(zone).toLocalDate()) ? time
				: t.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " " + time;
	}

	/** For the hover: each plot, then the next few contests with their crops. */
	public static List<String> details(Jelly j, List<Contest> contests, long now, ZoneId zone) {
		List<String> out = new ArrayList<>();
		for (PlotJelly p : j.plots()) out.add("Plot " + p.plot() + ": " + p.done() + " of " + p.total() + " done"
				+ (p.done() == p.total() ? "" : p.doneAt() < 0 ? "" : ", all " + clock(p.doneAt(), now, zone) + " (in " + Fmt.duration(p.doneAt() - now) + ")"));
		if (j.doneAt() < 0) return out;
		for (Contest c : next(contests, CROP, j.doneAt(), 4)) out.add(clock(c.start(), now, zone) + "  " + String.join(", ", c.crops()));
		return out;
	}
}
