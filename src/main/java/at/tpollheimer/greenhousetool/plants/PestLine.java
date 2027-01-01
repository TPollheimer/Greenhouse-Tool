package at.tpollheimer.greenhousetool.plants;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The scoreboard's Garden line while there are pests: "⏣ The Garden ൠ x8". "The Garden" turns red when they lower your
 * Farming Fortune (that starts at 4, later with Bonus Pest Chance). Pure.
 */
final class PestLine {
	private static final Pattern COUNT = Pattern.compile("The Garden\\s+\\S+\\s+x(\\d+)");
	/** Fewer never cost fortune. */
	private static final int FEWEST = 4;

	private PestLine() {
	}

	/** Pests in the Garden by this line, 0 if it isn't that line or there are none. */
	static int pests(String line) {
		Matcher m = COUNT.matcher(line);
		return m.find() ? Integer.parseInt(m.group(1)) : 0;
	}

	/** {@code gardenRed}: the words "The Garden" are red. */
	static boolean debuff(String line, boolean gardenRed) {
		return gardenRed && pests(line) >= FEWEST;
	}
}
