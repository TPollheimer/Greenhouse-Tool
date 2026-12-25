package at.tpollheimer.greenhousetool.plants;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The "Decay Info" of the Diagnostics Tool: ms until the decay attempt and how many mutations are left to help, each
 * -1 if it isn't there. Several plants of one kind share the count, and then the line is "Combined Mutates
 * Remaining: 34"; that one wins over a plant's own "Mutates Remaining". Pure.
 */
record DecayInfo(long attemptIn, int mutates) {
	private static final Pattern LEFT = Pattern.compile("^(Combined )?Mutates Remaining:?\\s*(-?[\\d,]+)", Pattern.CASE_INSENSITIVE);
	private static final String ATTEMPT = "Decay attempt in";

	/** {@code lore}: lines without formatting codes. */
	static DecayInfo parse(List<String> lore) {
		long attempt = -1;
		int own = -1, combined = -1;
		for (String raw : lore) {
			if (raw == null) continue;
			String line = raw.trim();
			if (line.startsWith(ATTEMPT)) {
				attempt = PlantEvents.duration(line.substring(ATTEMPT.length()));
				continue;
			}
			Matcher m = LEFT.matcher(line);
			if (!m.find()) continue;
			int n = Math.max(0, Integer.parseInt(m.group(2).replace(",", "")));
			if (m.group(1) != null) combined = n;
			else own = n;
		}
		return new DecayInfo(attempt, combined >= 0 ? combined : own);
	}
}
