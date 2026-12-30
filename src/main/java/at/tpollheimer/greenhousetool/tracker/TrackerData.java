package at.tpollheimer.greenhousetool.tracker;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.data.GameData;

/** Saved harvest history (config/greenhouse-tool/tracker.json). */
public final class TrackerData {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static TrackerData instance = new TrackerData();

	/** One visit where you harvested in the greenhouse. */
	public static final class Session {
		public long start;
		public long end;
		/** Greenhouse cells you broke (distinct). */
		public int cells;
		/** Items gained, by SkyShards item id. */
		public Map<String, Double> items = new LinkedHashMap<>();
		public String flowId;

		public double value() {
			return at.tpollheimer.greenhousetool.data.Prices.value(items);
		}
	}

	public List<Session> sessions = new ArrayList<>();
	/** Epoch ms of a known growth-stage tick (read from the Plant Diagnostics menu). 0 = unknown. */
	public long stageAnchor = 0;
	/** The harvest (start of the last logged one) the "time to harvest" reminder was already sent after: once each. */
	public long harvestReminderFor = 0;
	/** The last Diagnostics reading of the next stage, the lag counted since, and the cycle length learnt from them. */
	public long lastReading = 0, lagSinceReading = 0, learnedCycleMs = 0;
	public long trackingSince = 0;

	public static TrackerData get() {
		return instance;
	}

	private static Path file() {
		return GreenhouseTool.configDir().resolve("tracker.json");
	}

	public static void load() {
		Path file = file();
		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file)) {
				TrackerData loaded = GSON.fromJson(reader, TrackerData.class);
				if (loaded != null) instance = loaded;
			} catch (Exception e) {
				GreenhouseTool.LOGGER.warn("Could not read {}", file, e);
			}
		}
		if (instance.sessions == null) instance.sessions = new ArrayList<>();
	}

	public static void save() {
		try {
			at.tpollheimer.greenhousetool.util.SafeFiles.write(file(), GSON.toJson(instance));
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Could not save tracker data", e);
		}
	}

	/** Only your exported harvests and the ones you were given: safe to share, unlike the config folder itself. */
	public static Path shareFolder() {
		return GreenhouseTool.configDir().resolve("share");
	}

	/** Writes your harvests into the share folder; what to tell the player. */
	public static String exportHarvests(String player) {
		if (instance.sessions.isEmpty()) return "No harvests to export yet";
		try {
			Path f = HarvestShare.export(instance, shareFolder(), player);
			return instance.sessions.size() + " harvests saved as " + f.getFileName();
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Could not export the harvests", e);
			return "Couldn't save the file: " + e.getMessage();
		}
	}

	/** Adds the harvests of the files in the share folder; the old history is kept as tracker-before-import.json. */
	public static String importHarvests() {
		try {
			java.nio.file.Files.createDirectories(shareFolder());
			save();
			String before = GSON.toJson(instance);
			HarvestShare.Result r = HarvestShare.importAll(instance, shareFolder(), System.currentTimeMillis());
			if (r.added() == 0) return r.files() == 0 ? "No harvest files in the folder yet" : "Nothing new: all " + r.known() + " harvests are already there";
			at.tpollheimer.greenhousetool.util.SafeFiles.write(GreenhouseTool.configDir().resolve("tracker-before-import.json"), before);
			save();
			return r.added() + " harvests added (" + at.tpollheimer.greenhousetool.util.Fmt.coins(r.value()) + " coins)" + (r.known() > 0 ? ", " + r.known() + " were already there" : "");
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Could not import harvests", e);
			return "Couldn't import: " + e.getMessage();
		}
	}

	public static void reset() {
		long anchor = instance.stageAnchor;
		instance = new TrackerData();
		instance.stageAnchor = anchor;
		save();
	}

	// ---- Stats -------------------------------------------------------------------------------------------------

	public Session last() {
		return sessions.isEmpty() ? null : sessions.getLast();
	}

	public double valueSince(long since) {
		double v = 0;
		for (Session s : sessions) if (s.end >= since) v += s.value();
		return v;
	}

	public int countSince(long since) {
		int n = 0;
		for (Session s : sessions) if (s.end >= since) n++;
		return n;
	}

	public double totalValue() {
		return valueSince(0);
	}

	/**
	 * Average coins per day over the last {@code days} days, or over the time since tracking began when that is
	 * shorter (at least one day, so a single early harvest doesn't extrapolate wildly).
	 */
	public double perDay(int days, long now) {
		if (sessions.isEmpty()) return 0;
		long window = Math.min(days, 100_000) * 86_400_000L;
		long first = trackingSince > 0 ? trackingSince : sessions.getFirst().start;
		long span = Math.min(window, now - first);
		span = Math.max(span, 86_400_000L);
		return valueSince(now - span) / (span / 86_400_000.0);
	}

	public Map<String, Double> itemsSince(long since) {
		Map<String, Double> out = new LinkedHashMap<>();
		for (Session s : sessions) if (s.end >= since) s.items.forEach((k, v) -> out.merge(k, v, Double::sum));
		return out;
	}
}
