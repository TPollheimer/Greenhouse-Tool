package at.tpollheimer.greenhousetool.onboarding;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.Gson;

/** What changed in each version ({@code changelog.json}, newest first), for the What's new screen. Pure. */
public final class Changelog {
	public record Entry(String version, String date, List<String> items) {
	}

	private static final class File {
		List<Entry> versions;
	}

	private static List<Entry> entries = List.of();

	private Changelog() {
	}

	public static void load() {
		try (Reader r = new InputStreamReader(Changelog.class.getResourceAsStream("/greenhouse-tool/changelog.json"), StandardCharsets.UTF_8)) {
			File f = new Gson().fromJson(r, File.class);
			if (f != null && f.versions != null) entries = List.copyOf(f.versions);
		} catch (Exception e) {
			entries = List.of();
		}
	}

	public static List<Entry> all() {
		return entries;
	}

	/** Versions newer than {@code since} and not newer than {@code upTo} (null/empty since: everything). */
	public static List<Entry> between(String since, String upTo) {
		List<Entry> out = new ArrayList<>();
		for (Entry e : entries) {
			if (compare(e.version(), upTo) > 0) continue;
			if (since != null && !since.isEmpty() && compare(e.version(), since) <= 0) continue;
			out.add(e);
		}
		return out;
	}

	/** "1.10.2" vs "1.9.0" by number; anything after "+" or "-" is ignored ("1.16.0+26.2"). */
	public static int compare(String a, String b) {
		int[] x = parts(a), y = parts(b);
		for (int i = 0; i < 3; i++) if (x[i] != y[i]) return Integer.compare(x[i], y[i]);
		return 0;
	}

	/** The plain version number of "1.16.0+26.2" ("dev" stays "dev"). */
	public static String plain(String version) {
		if (version == null) return "";
		int cut = version.length();
		for (char c : new char[] {'+', '-'}) {
			int i = version.indexOf(c);
			if (i >= 0) cut = Math.min(cut, i);
		}
		return version.substring(0, cut);
	}

	private static int[] parts(String v) {
		int[] out = new int[3];
		String[] p = plain(v).split("\\.");
		for (int i = 0; i < 3 && i < p.length; i++) {
			try {
				out[i] = Integer.parseInt(p[i].replaceAll("\\D", ""));
			} catch (NumberFormatException e) {
				out[i] = 0;
			}
		}
		return out;
	}
}
