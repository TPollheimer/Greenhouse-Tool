package at.tpollheimer.greenhousetool.flow;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import at.tpollheimer.greenhousetool.api.FlowDetail;
import at.tpollheimer.greenhousetool.api.Json;
import at.tpollheimer.greenhousetool.data.GameData;

/**
 * Checks a flow step's exits against the plot, with the rules of SkyShards' flow runner ({@code flow/triggers.ts}).
 * Pure: everything about the game comes in through {@link View}. What the mod can't see (sacks, collected totals,
 * scripts, a plant that decayed) is {@link Tri#UNKNOWN}: the player decides those and moves on with ▶.
 */
public final class FlowConditions {
	public enum Tri {
		TRUE, FALSE, UNKNOWN
	}

	/** What a condition can look at. */
	public interface View {
		List<PlotMatch.Plant> plants();

		/** The step's layout as it lies on the plot, or null if the step has none. */
		PlotMatch.Result layout();

		int cyclesInStep();

		int harvested(String id);

		int spawned(String id);

		/** How many are in your inventory (sacks not counted), or null if unknown. */
		Integer inventory(String id);

		/** Whether something actually decays within that many growth cycles. */
		Tri decaysWithin(int cycles);

		/** Times this step was entered (this time included) since {@code sinceStep} was last entered, or ever (null). */
		int stepVisits(String sinceStep);
	}

	/** One exit: whether it holds, what it says, where it leads (-1: stays on this step), and progress so far. */
	public record Exit(Tri state, String text, int to, String progress) {
	}

	private FlowConditions() {
	}

	/** Each exit of a step, in order. The first one that holds is the way out. */
	public static List<Exit> exits(FlowDetail.PlotFlow plot, int stepIndex, View v) {
		List<Exit> out = new ArrayList<>();
		if (stepIndex < 0 || stepIndex >= plot.steps.size()) return out;
		FlowDetail.Step step = plot.steps.get(stepIndex);
		for (int i = 0; i < step.exitSpecs.size(); i++) {
			JsonObject e = step.exitSpecs.get(i);
			JsonArray when = e.has("when") && e.get("when").isJsonArray() ? e.getAsJsonArray("when") : new JsonArray();
			List<String> progress = new ArrayList<>();
			Tri state = all(when, Json.str(e, "match", "all"), v, progress);
			String text = i < step.exits.size() ? step.exits.get(i) : "";
			out.add(new Exit(state, text, target(plot, stepIndex, Json.str(e, "to", null)), String.join(", ", progress)));
		}
		return out;
	}

	/** The first exit that holds, or null. */
	public static Exit firstMet(List<Exit> exits) {
		for (Exit e : exits) if (e.state() == Tri.TRUE) return e;
		return null;
	}

	/** The step that comes after this one: where its first exit leads (without exits: the next one), -1 = none. */
	static int next(FlowDetail.PlotFlow plot, int stepIndex) {
		for (JsonObject e : plot.steps.get(stepIndex).exitSpecs) {
			int to = target(plot, stepIndex, Json.str(e, "to", null));
			if (to >= 0 && to != stepIndex) return to;
		}
		int to = target(plot, stepIndex, null);
		return to == stepIndex ? -1 : to;
	}

	/** Where an exit leads: the named step, else the next one, else (looping) the first; -1 = stay. */
	static int target(FlowDetail.PlotFlow plot, int index, String to) {
		if (to != null) return plot.indexOf(to);
		if (index + 1 < plot.steps.size()) return index + 1;
		return plot.loop && !plot.steps.isEmpty() ? 0 : -1;
	}

	/** A list combined by "all"/"any"; an empty list never holds. */
	static Tri all(JsonArray list, String match, View v, List<String> progress) {
		if (list.isEmpty()) return Tri.FALSE;
		boolean any = "any".equals(match);
		boolean unknown = false;
		for (JsonElement el : list) {
			Tri t = one(el.getAsJsonObject(), v, progress);
			if (any && t == Tri.TRUE) return Tri.TRUE;
			if (!any && t == Tri.FALSE) return Tri.FALSE;
			if (t == Tri.UNKNOWN) unknown = true;
		}
		if (unknown) return Tri.UNKNOWN;
		return any ? Tri.FALSE : Tri.TRUE;
	}

	static Tri one(JsonObject c, View v, List<String> progress) {
		String kind = Json.str(c, "kind", "");
		String id = Json.str(c, "mutationId", Json.str(c, "kindId", Json.str(c, "item", "")));
		int count = Json.integer(c, "count", 1);
		int qty = Json.integer(c, "qty", 0);
		int stage = Json.integer(c, "stage", 0);
		switch (kind) {
			case "group": {
				JsonArray of = c.has("of") && c.get("of").isJsonArray() ? c.getAsJsonArray("of") : new JsonArray();
				return all(of, Json.str(c, "match", "all"), v, progress);
			}
			case "cycles": {
				int n = Json.integer(c, "n", 0);
				progress.add(Math.min(v.cyclesInStep(), n) + "/" + n + " cycles");
				return of(v.cyclesInStep() >= n);
			}
			case "inventoryAtLeast": {
				Integer have = v.inventory(id);
				if (have != null) progress.add(have + "/" + qty + " " + GameData.name(id) + " in inventory");
				return have != null && have >= qty ? Tri.TRUE : Tri.UNKNOWN; // the rest may be in your sacks
			}
			case "inventoryBelow": {
				Integer have = v.inventory(id);
				if (have != null) progress.add(have + " " + GameData.name(id) + " in inventory");
				return have != null && have >= qty ? Tri.FALSE : Tri.UNKNOWN;
			}
			case "layoutShort": {
				PlotMatch.Result r = v.layout();
				return r == null || r.missing().isEmpty() ? Tri.FALSE : Tri.UNKNOWN;
			}
			case "allFullyGrown": {
				List<PlotMatch.Plant> g = growable(v);
				int grown = 0;
				for (PlotMatch.Plant p : g) if (p.grown()) grown++;
				progress.add(grown + "/" + g.size() + " grown");
				return of(!g.isEmpty() && grown == g.size());
			}
			case "noneFullyGrown": {
				for (PlotMatch.Plant p : growable(v)) if (p.grown()) return Tri.FALSE;
				return Tri.TRUE;
			}
			case "fullyGrown": {
				int need = Math.max(1, count), n = 0;
				for (PlotMatch.Plant p : growable(v)) if (p.mutation() && p.id().equals(id) && p.grown()) n++;
				progress.add(Math.min(n, need) + "/" + need + " " + GameData.name(id) + " grown");
				return of(n >= need);
			}
			case "mutationHarvested": {
				int n = v.harvested(id);
				progress.add(Math.min(n, count) + "/" + count + " harvested");
				return of(n >= count);
			}
			case "mutationSpawned": {
				int n = v.spawned(id);
				progress.add(Math.min(n, count) + "/" + count + " spawned");
				return of(n >= count);
			}
			case "lowestStageAtLeast":
				return of(lowestAtLeast(v, id, stage, progress));
			case "lowestStageBelow":
				return of(!lowestAtLeast(v, id, stage, progress));
			case "highestStageAtLeast":
				return of(highestAtLeast(v, id, stage, progress));
			case "highestStageBelow":
				return of(!highestAtLeast(v, id, stage, progress));
			case "targetsFilled": {
				PlotMatch.Result r = v.layout();
				if (r == null || r.targets() == 0) return Tri.FALSE;
				int need = count <= 0 ? r.targets() : count;
				progress.add(Math.min(r.filled(), need) + "/" + need + " targets");
				return of(r.filled() >= need);
			}
			case "decayImminent":
				return v.decaysWithin(Json.integer(c, "withinCycles", 1));
			case "stepVisits": {
				int n = v.stepVisits(c.has("sinceStep") ? Json.str(c, "sinceStep", null) : null), need = Math.max(1, count);
				progress.add(Math.min(n, need) + "/" + need + " visits");
				return of(n >= need);
			}
			default:
				// collectedAtLeast, plantDecayed, script and anything new: the mod can't tell
				return Tri.UNKNOWN;
		}
	}

	/** Base crops and mutations that grew here (not the ones you placed for the layout); Dead Plants left out. */
	static List<PlotMatch.Plant> growable(View v) {
		PlotMatch.Result r = v.layout();
		boolean[][] input = new boolean[10][10];
		if (r != null) for (var p : r.placed()) if (!p.target() && p.row() < 10 && p.col() < 10) input[p.row()][p.col()] = true;
		List<PlotMatch.Plant> out = new ArrayList<>();
		for (PlotMatch.Plant p : v.plants()) {
			if (p.id().equals("dead_plant")) continue;
			boolean placedByYou = p.mutation() && (r != null ? inGrid(p) && input[p.row()][p.col()] : p.placed());
			if (!placedByYou) out.add(p);
		}
		return out;
	}

	private static boolean lowestAtLeast(View v, String id, int stage, List<String> progress) {
		int n = 0, low = Integer.MAX_VALUE;
		for (PlotMatch.Plant p : v.plants()) {
			if (!p.id().equals(id)) continue;
			n++;
			low = Math.min(low, p.stage());
		}
		if (n > 0) progress.add("lowest " + low + "/" + stage);
		return n > 0 && low >= stage;
	}

	private static boolean highestAtLeast(View v, String id, int stage, List<String> progress) {
		int high = -1;
		for (PlotMatch.Plant p : v.plants()) if (p.id().equals(id)) high = Math.max(high, p.stage());
		if (high >= 0) progress.add("highest " + high + "/" + stage);
		return high >= stage;
	}

	private static boolean inGrid(PlotMatch.Plant p) {
		return p.row() >= 0 && p.col() >= 0 && p.row() < 10 && p.col() < 10;
	}

	private static Tri of(boolean b) {
		return b ? Tri.TRUE : Tri.FALSE;
	}
}
