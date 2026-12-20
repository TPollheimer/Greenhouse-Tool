package at.tpollheimer.greenhousetool.util;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds the "time to the next growth stage" in a line of text from the Plant Diagnostics Tool. */
public final class StageText {
	/** "Next Stage: 1h 40m 20s", "Next Growth Stage in 1h2m", "Time until next stage: 01:02:03", … */
	private static final Pattern NEXT_STAGE = Pattern.compile(
			"(?i)next\\s+(?:growth\\s+)?stage\\D{0,24}?((?:\\d+\\s*[dhms](?![a-z])\\s*)+|\\d{1,2}:\\d{2}(?::\\d{2})?)");

	private StageText() {
	}

	/** Milliseconds to the next stage, or -1 if the text doesn't say. Colour codes are ignored. */
	public static long remaining(String text) {
		if (text == null) return -1;
		Matcher m = NEXT_STAGE.matcher(text.replaceAll("§.", ""));
		return m.find() ? parse(m.group(1)) : -1;
	}

	/** "1h 2m 3s" / "1h2m" or "01:02:03" / "02:03" (minutes:seconds) in milliseconds, or -1. */
	public static long parse(String s) {
		s = s.trim();
		if (s.contains(":")) {
			String[] p = s.split(":");
			try {
				long h = p.length == 3 ? Long.parseLong(p[0]) : 0;
				long m = Long.parseLong(p[p.length - 2]);
				long sec = Long.parseLong(p[p.length - 1]);
				return ((h * 60 + m) * 60 + sec) * 1000;
			} catch (NumberFormatException e) {
				return -1;
			}
		}
		Matcher m = Pattern.compile("(\\d+)\\s*([dhms])").matcher(s.toLowerCase(java.util.Locale.ROOT));
		long total = 0;
		boolean any = false;
		while (m.find()) {
			any = true;
			long n = Long.parseLong(m.group(1));
			total += switch (m.group(2)) {
				case "d" -> n * 86_400_000L;
				case "h" -> n * 3_600_000L;
				case "m" -> n * 60_000L;
				default -> n * 1000L;
			};
		}
		return any ? total : -1;
	}
}
