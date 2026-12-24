package at.tpollheimer.greenhousetool.plants;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Did a plant grow where it stands, or was it put there? A fully grown mutation looks the same either way, so this
 * remembers it per plot: seen growing there, or turned up on a cell that was empty the last time without you placing
 * it (0-stage mutations, a Chorus that landed there, anything that grew while you were away) = it grew. Placed with
 * the mutation in hand, or with a look only placed ones have = placed. Everything that was already fully grown when
 * the plot was first read stays unknown. Pure: no game classes.
 */
public final class Origins {
	public enum Origin {
		GREW, PLACED, UNKNOWN
	}

	/** What's known about one plant (saved). */
	public static final class Entry {
		public String crop = "";
		public int w = 1, h = 1;
		public Origin origin = Origin.UNKNOWN;

		public Entry() {
		}

		Entry(String crop, int w, int h, Origin origin) {
			this.crop = crop;
			this.w = w;
			this.h = h;
			this.origin = origin;
		}
	}

	/** A plant as just read. {@code put}: you clicked there with this mutation in hand a moment ago. */
	public record Seen(String crop, int x, int z, int w, int h, boolean growing, boolean placedLook, boolean put) {
	}

	private Origins() {
	}

	public static String cell(int x, int z) {
		return x + "," + z;
	}

	/** The memory of a plot after reading it whole; {@code before} is null the first time. */
	public static Map<String, Entry> next(Map<String, Entry> before, List<Seen> plants) {
		Map<String, Entry> out = new HashMap<>();
		for (Seen p : plants) {
			Entry old = before == null ? null : before.get(cell(p.x(), p.z()));
			Origin o;
			if (p.growing()) o = Origin.GREW;
			else if (p.placedLook() || p.put()) o = Origin.PLACED;
			else if (old != null && p.crop().equals(old.crop)) o = old.origin;
			else o = before != null && free(before, p) ? Origin.GREW : Origin.UNKNOWN;
			out.put(cell(p.x(), p.z()), new Entry(p.crop(), p.w(), p.h(), o));
		}
		return out;
	}

	/** While a plot is still loading: only add what's certain, forget nothing. */
	public static void addCertain(Map<String, Entry> known, List<Seen> plants) {
		for (Seen p : plants) {
			if (!p.put() || p.growing()) continue;
			known.put(cell(p.x(), p.z()), new Entry(p.crop(), p.w(), p.h(), Origin.PLACED));
		}
	}

	/** None of the plant's cells had anything on them. */
	private static boolean free(Map<String, Entry> before, Seen p) {
		for (Map.Entry<String, Entry> e : before.entrySet()) {
			String[] xz = e.getKey().split(",");
			int x = Integer.parseInt(xz[0]), z = Integer.parseInt(xz[1]);
			if (x < p.x() + p.w() && p.x() < x + e.getValue().w && z < p.z() + p.h() && p.z() < z + e.getValue().h) return false;
		}
		return true;
	}
}
