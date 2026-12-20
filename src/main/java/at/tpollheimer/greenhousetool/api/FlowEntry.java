package at.tpollheimer.greenhousetool.api;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import at.tpollheimer.greenhousetool.data.GameData;

/** One row of the SkyShards flow rankings ({@code GET https://api.skyshards.com/flows}). */
public final class FlowEntry {
	public String id = "";
	public String title = "";
	public String excerpt = "";
	public String author = "";
	public int plots;
	public int likes;
	public boolean stale;
	public boolean estimated;
	/** Null until the server has verified the flow at this board / frequency. */
	public Map<String, Double> produced;
	public double uptime;
	public double effortAvg;
	public List<String> targets = new ArrayList<>();
	public List<String> inputs = new ArrayList<>();
	/** Items you need before the flow can start (ironman "starting items"). */
	public Map<String, Double> startingItems = new LinkedHashMap<>();
	/** Per-plot target / placed counts from the summary, keyed by plot id. */
	public Map<Integer, Map<String, Integer>> plotTargets = new LinkedHashMap<>();
	public Map<Integer, Map<String, Integer>> plotPlaced = new LinkedHashMap<>();
	/** Output per day at every login frequency, keyed by "every". */
	public Map<Integer, Map<String, Double>> curve = new LinkedHashMap<>();
	public String thumbCode;
	public boolean scripted;

	// derived
	public double coinsPerDay;
	public String mainTarget;
	public double mainTargetPerDay;

	public static FlowEntry parse(JsonObject o) {
		FlowEntry e = new FlowEntry();
		e.id = Json.str(o, "id", "");
		e.title = Json.str(o, "title", "(untitled)");
		e.excerpt = Json.str(o, "excerpt", "");
		JsonObject author = Json.obj(o, "author");
		e.author = author == null ? "?" : Json.str(author, "name", "?");
		e.plots = Json.integer(o, "plots", 3);
		e.likes = Json.integer(o, "likes", 0);
		e.stale = Json.bool(o, "stale");
		e.estimated = Json.bool(o, "estimated");

		JsonObject cell = Json.obj(o, "cell");
		if (cell != null) {
			e.produced = Json.numberMap(Json.obj(cell, "produced"));
			e.uptime = Json.num(cell, "uptime", 0);
			JsonObject effort = Json.obj(cell, "effort");
			if (effort != null) e.effortAvg = Json.num(effort, "avg", 0);
		}
		JsonObject effort = Json.obj(o, "effort");
		if (e.effortAvg == 0 && effort != null) e.effortAvg = Json.num(effort, "avg", 0);

		JsonObject summary = Json.obj(o, "summary");
		if (summary != null) {
			e.targets = Json.strings(summary, "targets");
			e.inputs = Json.strings(summary, "inputs");
			e.scripted = Json.bool(summary, "scripted");
			if (summary.has("plots") && summary.get("plots").isJsonArray()) {
				for (JsonElement pe : summary.getAsJsonArray("plots")) {
					JsonObject p = pe.getAsJsonObject();
					int id = Json.integer(p, "id", e.plotTargets.size() + 1);
					e.plotTargets.put(id, Json.intMap(Json.obj(p, "targets")));
					Map<String, Integer> placed = Json.intMap(Json.obj(p, "placed"));
					Json.intMap(Json.obj(p, "crops")).forEach((k, v) -> placed.merge(k, v, Integer::sum));
					e.plotPlaced.put(id, placed);
					if (e.thumbCode == null && p.has("thumb") && p.get("thumb").isJsonPrimitive()) e.thumbCode = p.get("thumb").getAsString();
				}
			}
		}
		JsonObject thumb = Json.obj(o, "thumb");
		if (thumb != null) {
			JsonObject layout = Json.obj(thumb, "layout");
			if (layout != null && layout.has("code")) e.thumbCode = layout.get("code").getAsString();
		}

		JsonObject prep = Json.obj(o, "prep");
		if (prep != null) e.startingItems = Json.numberMap(Json.obj(prep, "kit"));

		JsonObject curve = Json.obj(o, "curve");
		if (curve != null) {
			for (Map.Entry<String, JsonElement> c : curve.entrySet()) {
				try {
					int every = Integer.parseInt(c.getKey());
					if (c.getValue().isJsonObject()) e.curve.put(every, Json.numberMap(Json.obj(c.getValue().getAsJsonObject(), "produced")));
				} catch (NumberFormatException ignored) {
					// not a frequency key
				}
			}
		}
		e.derive();
		return e;
	}

	private void derive() {
		coinsPerDay = produced == null ? 0 : GameData.npcValue(produced);
		mainTarget = null;
		int best = -1;
		for (String t : targets) {
			int r = GameData.rarity(t).ordinal();
			if (GameData.rarity(t) == GameData.Rarity.NONE) r = -1;
			if (r > best || mainTarget == null) {
				best = r;
				mainTarget = t;
			}
		}
		mainTargetPerDay = mainTarget != null && produced != null ? produced.getOrDefault(mainTarget, 0.0) : 0;
	}

	public boolean verified() {
		return produced != null;
	}

	/** Coins per day at a login frequency from the curve, or -1 when unknown. */
	public double coinsAtEvery(int every) {
		Map<String, Double> p = curve.get(every);
		return p == null ? -1 : GameData.npcValue(p);
	}

	public String siteLink() {
		return "https://greenhouse.skyshards.com/flows/" + id;
	}

	public boolean matches(String query) {
		if (query == null || query.isBlank()) return true;
		String q = query.toLowerCase();
		if (title.toLowerCase().contains(q) || author.toLowerCase().contains(q)) return true;
		for (String t : targets) if (GameData.name(t).toLowerCase().contains(q)) return true;
		for (String t : inputs) if (GameData.name(t).toLowerCase().contains(q)) return true;
		return false;
	}
}
