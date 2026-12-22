package at.tpollheimer.greenhousetool.plants;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import at.tpollheimer.greenhousetool.GreenhouseTool;

/**
 * What every greenhouse crop looks like at each growth stage: the blocks and armor stands (position, head skin, pose)
 * Hypixel shows. The data comes from MagicAddons' crop definitions (GPL-3.0), exported to {@code stages.json} by
 * {@code tools/stage-export}. Plain data, no game classes: {@link StageMatcher} compares it with the world.
 */
public final class StageTable {
	public record Block(int dx, int dy, int dz, String state, boolean optional) {
	}

	/** An armor stand: offset from the crop's footprint centre at soil height (before the plot's rotation). */
	public record Stand(double ox, double oy, double oz, String hash, String name, String item, String slot, float[] head) {
	}

	public record Stage(int from, int to, boolean placed, List<Block> blocks, List<Stand> stands) {
	}

	/** A head pose that depends on the plant's position (Cycle) or is always the same (fixed). */
	public record Pose(float[] fixed, List<float[]> cycle) {
		public float[] at(int x, int z, double offsetY) {
			if (fixed != null) return fixed;
			return cycle.get(Math.floorMod(x + z + (int) Math.floor(offsetY + 0.5), cycle.size()));
		}
	}

	/** An effect a plant gives the tiles beside it, e.g. WaterRetain (Water, +50). */
	public record Effect(String name, String kind, int percent) {
	}

	public record Crop(String name, String id, int maxStage, boolean mutation, int w, int h, boolean rotates,
			boolean stemAgeVaries, int placedAt, Set<String> soils, Map<String, Pose> poses, List<Stage> growing, List<Stage> placed,
			boolean needsWater, boolean drainsNeighbours, boolean teleports, boolean resets, List<Effect> effects,
			long decayMs, boolean hunger, List<Integer> sleepStages, Map<Integer, Integer> resetPercent, int chargePerStage, int chargeLimit) {
		/** The stage at which a charging plant (Thunderling) is full and stops, or -1. */
		public int fullChargeStage() {
			if (chargePerStage <= 0) return -1;
			return chargeLimit / chargePerStage + 1;
		}

		/** The first stage from which it can reset (All-in Aloe), or -1. */
		public int firstResetStage() {
			return resetPercent.isEmpty() ? -1 : java.util.Collections.min(resetPercent.keySet());
		}

		public boolean spreadsEffects() {
			for (Effect e : effects) if (e.name().equals("EffectSpread")) return true;
			return false;
		}

		/** The head pose a stand should have here, or null if the table doesn't say. */
		public float[] headPose(Stand s, int x, int z) {
			if (s.head() != null) return s.head();
			Pose p = s.hash() == null ? null : poses.get(s.hash());
			return p == null ? null : p.at(x, z, s.oy());
		}
	}

	private static List<Crop> crops = List.of();
	private static Map<String, List<Crop>> bySoil = Map.of();
	private static String source = "";

	private StageTable() {
	}

	public static List<Crop> crops() {
		return crops;
	}

	/** A crop by its name, ignoring case, spaces and punctuation ("All-in Aloe" = "all in aloe"); or null. */
	public static Crop named(String name) {
		if (name == null) return null;
		String want = name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "");
		for (Crop c : crops) if (c.name().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "").equals(want)) return c;
		return null;
	}

	public static List<Crop> forSoil(String soilId) {
		return bySoil.getOrDefault(soilId, List.of());
	}

	public static String source() {
		return source;
	}

	public static void load() {
		try (InputStream in = StageTable.class.getResourceAsStream("/greenhouse-tool/stages.json")) {
			if (in == null) return;
			parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
			GreenhouseTool.LOGGER.info("Plant stages: {} crops from {}", crops.size(), source);
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Couldn't read stages.json: {}", e.toString());
		}
	}

	public static void parse(JsonObject root) {
		List<Crop> list = new ArrayList<>();
		Map<String, List<Crop>> soil = new HashMap<>();
		for (JsonElement e : root.getAsJsonArray("crops")) {
			JsonObject o = e.getAsJsonObject();
			Map<String, Pose> poses = new HashMap<>();
			for (var p : o.getAsJsonObject("poses").entrySet()) {
				JsonObject po = p.getValue().getAsJsonObject();
				if (po.has("fixed")) poses.put(p.getKey(), new Pose(floats(po.getAsJsonArray("fixed")), null));
				else {
					List<float[]> cycle = new ArrayList<>();
					for (JsonElement c : po.getAsJsonArray("cycle")) cycle.add(floats(c.getAsJsonArray()));
					poses.put(p.getKey(), new Pose(null, cycle));
				}
			}
			Set<String> soils = new HashSet<>();
			for (JsonElement s : o.getAsJsonArray("soils")) soils.add(s.getAsString());
			Crop crop = new Crop(o.get("name").getAsString(), o.get("id").getAsString(), o.get("maxStage").getAsInt(),
					o.get("mutation").getAsBoolean(), o.get("w").getAsInt(), o.get("h").getAsInt(), o.get("rotates").getAsBoolean(),
					o.get("stemAgeVaries").getAsBoolean(), o.get("placedAt").getAsInt(), soils, poses,
					stages(o.getAsJsonArray("growing"), false), stages(o.getAsJsonArray("placed"), true),
					bool(o, "needsWater", true), bool(o, "drainsNeighbours", false), bool(o, "teleports", false), bool(o, "resets", false), effects(o),
					o.has("decayMs") ? o.get("decayMs").getAsLong() : -1, bool(o, "hunger", false), ints(o, "sleepStages"), resetPercent(o),
					o.has("charge") ? o.getAsJsonObject("charge").get("perStage").getAsInt() : 0,
					o.has("charge") ? o.getAsJsonObject("charge").get("limit").getAsInt() : 0);
			list.add(crop);
			for (String s : soils) soil.computeIfAbsent(s, k -> new ArrayList<>()).add(crop);
		}
		crops = Collections.unmodifiableList(list);
		bySoil = soil;
		source = root.has("source") ? root.get("source").getAsString() : "";
	}

	private static List<Stage> stages(JsonArray arr, boolean placed) {
		List<Stage> out = new ArrayList<>();
		for (JsonElement e : arr) {
			JsonObject s = e.getAsJsonObject();
			List<Block> blocks = new ArrayList<>();
			for (JsonElement b : s.getAsJsonArray("blocks")) {
				JsonObject bo = b.getAsJsonObject();
				JsonArray off = bo.getAsJsonArray("o");
				blocks.add(new Block(off.get(0).getAsInt(), off.get(1).getAsInt(), off.get(2).getAsInt(), bo.get("state").getAsString(),
						bo.has("optional") && bo.get("optional").getAsBoolean()));
			}
			List<Stand> stands = new ArrayList<>();
			for (JsonElement st : s.getAsJsonArray("stands")) {
				JsonObject so = st.getAsJsonObject();
				JsonArray off = so.getAsJsonArray("o");
				stands.add(new Stand(off.get(0).getAsDouble(), off.get(1).getAsDouble(), off.get(2).getAsDouble(), str(so, "hash"), str(so, "name"),
						str(so, "item"), str(so, "slot"), so.has("head") ? floats(so.getAsJsonArray("head")) : null));
			}
			int from = placed ? -1 : s.get("from").getAsInt(), to = placed ? -1 : s.get("to").getAsInt();
			out.add(new Stage(from, to, placed, blocks, stands));
		}
		return out;
	}

	private static List<Integer> ints(JsonObject o, String key) {
		List<Integer> out = new ArrayList<>();
		if (o.has(key)) for (JsonElement e : o.getAsJsonArray(key)) out.add(e.getAsInt());
		return out;
	}

	private static Map<Integer, Integer> resetPercent(JsonObject o) {
		Map<Integer, Integer> out = new HashMap<>();
		if (o.has("resetPercent")) for (var e : o.getAsJsonObject("resetPercent").entrySet()) out.put(Integer.parseInt(e.getKey()), e.getValue().getAsInt());
		return out;
	}

	private static boolean bool(JsonObject o, String key, boolean fallback) {
		return o.has(key) ? o.get(key).getAsBoolean() : fallback;
	}

	private static List<Effect> effects(JsonObject o) {
		List<Effect> out = new ArrayList<>();
		if (!o.has("effects")) return out;
		for (JsonElement e : o.getAsJsonArray("effects")) {
			JsonObject eo = e.getAsJsonObject();
			out.add(new Effect(eo.get("name").getAsString(), eo.get("kind").getAsString(), eo.get("percent").getAsInt()));
		}
		return out;
	}

	private static String str(JsonObject o, String key) {
		return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : null;
	}

	private static float[] floats(JsonArray a) {
		return new float[] {a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
	}

	/** Skyblock turns plants by 90° · ((z − x) mod 4): the offset of a stand after that turn. */
	public static double[] turned(double x, double y, double z, int quarterTurns) {
		return switch (Math.floorMod(quarterTurns, 4)) {
			case 1 -> new double[] {-z, y, x};
			case 2 -> new double[] {-x, y, -z};
			case 3 -> new double[] {z, y, -x};
			default -> new double[] {x, y, z};
		};
	}

	public static int quarterTurnsAt(int x, int z) {
		return Math.floorMod(z - x, 4);
	}
}
