package at.tpollheimer.greenhousetool.util;

import java.util.Locale;

/** Number and time formatting matching the site: 42.7M, 1.94/d, 1h 45m. */
public final class Fmt {
	private Fmt() {
	}

	public static String coins(double v) {
		double a = Math.abs(v);
		String s;
		if (a >= 1e9) s = String.format(Locale.ROOT, "%.2fB", v / 1e9);
		else if (a >= 1e6) s = String.format(Locale.ROOT, "%.1fM", v / 1e6);
		else if (a >= 1e3) s = String.format(Locale.ROOT, "%.1fK", v / 1e3);
		else s = String.format(Locale.ROOT, "%.0f", v);
		return s;
	}

	/** 3 significant digits: 521, 45.4, 1.94, 0.085 */
	/** An item count: whole numbers without decimals ("2304", "22"), big ones shortened ("1.3M"). */
	public static String count(double v) {
		if (Math.abs(v) >= 100_000) return coins(v);
		if (Math.abs(v - Math.rint(v)) < 1e-9) return String.format(Locale.ROOT, "%.0f", v);
		return amount(v);
	}

	public static String amount(double v) {
		double a = Math.abs(v);
		if (a >= 100_000) return coins(v);
		if (a >= 100) return String.format(Locale.ROOT, "%.0f", v);
		if (a >= 10) return String.format(Locale.ROOT, "%.1f", v);
		if (a >= 1) return String.format(Locale.ROOT, "%.2f", v);
		if (a == 0) return "0";
		return String.format(Locale.ROOT, "%.3f", v);
	}

	public static String percent(double fraction) {
		return String.format(Locale.ROOT, "%.0f%%", fraction * 100);
	}

	/** 1h 44m / 12m 5s / 40s */
	public static String duration(long millis) {
		long s = Math.max(0, millis / 1000);
		long d = s / 86400, h = (s % 86400) / 3600, m = (s % 3600) / 60, sec = s % 60;
		if (d > 0) return d + "d " + h + "h";
		if (h > 0) return h + "h " + m + "m";
		if (m > 0) return m + "m " + sec + "s";
		return sec + "s";
	}

	/** Parses "1h 40m 20s", "40m", "104" (minutes) into milliseconds; -1 if unreadable. */
	public static long parseDuration(String text) {
		String t = text.trim().toLowerCase(Locale.ROOT);
		if (t.matches("\\d+(\\.\\d+)?")) return Math.round(Double.parseDouble(t) * 60_000);
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)\\s*([dhms])").matcher(t);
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

	/** Markdown to plain text for the in-game guide. */
	public static String plainMarkdown(String md) {
		if (md == null) return "";
		return md.replaceAll("\\[([^\\]]*)]\\([^)]*\\)", "$1")
				.replaceAll("(?m)^#{1,6}\\s*", "")
				.replaceAll("(?m)^\\s*[-*+]\\s+", "\u2022 ")
				.replace("**", "")
				.replace("__", "")
				.replace("`", "")
				.replace("\r", "");
	}
}
