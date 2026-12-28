package at.tpollheimer.greenhousetool.flow;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.api.FlowDetail;
import at.tpollheimer.greenhousetool.api.SkyShardsApi;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.data.GameData;
import at.tpollheimer.greenhousetool.data.Layout;
import at.tpollheimer.greenhousetool.integration.Hologram;
import at.tpollheimer.greenhousetool.plants.Greenhouses;
import at.tpollheimer.greenhousetool.plants.PlantStages;
import at.tpollheimer.greenhousetool.plants.PlantTimers;
import at.tpollheimer.greenhousetool.plants.ProfileData;
import at.tpollheimer.greenhousetool.plants.StageMatcher;
import at.tpollheimer.greenhousetool.plants.Usage;
import at.tpollheimer.greenhousetool.tracker.TrackerData;
import at.tpollheimer.greenhousetool.util.SafeFiles;

/**
 * Follows the tracked SkyShards flow on each greenhouse, against what's actually planted: which step a plot is on
 * (found by comparing the plot with every step's layout, then carried on by the step's exits), how well the plot
 * fits that step, and which exit is met. When a step is done it says so once in chat and, if the flow's layout is on
 * the plot, shows the next one. It only reads the plot and the flow: nothing is clicked, planted or sent.
 * <p>
 * Spawns and harvests for "N spawned" / "N harvested" exits are counted between plot readings: a mutation that turns
 * up where you didn't place one has spawned; a grown one that's gone (and not a Dead Plant now) was harvested.
 */
public final class FlowFollow {
	/** One greenhouse's place in the flow. Saved per SkyBlock profile. */
	public static final class State {
		public String flowId;
		public int plot = -1, step = -1;
		public long enteredAt;
		public Map<String, Integer> spawned = new HashMap<>(), harvested = new HashMap<>();
		/** "id@row,col" -> was grown, as last read. */
		public Map<String, Boolean> present = new HashMap<>();
		public List<String> history = new ArrayList<>();
		/** The step was picked by hand (◀ ▶ or a command): don't look for a better-fitting one. */
		public boolean picked;
	}

	/** What the hologram panel shows for the plot you're on. */
	public record Status(String flowTitle, int plotId, int plotCount, int step, int stepCount, String stepTitle, String note,
			PlotMatch.Result match, List<FlowConditions.Exit> exits, String problem) {
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	/** Only switch to another step by how the plot looks when it fits that one this well… */
	static final double SWITCH_FIT = 0.9;
	/** …and the current one this badly. */
	static final double STALE_FIT = 0.5;
	private static final int HISTORY = 40;

	private static Map<String, State> states = new HashMap<>();
	private static volatile Status status;
	private static String corner;
	private static int cornerX, cornerZ;
	private static List<PlotMatch.Plant> lastPlants = List.of();
	private static boolean dirty;
	private static long lastSave;
	private static final Map<String, String> ids = new HashMap<>();

	private FlowFollow() {
	}

	/** The plot you're on, or null (nothing tracked, following off, flow not loaded yet). */
	public static Status status() {
		return status;
	}

	/** Left the Garden: nothing to show. */
	public static void leave() {
		status = null;
		corner = null;
		if (dirty) save();
	}

	// ---- Reading the plot ------------------------------------------------------------------------------------------

	/** After each reading of the plot you're on ({@code settled}: fully loaded, safe to count spawns and harvests). */
	public static void onScan(int cx, int cz, List<StageMatcher.Found> found, boolean settled, long now) {
		ModConfig cfg = ModConfig.get();
		if (!cfg.flowFollow || cfg.activeFlowId == null || !ProfileData.ready()) {
			status = null;
			return;
		}
		cornerX = cx;
		cornerZ = cz;
		corner = Greenhouses.keyOf(cx, cz);
		FlowDetail flow = flow(cfg.activeFlowId);
		if (flow == null) {
			status = new Status(cfg.activeFlowTitle == null ? "" : cfg.activeFlowTitle, 0, 0, -1, 0, "", "", null, List.of(), "Loading the flow from SkyShards…");
			return;
		}
		List<PlotMatch.Plant> plants = plants(found);
		lastPlants = plants;
		State s = states.get(corner);
		if (s != null && (!flow.id.equals(s.flowId) || s.plot >= flow.plots.size() || s.step >= flow.plots.get(s.plot).steps.size())) s = null;
		if (s == null) {
			if (!settled) {
				status = new Status(flow.title, 0, flow.plots.size(), -1, 0, "", "", null, List.of(), "Reading the plot…");
				return;
			}
			s = detect(flow, plants, now);
			if (s == null) {
				states.remove(corner);
				status = new Status(flow.title, 0, flow.plots.size(), -1, 0, "", "", null, List.of(),
						plants.isEmpty() ? "Empty plot: pick a layout with ◀ ▶ to start" : "No step of this flow fits this plot");
				return;
			}
			states.put(corner, s);
			dirty = true;
		} else if (settled && !s.picked) {
			movedOn(flow, s, plants, now);
		}
		evaluate(flow, s, plants, settled, now);
	}

	/** Works out the step and what it takes to leave it; counts spawns and harvests; announces a finished step. */
	private static void evaluate(FlowDetail flow, State s, List<PlotMatch.Plant> plants, boolean settled, long now) {
		FlowDetail.PlotFlow plot = flow.plots.get(s.plot);
		FlowDetail.Step step = plot.steps.get(s.step);
		PlotMatch.Result match = step.layout == null ? null : wayOf(flow, s, plants);
		if (settled) count(s, plants, match);
		List<FlowConditions.Exit> exits = FlowConditions.exits(plot, s.step, view(s, plants, match, now));
		FlowConditions.Exit met = FlowConditions.firstMet(exits);
		if (settled && met != null && met.to() >= 0 && met.to() != s.step) {
			String from = step.title(s.step);
			enter(s, plot, met.to(), now, false);
			announce(flow, s, from, met);
			save();
			// Show where it goes now, with the new step's layout
			evaluate(flow, s, plants, false, now);
			return;
		}
		status = new Status(flow.title, plot.id, flow.plots.size(), s.step, plot.steps.size(), step.title(s.step), step.note, match, exits, null);
		if (dirty && now - lastSave > 30_000) save();
	}

	/** How the plot fits its step, laid on it the way the plot is turned (the same way as the layout shown on it). */
	private static PlotMatch.Result wayOf(FlowDetail flow, State s, List<PlotMatch.Plant> plants) {
		Layout l = flow.plots.get(s.plot).steps.get(s.step).layout;
		return ModConfig.get().layoutAutoTurn ? PlotMatch.match(l, plants, Hologram.wayFor(flow, s.plot, s.step, plants)) : PlotMatch.best(l, plants);
	}

	/** The step whose layout fits the plot best (an empty plot fits none). */
	static State detect(FlowDetail flow, List<PlotMatch.Plant> plants, long now) {
		if (plants.isEmpty()) return null;
		int bestPlot = -1, bestStep = -1;
		double best = 0.5; // less than half of it there: not this flow
		for (int p = 0; p < flow.plots.size(); p++) {
			List<FlowDetail.Step> steps = flow.plots.get(p).steps;
			for (int i = 0; i < steps.size(); i++) {
				Layout l = steps.get(i).layout;
				if (l == null) continue;
				double score = PlotMatch.best(l, plants).score();
				if (score > best + 1e-9) {
					best = score;
					bestPlot = p;
					bestStep = i;
				}
			}
		}
		if (bestPlot < 0) return null;
		State s = new State();
		s.flowId = flow.id;
		s.plot = bestPlot;
		enter(s, flow.plots.get(bestPlot), bestStep, now, false);
		s.present = presence(plants);
		return s;
	}

	/**
	 * The plot was switched to a later step by hand (without ◀ ▶): it fits that one well and the current one badly.
	 * Only forward, the nearest such step; steps that look the same are told apart by their exits.
	 */
	private static void movedOn(FlowDetail flow, State s, List<PlotMatch.Plant> plants, long now) {
		FlowDetail.PlotFlow plot = flow.plots.get(s.plot);
		Layout here = plot.steps.get(s.step).layout;
		if (here == null) return;
		double now0 = PlotMatch.best(here, plants).score();
		if (now0 >= STALE_FIT) return;
		int n = plot.steps.size();
		for (int d = 1; d < n; d++) {
			int i = s.step + d;
			if (i >= n) {
				if (!plot.loop) break;
				i -= n;
			}
			Layout l = plot.steps.get(i).layout;
			if (l == null) continue;
			double score = PlotMatch.best(l, plants).score();
			if (score >= SWITCH_FIT && score >= now0 + 0.25) {
				enter(s, plot, i, now, false);
				return;
			}
		}
	}

	static void enter(State s, FlowDetail.PlotFlow plot, int step, long now, boolean byHand) {
		s.step = step;
		s.enteredAt = now;
		s.spawned = new HashMap<>();
		s.harvested = new HashMap<>();
		s.picked = byHand;
		s.history.add(plot.steps.get(step).id);
		while (s.history.size() > HISTORY) s.history.removeFirst();
		dirty = true;
	}

	/** New mutations where you didn't place one have spawned; grown ones that are gone were harvested. */
	public static void count(State s, List<PlotMatch.Plant> plants, PlotMatch.Result match) {
		boolean[][] input = new boolean[10][10];
		if (match != null) for (Layout.Placement p : match.placed()) if (!p.target() && p.row() < 10 && p.col() < 10) input[p.row()][p.col()] = true;
		Map<String, Boolean> now = presence(plants);
		Map<String, String> atCell = new HashMap<>();
		for (PlotMatch.Plant p : plants) atCell.put(p.row() + "," + p.col(), p.id());
		for (PlotMatch.Plant p : plants) {
			if (!p.mutation() || p.id().equals("dead_plant") || input[p.row()][p.col()]) continue;
			if (!s.present.containsKey(cellKey(p))) {
				s.spawned.merge(p.id(), 1, Integer::sum);
				dirty = true;
			}
		}
		for (Map.Entry<String, Boolean> e : s.present.entrySet()) {
			if (now.containsKey(e.getKey()) || !e.getValue()) continue;
			String id = e.getKey().substring(0, e.getKey().indexOf('@'));
			String cell = e.getKey().substring(e.getKey().indexOf('@') + 1);
			if ("dead_plant".equals(atCell.get(cell))) continue; // it decayed
			String[] rc = cell.split(",");
			int r = Integer.parseInt(rc[0]), c = Integer.parseInt(rc[1]);
			if (!GameData.isMutation(id) || (r < 10 && c < 10 && input[r][c])) continue;
			s.harvested.merge(id, 1, Integer::sum);
			dirty = true;
		}
		if (!now.equals(s.present)) {
			s.present = now;
			dirty = true;
		}
	}

	public static Map<String, Boolean> presence(List<PlotMatch.Plant> plants) {
		Map<String, Boolean> m = new HashMap<>();
		for (PlotMatch.Plant p : plants) m.put(cellKey(p), p.grown());
		return m;
	}

	private static String cellKey(PlotMatch.Plant p) {
		return p.id() + "@" + p.row() + "," + p.col();
	}

	private static FlowConditions.View view(State s, List<PlotMatch.Plant> plants, PlotMatch.Result match, long now) {
		Map<String, Integer> inventory = inventory();
		return new FlowConditions.View() {
			public List<PlotMatch.Plant> plants() {
				return plants;
			}

			public PlotMatch.Result layout() {
				return match;
			}

			public int cyclesInStep() {
				return (int) PlantStages.ticksBetween(s.enteredAt, now, TrackerData.get().stageAnchor, ModConfig.get().cycleMillis());
			}

			public int harvested(String id) {
				return s.harvested.getOrDefault(id, 0);
			}

			public int spawned(String id) {
				return s.spawned.getOrDefault(id, 0);
			}

			public Integer inventory(String id) {
				return inventory == null ? null : inventory.getOrDefault(id, 0);
			}

			public FlowConditions.Tri decaysWithin(int cycles) {
				Greenhouses.Snapshot snap = Greenhouses.get(cornerX, cornerZ);
				if (snap == null) return FlowConditions.Tri.UNKNOWN;
				long limit = now + (long) cycles * ModConfig.get().cycleMillis();
				for (Greenhouses.PlantSnap p : snap.plants) {
					if ("Dead Plant".equals(p.crop) || Greenhouses.decayTime(p) <= 0) continue;
					if (Greenhouses.decayTime(p) <= limit) return FlowConditions.Tri.TRUE;
				}
				return FlowConditions.Tri.FALSE;
			}

			public int stepVisits(String since) {
				return visits(s.history, since);
			}
		};
	}

	/** Entries into the current step (the last one in the history) since {@code since} was last entered, or ever. */
	public static int visits(List<String> history, String since) {
		if (history.isEmpty()) return 0;
		String current = history.getLast();
		int n = 0;
		for (int i = history.size() - 1; i >= 0; i--) {
			if (history.get(i).equals(current)) n++;
			if (since != null && history.get(i).equals(since)) break;
		}
		return n;
	}

	static Map<String, Integer> inventory() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return null;
		Map<String, Integer> out = new HashMap<>();
		var inv = mc.player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack st = inv.getItem(i);
			if (st.isEmpty()) continue;
			out.merge(GameData.idFromDisplayName(st.getHoverName().getString()), st.getCount(), Integer::sum);
		}
		return out;
	}

	/** The plants read off the plot, as layout items (pieces the layout codes don't know are left out). */
	public static List<PlotMatch.Plant> plants(List<StageMatcher.Found> found) {
		List<PlotMatch.Plant> out = new ArrayList<>();
		for (StageMatcher.Found f : found) {
			String id = idOf(f.crop().name());
			if (id == null) continue;
			out.add(new PlotMatch.Plant(id, f.z(), f.x(), Math.max(1, f.crop().w()), PlantTimers.stageNow(f), f.crop().maxStage(), f.crop().mutation(), f.placed()));
		}
		return out;
	}

	/** Stage-table name ("Do-not-eat-shroom") -> layout item id, or null if layouts don't have it. */
	public static String idOf(String cropName) {
		return ids.computeIfAbsent(cropName, n -> {
			String id = GameData.idForName(n);
			return id != null && GameData.paletteIndex(id) >= 0 ? id : "";
		}).transform(s -> s.isEmpty() ? null : s);
	}

	private static FlowDetail flow(String id) {
		CompletableFuture<FlowDetail> f = SkyShardsApi.detail(id);
		return f.isDone() && !f.isCompletedExceptionally() ? f.getNow(null) : null;
	}

	/** "Flow: step 3/5 · Grow" for a greenhouse following the tracked flow, or null. */
	public static String stepFor(int cx, int cz) {
		ModConfig cfg = ModConfig.get();
		State s = states.get(Greenhouses.keyOf(cx, cz));
		FlowDetail flow = cfg.activeFlowId == null ? null : flow(cfg.activeFlowId);
		if (!cfg.flowFollow || s == null || flow == null || !flow.id.equals(s.flowId) || s.plot >= flow.plots.size()) return null;
		FlowDetail.PlotFlow plot = flow.plots.get(s.plot);
		if (s.step < 0 || s.step >= plot.steps.size()) return null;
		return "Flow: " + (flow.plots.size() > 1 ? "plot " + plot.id + " · " : "") + "step " + (s.step + 1) + "/" + plot.steps.size() + " · " + plot.steps.get(s.step).title(s.step);
	}

	/** Mutations (by layout id) a greenhouse following the tracked flow still needs, for its step and the next. */
	static Map<String, Integer> toPlace(Greenhouses.Snapshot snap, long now) {
		ModConfig cfg = ModConfig.get();
		State s = states.get(Greenhouses.keyOf(snap.cornerX, snap.cornerZ));
		FlowDetail flow = cfg.activeFlowId == null ? null : flow(cfg.activeFlowId);
		if (!cfg.flowFollow || s == null || flow == null || !flow.id.equals(s.flowId) || s.plot >= flow.plots.size()) return Map.of();
		FlowDetail.PlotFlow plot = flow.plots.get(s.plot);
		if (s.step < 0 || s.step >= plot.steps.size()) return Map.of();
		List<PlotMatch.Plant> plants = new ArrayList<>();
		for (Greenhouses.PlantSnap p : snap.plants) {
			String id = idOf(p.crop);
			if (id != null) plants.add(new PlotMatch.Plant(id, p.z, p.x, Math.max(1, p.w), Greenhouses.stageNow(snap, p, now), p.max, p.mutation, p.placed));
		}
		return KeepList.toPlace(plot, s.step, plants);
	}

	// ---- Steering by hand ------------------------------------------------------------------------------------------

	/** ◀ ▶ while following: the previous / next step of this plot's flow, with its layout. True if handled. */
	public static boolean move(int direction) {
		State s = corner == null ? null : states.get(corner);
		FlowDetail flow = ModConfig.get().activeFlowId == null ? null : flow(ModConfig.get().activeFlowId);
		if (s == null || flow == null || !flow.id.equals(s.flowId)) return false;
		FlowDetail.PlotFlow plot = flow.plots.get(s.plot);
		int n = plot.steps.size();
		if (n == 0) return false;
		enter(s, plot, Math.floorMod(s.step + direction, n), System.currentTimeMillis(), true);
		s.present = presence(lastPlants);
		Hologram.showStep(flow, s.plot, s.step);
		refresh(flow, s);
		return true;
	}

	/** A layout of the tracked flow was put on the plot you're on (from the window): follow that step from now on. */
	public static void picked(FlowDetail flow, int plotIndex, int stepIndex) {
		ModConfig cfg = ModConfig.get();
		if (corner == null || flow == null || !flow.id.equals(cfg.activeFlowId) || plotIndex >= flow.plots.size()) return;
		FlowDetail.PlotFlow plot = flow.plots.get(plotIndex);
		if (stepIndex < 0 || stepIndex >= plot.steps.size()) return;
		State s = states.get(corner);
		if (s != null && flow.id.equals(s.flowId) && s.plot == plotIndex && s.step == stepIndex) return;
		if (s == null || !flow.id.equals(s.flowId)) {
			s = new State();
			s.flowId = flow.id;
			states.put(corner, s);
		}
		s.plot = plotIndex;
		enter(s, plot, stepIndex, System.currentTimeMillis(), true);
		s.present = presence(lastPlants);
		refresh(flow, s);
	}

	/** Forget this plot's step and look again at how the plot fits. */
	public static String redetect() {
		if (corner == null) return "Stand on a greenhouse plot first.";
		states.remove(corner);
		Hologram.forgetTurn();
		dirty = true;
		PlantTimers.onAction();
		return "Looking at this plot again.";
	}

	/** Shows the step this plot is on. */
	public static String showCurrent() {
		State s = corner == null ? null : states.get(corner);
		FlowDetail flow = ModConfig.get().activeFlowId == null ? null : flow(ModConfig.get().activeFlowId);
		if (s == null || flow == null || !flow.id.equals(s.flowId)) return "This plot isn't following a flow yet.";
		if (flow.plots.get(s.plot).steps.get(s.step).code == null) return "This step has no layout to show.";
		Hologram.showStep(flow, s.plot, s.step);
		return null;
	}

	private static void refresh(FlowDetail flow, State s) {
		dirty = true;
		evaluate(flow, s, lastPlants, false, System.currentTimeMillis());
	}

	private static void announce(FlowDetail flow, State s, String from, FlowConditions.Exit met) {
		FlowDetail.PlotFlow plot = flow.plots.get(s.plot);
		FlowDetail.Step next = plot.steps.get(s.step);
		ModConfig cfg = ModConfig.get();
		boolean show = cfg.flowAutoShow && Hologram.shown() && flow.id.equals(Hologram.flowId()) && next.code != null;
		if (show) Hologram.showStep(flow, s.plot, s.step);
		MutableComponent line = Component.literal("[Greenhouse Tool] ").withStyle(ChatFormatting.DARK_GREEN)
				.append(Component.literal("Plot " + Greenhouses.numberOf(cornerX, cornerZ) + ": \"" + from + "\" is done").withStyle(ChatFormatting.GRAY))
				.append(Component.literal(met.progress().isEmpty() ? "" : " (" + met.progress() + ")").withStyle(ChatFormatting.DARK_GRAY))
				.append(Component.literal(" → \"" + next.title(s.step) + "\"").withStyle(ChatFormatting.GREEN));
		if (show) line.append(Component.literal(" · layout shown").withStyle(ChatFormatting.GRAY));
		else if (next.code != null) {
			HoverEvent hover = new HoverEvent.ShowText(Component.literal("Put this step's layout on the plot"));
			line.append(Component.literal(" [Show layout]").withStyle(st -> st.withColor(ChatFormatting.AQUA)
					.withClickEvent(new ClickEvent.RunCommand("/ght flow show")).withHoverEvent(hover)));
		}
		Platform.message(line);
		Platform.pling();
	}

	// ---- Saving ----------------------------------------------------------------------------------------------------

	private static Path file() {
		Path dir = ProfileData.dir();
		return dir == null ? null : dir.resolve("flow-follow.json");
	}

	public static void load() {
		states = new HashMap<>();
		status = null;
		corner = null;
		dirty = false;
		Path f = file();
		if (f == null || !Files.exists(f)) return;
		try (Reader r = Files.newBufferedReader(f)) {
			Map<String, State> m = GSON.fromJson(r, new TypeToken<HashMap<String, State>>() {
			}.getType());
			if (m != null) states = new HashMap<>(m);
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Couldn't read flow-follow.json: {}", e.toString());
		}
	}

	public static void save() {
		dirty = false;
		lastSave = System.currentTimeMillis();
		Path f = file();
		if (f == null) return;
		try {
			SafeFiles.write(f, GSON.toJson(states));
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Couldn't save flow-follow.json: {}", e.toString());
		}
	}

	/** What the step this plot is on has where a plant stands: ingredient, target, or nothing about it. */
	public static Usage.InLayout inLayout(int cx, int cz, String crop, int row, int col) {
		Status s = status;
		if (s == null || s.match() == null || !Greenhouses.keyOf(cx, cz).equals(corner) || s.match().score() < STALE_FIT) return Usage.InLayout.NONE;
		String id = idOf(crop);
		if (id == null) return Usage.InLayout.NONE;
		for (Layout.Placement p : s.match().placed()) {
			if (p.row() == row && p.col() == col && PlotMatch.same(p.itemId(), id)) return p.target() ? Usage.InLayout.TARGET : Usage.InLayout.INGREDIENT;
		}
		return Usage.InLayout.NONE;
	}

	/** For the in-game test. */
	public static void setForTest(Status s) {
		status = s;
	}
}
