package at.tpollheimer.greenhousetool.tracker;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import at.tpollheimer.greenhousetool.util.SafeFiles;

/**
 * Harvests from two PCs in one history (a co-op member who plays with the mod too). Export writes yours into a folder
 * of its own, so nobody shares the config folder; import adds the harvests of every other file in there. A harvest that's
 * already there isn't added again, so importing twice does no harm. No game classes.
 */
public final class HarvestShare {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final long DAY = 86_400_000L;
	private static final int MAX_HARVESTS = 200_000;

	/** What's in an exported file. A whole tracker.json can be read too: it has the same two fields. */
	static final class Export {
		long trackingSince;
		List<TrackerData.Session> sessions = new ArrayList<>();
	}

	/** {@code files}: read; {@code unreadable}: skipped; {@code added}: new harvests; {@code known}: already there. */
	public record Result(int files, int unreadable, int added, int known, double value) {
	}

	private HarvestShare() {
	}

	/** "harvests-Name.json", with only characters that are fine in a file name. */
	static String fileName(String player) {
		String name = player == null ? "" : player.replaceAll("[^A-Za-z0-9_]", "");
		return "harvests-" + (name.isEmpty() ? "me" : name) + ".json";
	}

	public static Path export(TrackerData data, Path folder, String player) throws IOException {
		Export e = new Export();
		e.trackingSince = data.trackingSince;
		e.sessions = data.sessions;
		Files.createDirectories(folder);
		Path file = folder.resolve(fileName(player));
		SafeFiles.write(file, GSON.toJson(e));
		return file;
	}

	/** Adds the harvests of all .json files in the folder. Your own export is in there too: it adds nothing. */
	public static Result importAll(TrackerData data, Path folder, long now) throws IOException {
		int files = 0, unreadable = 0, added = 0, known = 0;
		double value = 0;
		if (!Files.isDirectory(folder)) return new Result(0, 0, 0, 0, 0);
		List<Path> list;
		try (Stream<Path> s = Files.list(folder)) {
			list = s.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().toList();
		}
		for (Path p : list) {
			Export e;
			try {
				e = GSON.fromJson(Files.readString(p), Export.class);
			} catch (Exception ex) {
				e = null;
			}
			if (e == null || e.sessions == null || e.sessions.size() > MAX_HARVESTS) {
				unreadable++;
				continue;
			}
			files++;
			Merge m = merge(data, e, now);
			added += m.added.size();
			known += m.known;
			for (TrackerData.Session s : m.added) value += s.value();
		}
		return new Result(files, unreadable, added, known, value);
	}

	record Merge(List<TrackerData.Session> added, int known) {
	}

	/** Adds what's missing, in order of time. The growth timer and everything else stays yours. */
	static Merge merge(TrackerData data, Export other, long now) {
		Map<String, TrackerData.Session> have = new LinkedHashMap<>();
		for (TrackerData.Session s : data.sessions) have.put(key(s), s);
		List<TrackerData.Session> added = new ArrayList<>();
		int known = 0;
		for (TrackerData.Session s : other.sessions) {
			if (!sane(s, now)) continue;
			if (have.putIfAbsent(key(s), s) != null) known++;
			else added.add(s);
		}
		if (added.isEmpty()) return new Merge(added, known);
		data.sessions.addAll(added);
		data.sessions.sort(Comparator.comparingLong(s -> s.end));
		// "Per day" counts from when either of you began
		long first = added.stream().mapToLong(s -> s.start).min().orElse(now);
		if (other.trackingSince > 0 && other.trackingSince <= now) first = Math.min(first, other.trackingSince);
		data.trackingSince = data.trackingSince > 0 ? Math.min(data.trackingSince, first) : first;
		return new Merge(added, known);
	}

	/** The start in ms is unique enough: two PCs don't begin a harvest in the same millisecond. */
	private static String key(TrackerData.Session s) {
		return s.start + "|" + s.cells;
	}

	private static boolean sane(TrackerData.Session s, long now) {
		if (s == null || s.items == null || s.start <= 0 || s.end < s.start || s.end > now + DAY || s.end - s.start > DAY) return false;
		s.items.entrySet().removeIf(i -> i.getKey() == null || i.getValue() == null || !(i.getValue() > 0) || i.getValue().isInfinite());
		return !s.items.isEmpty();
	}
}
