package at.tpollheimer.greenhousetool.api;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import at.tpollheimer.greenhousetool.data.GameData;
import at.tpollheimer.greenhousetool.data.Layout;

/** A flow's full guide ({@code GET https://api.skyshards.com/flows/{id}?seeds=0}): description and every plot's steps. */
public final class FlowDetail {
	public String id = "";
	public String title = "";
	public String description = "";
	public String author = "";
	public List<PlotFlow> plots = new ArrayList<>();
	/** The controller script's leading comment (how the flow is run), if any. */
	public List<String> scriptNotes = new ArrayList<>();

	public static final class PlotFlow {
		public int id;
		public boolean loop;
		public int startIndex;
		public List<Step> steps = new ArrayList<>();
		/** The plot script's leading comment block: authors explain the in-game actions there. */
		public List<String> scriptNotes = new ArrayList<>();
		public boolean scripted;

		/** Index of the step with this id, or -1. */
		public int indexOf(String stepId) {
			for (int i = 0; i < steps.size(); i++) if (steps.get(i).id.equals(stepId)) return i;
			return -1;
		}
	}

	public static final class Step {
		public String id = "";
		public String label = "";
		public String note = "";
		/** Share code, or null when the step uses an explicit spec. */
		public String code;
		public Layout layout;
		public List<String> exits = new ArrayList<>();
		/** The exits as SkyShards wrote them ({when, match, to, checkOnEntry}), in order, to check them on the plot. */
		public List<JsonObject> exitSpecs = new ArrayList<>();

		public String title(int index) {
			return label == null || label.isBlank() ? "Step " + (index + 1) : label;
		}

		/** Link Skyblocker's paste command understands (it reads the {@code layout=} parameter). */
		public String designerLink() {
			return code == null ? null : "https://greenhouse.skyshards.com/designer?layout=" + code;
		}
	}

	public static FlowDetail parse(JsonObject o) {
		FlowDetail d = new FlowDetail();
		d.id = Json.str(o, "id", "");
		d.title = Json.str(o, "title", "");
		d.description = Json.str(o, "description", "");
		JsonObject author = Json.obj(o, "author");
		d.author = author == null ? "?" : Json.str(author, "name", "?");
		JsonObject payload = Json.obj(o, "payload");
		if (payload == null) return d;
		JsonObject script = Json.obj(payload, "script");
		if (script != null) d.scriptNotes = leadingComment(Json.str(script, "source", ""));
		if (!payload.has("plots") || !payload.get("plots").isJsonArray()) return d;

		for (JsonElement pe : payload.getAsJsonArray("plots")) {
			JsonObject p = pe.getAsJsonObject();
			PlotFlow plot = new PlotFlow();
			plot.id = Json.integer(p, "id", d.plots.size() + 1);
			JsonObject plotScript = Json.obj(p, "script");
			if (plotScript != null) {
				plot.scripted = true;
				plot.scriptNotes = leadingComment(Json.str(plotScript, "source", ""));
			}
			JsonObject flow = Json.obj(p, "flow");
			if (flow != null) {
				plot.loop = Json.bool(flow, "loop");
				plot.startIndex = Json.integer(flow, "startIndex", 0);
				if (flow.has("steps") && flow.get("steps").isJsonArray()) {
					for (JsonElement se : flow.getAsJsonArray("steps")) plot.steps.add(parseStep(se.getAsJsonObject()));
				}
			}
			d.plots.add(plot);
		}
		// exit texts need the step titles of the whole plot
		for (PlotFlow plot : d.plots) {
			JsonArray rawSteps = null;
			for (JsonElement pe : payload.getAsJsonArray("plots")) {
				JsonObject p = pe.getAsJsonObject();
				if (Json.integer(p, "id", -1) == plot.id && Json.obj(p, "flow") != null) rawSteps = Json.obj(p, "flow").getAsJsonArray("steps");
			}
			if (rawSteps == null) continue;
			for (int i = 0; i < plot.steps.size() && i < rawSteps.size(); i++) {
				JsonObject rs = rawSteps.get(i).getAsJsonObject();
				Step step = plot.steps.get(i);
				if (rs.has("exits") && rs.get("exits").isJsonArray()) {
					for (JsonElement ee : rs.getAsJsonArray("exits")) {
						step.exits.add(exitText(plot, i, ee.getAsJsonObject()));
						step.exitSpecs.add(ee.getAsJsonObject());
					}
				}
				if (step.exits.isEmpty()) {
					step.exits.add(plot.steps.size() == 1 ? "Keep this layout running." : "Final step: the plot stays here.");
				}
			}
		}
		return d;
	}

	private static Step parseStep(JsonObject s) {
		Step step = new Step();
		step.id = Json.str(s, "id", "");
		step.label = Json.str(s, "label", "");
		JsonObject ui = Json.obj(s, "ui");
		if (ui != null) step.note = Json.str(ui, "note", "");
		JsonObject layout = Json.obj(s, "layout");
		if (layout != null) {
			if (layout.has("code")) {
				step.code = layout.get("code").getAsString();
				step.layout = Layout.decode(step.code);
			} else {
				try {
					step.layout = Layout.fromSpec(layout);
				} catch (Exception ignored) {
					// unreadable spec: shown as "no preview"
				}
			}
		}
		return step;
	}

	private static String stepName(PlotFlow plot, String stepId) {
		for (int i = 0; i < plot.steps.size(); i++) if (plot.steps.get(i).id.equals(stepId)) return plot.steps.get(i).title(i);
		return stepId;
	}

	/** "When 4 x Duskbloom harvested -> Step 2 (the following step)" */
	private static String exitText(PlotFlow plot, int index, JsonObject exit) {
		boolean last = index == plot.steps.size() - 1;
		String to = Json.str(exit, "to", null);
		String target;
		if (to != null) target = stepName(plot, to);
		else if (!last) target = plot.steps.get(index + 1).title(index + 1);
		else if (plot.loop) target = plot.steps.getFirst().title(0) + " (loops back)";
		else target = "stay on this step";
		String match = Json.str(exit, "match", "all");
		JsonArray when = exit.has("when") && exit.get("when").isJsonArray() ? exit.getAsJsonArray("when") : new JsonArray();
		String cond = when.isEmpty() ? "never" : conditions(plot, when, match);
		return (Json.bool(exit, "checkOnEntry") ? "[on arrival] " : "") + "When " + cond + " \u2192 " + target;
	}

	private static String conditions(PlotFlow plot, JsonArray list, String match) {
		StringBuilder sb = new StringBuilder();
		for (JsonElement e : list) {
			if (!sb.isEmpty()) sb.append("any".equals(match) ? " or " : " and ");
			sb.append(condition(plot, e.getAsJsonObject()));
		}
		return sb.toString();
	}

	private static String condition(PlotFlow plot, JsonObject c) {
		String kind = Json.str(c, "kind", "");
		String item = GameData.name(Json.str(c, "item", Json.str(c, "mutationId", Json.str(c, "kindId", "?"))));
		int count = Json.integer(c, "count", 1);
		int qty = Json.integer(c, "qty", 0);
		int stage = Json.integer(c, "stage", 0);
		return switch (kind) {
			case "group" -> {
				JsonArray of = c.has("of") && c.get("of").isJsonArray() ? c.getAsJsonArray("of") : new JsonArray();
				yield of.isEmpty() ? "(empty group)" : "(" + conditions(plot, of, Json.str(c, "match", "all")) + ")";
			}
			case "cycles" -> Json.integer(c, "n", 0) + " cycles in step";
			case "inventoryAtLeast" -> "you have " + qty + "+ " + item;
			case "inventoryBelow" -> "you have fewer than " + qty + " " + item;
			case "collectedAtLeast" -> "collected " + qty + "+ " + item + " in total";
			case "layoutShort" -> "you can't fill the layout";
			case "allFullyGrown" -> "everything is fully grown";
			case "noneFullyGrown" -> "nothing is fully grown";
			case "fullyGrown" -> (count > 1 ? count + " x " : "") + item + " fully grown";
			case "mutationHarvested" -> count + " x " + item + " harvested";
			case "mutationSpawned" -> count + " x " + item + " spawned";
			case "lowestStageAtLeast" -> "every " + item + " at stage " + stage + "+";
			case "lowestStageBelow" -> "some " + item + " below stage " + stage;
			case "highestStageAtLeast" -> "some " + item + " at stage " + stage + "+";
			case "highestStageBelow" -> "every " + item + " below stage " + stage;
			case "targetsFilled" -> count <= 0 ? "every target is filled" : count + " targets filled";
			case "decayImminent" -> "something decays within " + Json.integer(c, "withinCycles", 1) + " cycles";
			case "plantDecayed" -> "a " + item + " decayed";
			case "stepVisits" -> "entered this step " + count + "+ times" + (c.has("sinceStep") ? " since " + stepName(plot, Json.str(c, "sinceStep", "")) : "");
			case "script" -> "script condition";
			default -> kind;
		};
	}

	/** The comment block at the top of a script, without the comment markers and rule lines. */
	private static List<String> leadingComment(String source) {
		List<String> out = new ArrayList<>();
		for (String line : source.split("\n")) {
			String t = line.strip();
			if (t.isEmpty() && out.isEmpty()) continue;
			if (!t.startsWith("//")) break;
			t = t.substring(2).strip();
			if (t.matches("[=\\-_*#]{4,}")) continue;
			out.add(t);
		}
		while (!out.isEmpty() && out.getLast().isEmpty()) out.removeLast();
		return out;
	}
}
