package at.tpollheimer.greenhousetool.plants;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import net.minecraft.world.item.ItemStack;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.flow.FlowFollow;

/**
 * Harvest or ingredient, for the plot you're on: keeps {@link Origins} per greenhouse (saved per profile), and works
 * out {@link Usage} after each reading of the plot.
 */
public final class PlantUses {
	private static final Gson GSON = new Gson();
	private static final long PUT_MS = 60_000;
	private static final Usage.Use NONE = new Usage.Use(false, List.of());

	private record Put(String crop, int x, int z, long at) {
	}

	private static Map<String, Map<String, Origins.Entry>> plots = new HashMap<>();
	private static final List<Put> puts = new ArrayList<>();
	private static Map<String, Usage.Use> uses = Map.of();
	private static List<Usage.Kind> kinds;
	private static List<DecayForecast.Spot> spots = List.of();

	private PlantUses() {
	}

	/** You right-clicked a block: with a mutation in hand, that's you placing it there. */
	public static void onUseBlock(ItemStack held, int x, int z) {
		if (held.isEmpty()) return;
		String name = plain(held.getHoverName().getString());
		long now = System.currentTimeMillis();
		puts.removeIf(p -> now - p.at() > PUT_MS);
		for (StageTable.Crop c : StageTable.crops()) {
			if (!c.mutation() || !name.contains(plain(c.name()))) continue;
			puts.add(new Put(c.name(), x, z, now));
		}
	}

	private static String plain(String s) {
		return s.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "");
	}

	private static boolean put(StageMatcher.Found p, int cornerX, int cornerZ, long now) {
		int x = cornerX + p.x(), z = cornerZ + p.z();
		for (Put q : puts) {
			if (now - q.at() > PUT_MS || !q.crop().equals(p.crop().name())) continue;
			if (q.x() >= x && q.x() < x + p.crop().w() && q.z() >= z && q.z() < z + p.crop().h()) return true;
		}
		return false;
	}

	/** After each reading of the plot ({@code settled}: it's fully loaded). */
	static void onScan(List<StageMatcher.Found> plants, int cornerX, int cornerZ, String[][] soil, boolean settled, long now) {
		if (plants.isEmpty()) return;
		String corner = Greenhouses.keyOf(cornerX, cornerZ);
		List<Origins.Seen> seen = new ArrayList<>();
		for (StageMatcher.Found p : plants) {
			boolean growing = !p.placed() && PlantTimers.stageNow(p) < p.crop().maxStage();
			seen.add(new Origins.Seen(p.crop().name(), p.x(), p.z(), p.crop().w(), p.crop().h(), growing, p.placed(), put(p, cornerX, cornerZ, now)));
		}
		Map<String, Origins.Entry> known = plots.get(corner);
		if (settled) {
			known = Origins.next(known, seen);
			plots.put(corner, known);
			save();
		} else if (known != null) {
			Origins.addCertain(known, seen);
		}
		List<Usage.Plant> list = new ArrayList<>();
		for (int i = 0; i < plants.size(); i++) {
			StageMatcher.Found p = plants.get(i);
			Origins.Entry e = known == null ? null : known.get(Origins.cell(p.x(), p.z()));
			Origins.Origin origin = seen.get(i).growing() ? Origins.Origin.GREW : p.placed() ? Origins.Origin.PLACED
					: e == null || !e.crop.equals(p.crop().name()) ? Origins.Origin.UNKNOWN : e.origin;
			list.add(new Usage.Plant(p.crop().name(), p.x(), p.z(), p.crop().w(), p.crop().h(), p.crop().mutation(), origin,
					FlowFollow.inLayout(cornerX, cornerZ, p.crop().name(), p.z(), p.x())));
		}
		if (kinds == null) kinds = Usage.kinds(MutationRecipes.all(), StageTable::named);
		List<Usage.Use> result = Usage.of(list, kinds, soil);
		Map<String, Usage.Use> out = new HashMap<>();
		for (int i = 0; i < plants.size(); i++) out.put(PlantTimers.key(plants.get(i)), result.get(i));
		uses = out;
		int[][] stages = new int[plants.size()][];
		for (int i = 0; i < stages.length; i++) stages[i] = new int[] {PlantTimers.stageNow(plants.get(i)), plants.get(i).crop().maxStage()};
		spots = DecayForecast.spots(list, result, stages, kinds, soil);
	}

	/** Where mutations spawn again and again on the plot you're on (as of its last reading). */
	static List<DecayForecast.Spot> spots() {
		return spots;
	}

	/** Plants known from the last full reading of a plot whose cell is empty now (not counting ones you just took); -1: never read. */
	static int missing(List<StageMatcher.Found> plants, int cornerX, int cornerZ) {
		Map<String, Origins.Entry> known = plots.get(Greenhouses.keyOf(cornerX, cornerZ));
		if (known == null || known.isEmpty()) return -1;
		boolean[][] there = new boolean[10][10];
		for (StageMatcher.Found p : plants)
			for (int x = p.x(); x < Math.min(10, p.x() + p.crop().w()); x++) for (int z = p.z(); z < Math.min(10, p.z() + p.crop().h()); z++) there[x][z] = true;
		int n = 0;
		for (var e : known.entrySet()) {
			String[] xz = e.getKey().split(",");
			int x = Integer.parseInt(xz[0]), z = Integer.parseInt(xz[1]);
			if (x < 10 && z < 10 && !there[x][z] && !PlotInfo.touchedRecently(cornerX + x, cornerZ + z, e.getValue().w, e.getValue().h)) n++;
		}
		return n;
	}

	/** What a plant on the plot you're on is there for. */
	static Usage.Use of(String key) {
		return uses.getOrDefault(key, NONE);
	}

	// ---- Saving ----------------------------------------------------------------------------------------------------

	private static String saved = "";

	private static Path file() {
		Path dir = ProfileData.dir();
		return dir == null ? null : dir.resolve("origins.json");
	}

	static void load() {
		plots = new HashMap<>();
		uses = Map.of();
		spots = List.of();
		saved = "";
		Path f = file();
		if (f == null || !Files.exists(f)) return;
		try (Reader r = Files.newBufferedReader(f)) {
			Map<String, Map<String, Origins.Entry>> m = GSON.fromJson(r, new TypeToken<HashMap<String, HashMap<String, Origins.Entry>>>() {
			}.getType());
			if (m != null) plots = new HashMap<>(m);
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Couldn't read origins.json: {}", e.toString());
		}
	}

	/** Writes it when something changed (called after a reading of the plot, so at most every few seconds). */
	static void save() {
		Path f = file();
		if (f == null) return;
		String json = GSON.toJson(plots);
		if (json.equals(saved)) return;
		try {
			at.tpollheimer.greenhousetool.util.SafeFiles.write(f, json);
			saved = json;
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Couldn't save origins.json: {}", e.toString());
		}
	}
}
