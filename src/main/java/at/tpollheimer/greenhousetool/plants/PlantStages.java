package at.tpollheimer.greenhousetool.plants;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The pure maths and text reading behind the plant timers, so it can be tested without the game. */
public final class PlantStages {
	/** "Growth Stage: 37/120", "Stage 3 of 8" */
	private static final Pattern WITH_WORD = Pattern.compile("(?i)stage\\D{0,12}?(\\d{1,3})\\s*(?:/|of)\\s*(\\d{1,3})");
	/** "37/120" on its own: only believed when the 120 is this plant's number of stages */
	private static final Pattern BARE = Pattern.compile("(?<![\\d/])(\\d{1,3})\\s*/\\s*(\\d{1,3})(?![\\d/%])");

	private PlantStages() {
	}

	/** The growth stage a text shows for a plant with {@code stages} stages, or -1. */
	public static int read(String text, int stages) {
		if (text == null || stages <= 0) return -1;
		Matcher m = WITH_WORD.matcher(text);
		if (m.find()) {
			int s = Integer.parseInt(m.group(1)), of = Integer.parseInt(m.group(2));
			if (of == stages && s <= of) return s;
		}
		if (stages >= 4) {
			m = BARE.matcher(text);
			while (m.find()) {
				int s = Integer.parseInt(m.group(1)), of = Integer.parseInt(m.group(2));
				if (of == stages && s <= of) return s;
			}
		}
		return -1;
	}

	/** A stage written into the crop head's name ("magicjellybean_37", "magicjellybean37"), or -1. */
	public static int fromHeadName(String headName, int stages) {
		if (headName == null || stages <= 0) return -1;
		Matcher m = Pattern.compile("[A-Za-z][_\\- ]?(\\d{1,3})\\s*$").matcher(headName.trim());
		if (!m.find()) return -1;
		int s = Integer.parseInt(m.group(1));
		return s <= stages ? s : -1;
	}

	/** The label text for a stage guessed from a plant's look: "~12/120" or "12–20/120". */
	public static String range(int min, int max, int stages) {
		return (min == max ? "~" + min : min + "–" + max) + "/" + stages;
	}

	/**
	 * How many growth-stage ticks fall after {@code from} up to and including {@code to}. With a known tick
	 * ({@code anchor} &gt; 0) the ticks are anchor + k·cycle; without one, every full cycle since {@code from} counts.
	 */
	public static long ticksBetween(long from, long to, long anchor, long cycle) {
		if (to <= from || cycle <= 0) return 0;
		if (anchor <= 0) return (to - from) / cycle;
		return Math.floorDiv(to - anchor, cycle) - Math.floorDiv(from - anchor, cycle);
	}

	/** The stage now, from a stage seen at {@code seenAt}; never above the plant's last stage. */
	public static int stageNow(int seen, long seenAt, long now, int stages, long anchor, long cycle) {
		long s = seen + ticksBetween(seenAt, now, anchor, cycle);
		return (int) Math.min(stages, s);
	}

	/** Milliseconds until the plant reaches its last stage (0 if it has), given when the next tick is. */
	public static long untilFull(int stage, int stages, long nextTick, long now, long cycle) {
		if (stage >= stages) return 0;
		return Math.max(0, nextTick - now) + (long) (stages - stage - 1) * cycle;
	}
}
