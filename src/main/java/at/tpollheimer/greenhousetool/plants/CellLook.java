package at.tpollheimer.greenhousetool.plants;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.Gson;

/**
 * Stages read in game, by what one cell looks like. Ported from Greenhouse Companion (GPL-3.0, Skyblosk:
 * {@code Fingerprints}, {@code LookKeys}, {@code LookTable}, {@code Jellybean}): each cell's armor stands and blocks make
 * a key, and its in-game table ({@code looks.json}, stages read with Crop Diagnostics) says which stages that look was
 * seen at. Magic Jellybean is read from its shape instead, and All-in Aloe from its "Stage N" hologram. Pure: no game
 * classes, so the key rules can be tested against the recorded keys.
 */
public final class CellLook {
	/** One armor stand in a cell, as the key needs it. */
	public record Stand(double dy, String head, String tex, boolean small, boolean invisible, boolean marker, String name, boolean holdsItems) {
	}

	/** Stages a look allows: plausible run and the stages actually read. */
	public record Range(int lo, int hi) {
		public Range intersect(Range o) {
			int l = Math.max(lo, o.lo), h = Math.min(hi, o.hi);
			return l > h ? null : new Range(l, h);
		}
	}

	private static final Pattern STAGE_HOLOGRAM = Pattern.compile("(?i)^\\s*stage\\s+(\\d+)\\s*$");

	private CellLook() {
	}

	// ---- Key (LookKeys.keysOf) --------------------------------------------------------------------------------------

	/** The cell's key: stands with a head (sorted by height), then "BLOCKS a/b/…" from the soil up; "empty" if none. */
	public static String key(List<Stand> stands, List<String> blocks) {
		record Part(double dy, String key) {
		}
		List<Part> parts = new ArrayList<>();
		for (Stand s : stands) {
			if (s.head().isEmpty()) continue; // text holograms and blank stands aren't part of the model
			StringBuilder k = new StringBuilder("AS dy=").append(s.dy()).append(" head=").append(s.head()).append(" tex=")
					.append(s.tex() == null ? "-" : s.tex()).append(s.small() ? " small" : "").append(s.invisible() ? " invis" : "")
					.append(s.marker() ? " marker" : "");
			if (s.holdsItems()) k.append(" holds"); // never in the table: such a look stays unknown
			if (!s.name().isEmpty()) k.append(" name=").append(s.name().replaceAll("\\d+", "#"));
			parts.add(new Part(s.dy(), k.toString()));
		}
		parts.sort(Comparator.comparingDouble(Part::dy).thenComparing(Part::key));
		StringBuilder out = new StringBuilder();
		for (Part p : parts) out.append(out.isEmpty() ? "" : " | ").append(p.key());
		if (!blocks.isEmpty()) out.append(out.isEmpty() ? "" : " | ").append("BLOCKS ").append(String.join("/", blocks));
		return out.isEmpty() ? "empty" : out.toString();
	}

	/** Heights are rounded to 1/16 block, like the recorder did. */
	public static double round16(double v) {
		return Math.round(v * 16.0) / 16.0;
	}

	// ---- The in-game table ------------------------------------------------------------------------------------------

	private static final class File {
		Map<String, Map<String, int[]>> plants;
	}

	private static Map<String, Map<String, int[]>> table = Map.of();

	public static void load() {
		try (Reader r = new InputStreamReader(CellLook.class.getResourceAsStream("/greenhouse-tool/looks.json"), StandardCharsets.UTF_8)) {
			File f = new Gson().fromJson(r, File.class);
			if (f != null && f.plants != null) table = new HashMap<>(f.plants);
		} catch (Exception e) {
			table = Map.of();
		}
	}

	/** The stages this look of {@code crop} was read at (widened to where no other look was read), or null if never. */
	public static Range read(String crop, String key) {
		int[] r = table.getOrDefault(crop, Map.of()).get(key);
		return r == null ? null : new Range(r[0], r[1]);
	}

	/** For tests. */
	static void set(Map<String, Map<String, int[]>> t) {
		table = t;
	}

	// ---- All-in Aloe: "Stage N" ------------------------------------------------------------------------------------

	/** The number on a "Stage N" hologram among the cell's stands, or -1. */
	public static int hologramStage(List<Stand> stands) {
		for (Stand s : stands) {
			if (!s.head().isEmpty()) continue;
			Matcher m = STAGE_HOLOGRAM.matcher(s.name());
			if (m.find()) return Integer.parseInt(m.group(1));
		}
		return -1;
	}

	// ---- Magic Jellybean: from its shape (Jellybean.read) ---------------------------------------------------------

	public static final String CANE_TEXTURE = "c526a56b80f56a6870f891d1d46fa7f8c71494cad24e94326da84b3829417b81";
	public static final String MELON_TEXTURE = "e3f23b34867472673a484f4baea5f51fbf93abe4d11e2808b6634970150bde24";

	/**
	 * A Jellybean's stages from its shape: one sugar cane block per 12 stages (the tier), then the melon stem's age and
	 * the small melon head's height give the phase within the tier. Ten canes and no stem: 120. Null if it isn't one.
	 */
	public static Range jellybean(List<String> blocks, List<Stand> stands) {
		int tier = 0;
		while (tier < blocks.size() && path(blocks.get(tier)).equals("sugar_cane")) tier++;
		int stemAge = -1;
		if (tier < blocks.size() && path(blocks.get(tier)).equals("melon_stem")) stemAge = age(blocks.get(tier));
		int segments = 0;
		Double cap = null;
		for (Stand s : stands) {
			if (!jellybeanPart(s)) continue;
			if (!s.small() && !melon(s)) segments++;
			else if (s.small() && s.dy() > tier - 0.25) cap = s.dy() - tier;
		}
		if (stemAge < 0) return tier == 10 ? new Range(120, 120) : null;
		if (tier == 0 && segments == 0 && cap == null && stemAge != 3) return null;
		int lo, hi;
		switch (stemAge) {
			case 3 -> {
				lo = 0;
				hi = 2;
			}
			case 5 -> {
				lo = 3;
				hi = 4;
			}
			case 7 -> {
				if (cap == null) {
					lo = 5;
					hi = 8;
				} else if (cap < 0.656) {
					lo = 5;
					hi = 6;
				} else {
					lo = 7;
					hi = 8;
				}
			}
			case 6 -> {
				if (segments > tier) {
					lo = 11;
					hi = 11;
				} else if (cap != null) {
					lo = 9;
					hi = 10;
				} else {
					lo = 9;
					hi = 11;
				}
			}
			default -> {
				lo = 0;
				hi = 11;
			}
		}
		int base = tier * 12;
		int l = Math.max(1, base + lo), h = Math.min(119, base + hi);
		return l > h ? null : new Range(l, h);
	}

	private static boolean jellybeanPart(Stand s) {
		if (CANE_TEXTURE.equals(s.tex()) || MELON_TEXTURE.equals(s.tex())) return true;
		return s.head().toLowerCase(Locale.ROOT).startsWith("magicjellybean");
	}

	private static boolean melon(Stand s) {
		if (s.tex() != null && !s.tex().isEmpty()) return s.tex().equals(MELON_TEXTURE);
		return s.head().equalsIgnoreCase("magicjellybean0");
	}

	static String path(String state) {
		String id = state.contains("[") ? state.substring(0, state.indexOf('[')) : state;
		return id.substring(id.indexOf(':') + 1);
	}

	private static int age(String state) {
		int at = state.indexOf("age=");
		if (at < 0) return -1;
		int end = at + 4;
		while (end < state.length() && Character.isDigit(state.charAt(end))) end++;
		try {
			return Integer.parseInt(state.substring(at + 4, end));
		} catch (NumberFormatException e) {
			return -1;
		}
	}
}
