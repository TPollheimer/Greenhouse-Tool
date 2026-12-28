package at.tpollheimer.greenhousetool.flow;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import at.tpollheimer.greenhousetool.api.FlowDetail;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.data.GameData;
import at.tpollheimer.greenhousetool.plants.Greenhouses;

/**
 * Which mutations not to sell when you harvest: the ones your tracked flow still has you place (this step and the next
 * one, on every greenhouse), and one for each ingredient that may decay within a day.
 */
public final class KeepList {
	/** {@code flow} and {@code decay}: how many each reason asks for; {@code have}: in your inventory; {@code ready}: grown and ready now. */
	public record Item(String name, int flow, int decay, int have, int ready) {
		public int need() {
			return flow + decay;
		}

		/** How many you still have to put aside. */
		public int missing() {
			return Math.max(0, need() - have);
		}

		/** "Chloronite: keep 4 (3 for your flow, 1 to replace one that decays soon), you have 1" */
		public String why() {
			List<String> parts = new ArrayList<>();
			if (flow > 0) parts.add(flow + " for your flow");
			if (decay > 0) parts.add(decay + " to replace " + (decay == 1 ? "one that decays soon" : "ones that decay soon"));
			return name + ": keep " + need() + " (" + String.join(", ", parts) + "), you have " + have;
		}
	}

	private static List<Item> cached = List.of();
	private static long cachedAt;

	private KeepList() {
	}

	/** What's still missing, most first. Empty if it's turned off or you have it all. */
	public static List<Item> now(long now) {
		if (!ModConfig.get().keepList) return List.of();
		if (now - cachedAt < 1_000 && now >= cachedAt) return cached;
		cachedAt = now;
		Map<String, Integer> flow = new HashMap<>(), decay = new HashMap<>(), ready = new HashMap<>(), have = new HashMap<>();
		for (Greenhouses.Snapshot s : Greenhouses.all()) {
			FlowFollow.toPlace(s, now).forEach((id, n) -> flow.merge(GameData.name(id), n, Integer::sum));
			for (Greenhouses.PlantSnap p : s.plants) {
				if (!p.mutation) continue;
				if (Greenhouses.ready(s, p, now)) ready.merge(p.crop, 1, Integer::sum);
				else if ((p.ingredient || p.placed) && Greenhouses.decaysSoon(p, now)) decay.merge(p.crop, 1, Integer::sum);
			}
		}
		Map<String, Integer> inventory = FlowFollow.inventory();
		if (inventory != null) inventory.forEach((id, n) -> have.merge(GameData.name(id), n, Integer::sum));
		cached = of(flow, decay, have, ready);
		return cached;
	}

	/** Pure: everything by the mutation's name. */
	static List<Item> of(Map<String, Integer> flow, Map<String, Integer> decay, Map<String, Integer> have, Map<String, Integer> ready) {
		TreeSet<String> names = new TreeSet<>(flow.keySet());
		names.addAll(decay.keySet());
		List<Item> out = new ArrayList<>();
		for (String n : names) {
			Item i = new Item(n, flow.getOrDefault(n, 0), decay.getOrDefault(n, 0), have.getOrDefault(n, 0), ready.getOrDefault(n, 0));
			if (i.missing() > 0) out.add(i);
		}
		out.sort((a, b) -> Integer.compare(b.missing(), a.missing()));
		return out;
	}

	/** "4× Chloronite, 2× Duskbloom" */
	public static String text(List<Item> items) {
		StringBuilder b = new StringBuilder();
		for (Item i : items) b.append(b.isEmpty() ? "" : ", ").append(i.missing()).append("× ").append(i.name());
		return b.toString();
	}

	/** Only the ones you could put aside right now, because some are ready to harvest. */
	public static List<Item> harvestable(List<Item> items) {
		return items.stream().filter(i -> i.ready() > 0).toList();
	}

	/**
	 * Mutations a plot still needs for its step and the next one: for each kind the larger of the two, because what's
	 * planted now is usually still there for the next step.
	 */
	static Map<String, Integer> toPlace(FlowDetail.PlotFlow plot, int step, List<PlotMatch.Plant> plants) {
		Map<String, Integer> out = new HashMap<>();
		var here = plot.steps.get(step).layout;
		int turn = here == null ? -1 : PlotMatch.turnFor(plot.steps.stream().map(s -> s.layout).toList(), here, plants, null);
		int next = FlowConditions.next(plot, step);
		for (int i : new int[] {step, next}) {
			if (i < 0 || plot.steps.get(i).layout == null) continue;
			var layout = plot.steps.get(i).layout;
			PlotMatch.Result r = turn < 0 ? PlotMatch.best(layout, plants) : PlotMatch.match(layout, plants, turn);
			r.missing().forEach((id, n) -> {
				if (GameData.isMutation(id)) out.merge(id, n, Math::max);
			});
		}
		return out;
	}
}
