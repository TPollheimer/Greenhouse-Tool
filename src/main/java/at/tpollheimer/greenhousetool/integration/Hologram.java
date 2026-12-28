package at.tpollheimer.greenhousetool.integration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import at.tpollheimer.greenhousetool.api.FlowDetail;
import at.tpollheimer.greenhousetool.api.SkyShardsApi;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.flow.FlowFollow;
import at.tpollheimer.greenhousetool.flow.PlotMatch;
import at.tpollheimer.greenhousetool.plants.PlantTimers;

/**
 * The layout Skyblocker is showing on the plot, so it can be rotated, mirrored, hidden and switched to the flow's
 * other layouts with keybinds, without opening the window.
 * <p>
 * Skyblocker forgets rotation and mirroring when a new layout is pasted, so they're kept here and replayed after
 * each paste. The transform is "mirror first (if mirrored), then turn right {@code turns} times".
 */
public final class Hologram {
	private static FlowDetail detail;
	private static int plot, step, turns;
	private static boolean mirrored, shown, loading;
	/** The plot the layout was turned for, and whether that was before it had fully loaded (then it's checked again). */
	private static String turnedFor;
	private static boolean checkAgain;
	/** Turned by hand (this session): "plot|flow" -> way. That's kept, whatever the plot looks like. */
	private static final Map<String, Integer> byHand = new HashMap<>();

	private Hologram() {
	}

	/** Pastes a flow's layout (from the window's "Show on plot"), turned to fit what's already planted. */
	public static void show(FlowDetail flow, int plotIndex, int stepIndex) {
		detail = flow;
		plot = plotIndex;
		step = stepIndex;
		turnToFit();
		paste();
		FlowFollow.picked(flow, plotIndex, stepIndex);
	}

	/**
	 * Puts a step's layout on the plot while following a flow, turned the way this plot is set up (or the way you
	 * turned the last one here).
	 */
	public static void showStep(FlowDetail flow, int plotIndex, int stepIndex) {
		detail = flow;
		plot = plotIndex;
		step = stepIndex;
		turnToFit();
		paste();
	}

	/** Turns (and mirrors) the layout the way the plot is set up; unturned if nothing there tells. */
	private static void turnToFit() {
		String here = PlantTimers.plotKey();
		int before = way();
		boolean samePlot = here != null && here.equals(turnedFor);
		int t = step() == null ? 0 : wayFor(detail, plot, step, PlantTimers.onPlot());
		turns = t % 4;
		mirrored = t >= 4;
		turnedFor = here;
		checkAgain = here != null && !PlantTimers.settled() && !byHand.containsKey(handKey(detail));
		if (!checkAgain && !(samePlot && before == t)) sayTurned(t);
	}

	/** Once the plot has fully loaded: was the turn right? If not, puts the layout on it the right way. */
	public static void onSettled() {
		if (!checkAgain) return;
		checkAgain = false;
		if (!shown || step() == null || !Objects.equals(PlantTimers.plotKey(), turnedFor)) return;
		int t = wayFor(detail, plot, step, PlantTimers.onPlot());
		if (t != way()) {
			turns = t % 4;
			mirrored = t >= 4;
			paste();
		}
		sayTurned(t);
	}

	/** Which way a flow's layouts lie on the plot you're on: turned by hand, or worked out from all steps of its plot. */
	public static int wayFor(FlowDetail flow, int plotIndex, int stepIndex, List<PlotMatch.Plant> plants) {
		Integer hand = byHand.get(handKey(flow));
		if (hand != null) return hand;
		if (!ModConfig.get().layoutAutoTurn) return 0;
		List<FlowDetail.Step> steps = flow.plots.get(plotIndex).steps;
		return PlotMatch.turnFor(steps.stream().map(s -> s.layout).toList(), steps.get(stepIndex).layout, plants, PlantTimers.soilOnPlot());
	}

	/** Forget how you turned it on this plot. */
	public static void forgetTurn() {
		String here = PlantTimers.plotKey();
		if (here != null) byHand.keySet().removeIf(k -> k.startsWith(here + "|"));
	}

	private static int way() {
		return turns + (mirrored ? 4 : 0);
	}

	private static String handKey(FlowDetail flow) {
		return PlantTimers.plotKey() + "|" + (flow == null ? "" : flow.id);
	}

	private static void turnedByHand() {
		checkAgain = false;
		if (PlantTimers.plotKey() != null) byHand.put(handKey(detail), way());
	}

	private static void sayTurned(int t) {
		if (t != 0) say("Turned to fit what's planted: " + (turns == 0 ? "" : turns * 90 + "°") + (mirrored ? (turns == 0 ? "" : ", ") + "mirrored" : "") + ".");
	}

	/** The flow whose layouts the panel steps through, or null. */
	public static String flowId() {
		return detail == null ? null : detail.id;
	}

	public static void rotate(boolean left) {
		if (!shown) {
			notShown();
			return;
		}
		SkyblockerBridge.rotate(left);
		turns = (turns + (left ? 3 : 1)) % 4;
		turnedByHand();
	}

	public static void mirror() {
		if (!shown) {
			notShown();
			return;
		}
		SkyblockerBridge.mirror();
		// mirror ∘ (turn^t ∘ mirror^m) = turn^-t ∘ mirror^(m+1)
		turns = (4 - turns) % 4;
		mirrored = !mirrored;
		turnedByHand();
	}

	public static void clear() {
		SkyblockerBridge.clearPreview();
		shown = false;
	}

	/** Hides the layout, or shows it again (the tracked flow's starting layout if nothing was shown yet). */
	public static void toggle() {
		String here = PlantTimers.plotKey();
		boolean otherPlot = detail != null && here != null && turnedFor != null && !here.equals(turnedFor);
		if (shown && !otherPlot) clear();
		else if (otherPlot) {
			// It was on another greenhouse: this one has its own step and its own turn
			if (FlowFollow.showCurrent() == null) return;
			turnToFit();
			paste();
		} else if (detail != null) paste();
		else loadTracked(0);
	}

	/** Switches to the next (+1) or previous (-1) layout of the flow: through each plot's steps, then the next plot. */
	public static void cycle(int direction) {
		// Following the tracked flow on this plot: its previous / next step (and the plot follows that step)
		if (FlowFollow.move(direction)) return;
		if (detail == null) {
			loadTracked(direction);
			return;
		}
		List<int[]> all = positions(detail);
		if (all.isEmpty()) return;
		int at = 0;
		for (int i = 0; i < all.size(); i++) if (all.get(i)[0] == plot && all.get(i)[1] == step) at = i;
		int[] next = all.get(Math.floorMod(at + direction, all.size()));
		plot = next[0];
		step = next[1];
		paste();
		FlowFollow.picked(detail, plot, step);
	}

	/** True when a layout is on the plot. */
	public static boolean shown() {
		return shown;
	}

	public static boolean hasFlow() {
		return detail != null;
	}

	/** Short description for the HUD, e.g. "Plot 2 · Grow (3/5) · 90°". */
	public static String describe() {
		if (detail == null) return "";
		FlowDetail.Step s = step();
		List<int[]> all = positions(detail);
		int idx = 0;
		for (int i = 0; i < all.size(); i++) if (all.get(i)[0] == plot && all.get(i)[1] == step) idx = i;
		StringBuilder b = new StringBuilder();
		if (detail.plots.size() > 1) b.append("Plot ").append(detail.plots.get(plot).id).append(" · ");
		b.append(s == null ? "?" : s.title(step));
		if (all.size() > 1) b.append(" (").append(idx + 1).append('/').append(all.size()).append(')');
		if (turns != 0) b.append(" · ").append(turns * 90).append('°');
		if (mirrored) b.append(" · mirrored");
		return b.toString();
	}

	public static String flowTitle() {
		return detail == null ? "" : detail.title;
	}

	/** For the in-game test: set the state without talking to Skyblocker. */
	public static void setForTest(FlowDetail flow, int plotIndex, int stepIndex, int quarterTurns, boolean isShown) {
		detail = flow;
		plot = plotIndex;
		step = stepIndex;
		turns = quarterTurns;
		mirrored = false;
		shown = isShown;
	}

	private static FlowDetail.Step step() {
		if (detail == null || plot >= detail.plots.size()) return null;
		List<FlowDetail.Step> steps = detail.plots.get(plot).steps;
		return step < steps.size() ? steps.get(step) : null;
	}

	private static void paste() {
		FlowDetail.Step s = step();
		if (s == null || s.code == null) {
			say("This step has no layout to show.");
			return;
		}
		SkyblockerBridge.previewOnPlot(s.designerLink());
		if (mirrored) SkyblockerBridge.mirror();
		for (int i = 0; i < turns; i++) SkyblockerBridge.rotate(false);
		shown = true;
	}

	/** Every (plot, step) that has a layout, in order. */
	private static List<int[]> positions(FlowDetail d) {
		List<int[]> out = new ArrayList<>();
		for (int p = 0; p < d.plots.size(); p++) {
			List<FlowDetail.Step> steps = d.plots.get(p).steps;
			for (int s = 0; s < steps.size(); s++) if (steps.get(s).code != null) out.add(new int[] {p, s});
		}
		return out;
	}

	/** Nothing picked in this session yet: use the flow you're tracking, starting where the guide starts. */
	private static void loadTracked(int direction) {
		ModConfig cfg = ModConfig.get();
		if (cfg.activeFlowId == null) {
			say("Pick a flow first: open the window (/ght), then \"Show on plot\" or \"Track this flow\".");
			return;
		}
		if (loading) return;
		loading = true;
		String id = cfg.activeFlowId;
		SkyShardsApi.detail(id).whenComplete((d, err) -> Minecraft.getInstance().execute(() -> {
			loading = false;
			if (err != null || d.plots.isEmpty()) {
				say("Couldn't load " + (cfg.activeFlowTitle == null ? "the tracked flow" : cfg.activeFlowTitle) + " from SkyShards.");
				return;
			}
			FlowDetail.PlotFlow first = d.plots.getFirst();
			int start = first.steps.isEmpty() ? 0 : Math.max(0, Math.min(first.startIndex, first.steps.size() - 1));
			detail = d;
			plot = 0;
			step = start;
			turnToFit();
			if (direction != 0 && step() != null && step().code == null) {
				cycle(direction);
				return;
			}
			paste();
		}));
	}

	private static void notShown() {
		say("No layout on the plot. Press the show/hide hologram key, or use \"Show on plot\" in /ght.");
	}

	private static void say(String text) {
		Platform.message(Component.literal("[Greenhouse Tool] ").withStyle(ChatFormatting.DARK_GREEN)
				.append(Component.literal(text).withStyle(ChatFormatting.GRAY)));
	}

	/** Layout code of the step on the plot (or last on it), or null. */
	public static String currentCode() {
		FlowDetail.Step s = step();
		return s == null ? null : s.code;
	}

	public static int turns() {
		return turns;
	}

	public static boolean mirrored() {
		return mirrored;
	}
}
