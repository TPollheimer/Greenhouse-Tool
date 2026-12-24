package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.api.FlowDetail;
import at.tpollheimer.greenhousetool.data.GameData;
import at.tpollheimer.greenhousetool.data.Layout;
import at.tpollheimer.greenhousetool.data.LayoutEncoder;
import at.tpollheimer.greenhousetool.flow.FlowConditions;
import at.tpollheimer.greenhousetool.flow.FlowConditions.Tri;
import at.tpollheimer.greenhousetool.flow.FlowFollow;
import at.tpollheimer.greenhousetool.flow.PlotMatch;
import at.tpollheimer.greenhousetool.plants.PlotCopy;

/** Copying a plot as a layout, fitting a plot to a layout, and a flow step's exits. */
class FlowFollowTest {
	private static final String SCOURROOT = "M9IxrMmtSXR0hKMkJAQByLIQ4SQ4hS7r6IhqAkIWAA";
	private static final String CHLORONITE = "K9Yp0ynSMUzRSdEx1zHTMa2p1MmrSXdKS0lOzQBSiTDglOiY5AjG6YmJSYlgjBAjXZ0eAA";

	@BeforeAll
	static void data() {
		GameData.loadBundled();
	}

	// ---- Encoding ----------------------------------------------------------------------------------------------------

	@Test
	void encodedLayoutsDecodeToTheSamePlacements() {
		for (String code : List.of(SCOURROOT, CHLORONITE)) {
			Layout original = Layout.decode(code);
			String again = LayoutEncoder.encode(original.placements());
			assertNotNull(again);
			Layout back = Layout.decode(again);
			assertNotNull(back, code);
			assertEquals(sorted(original.placements()), sorted(back.placements()), code);
		}
	}

	@Test
	void encodingSkipsUnknownItemsAndClashes() {
		List<Layout.Placement> list = List.of(
				new Layout.Placement("wheat", false, 0, 0, 1),
				new Layout.Placement("not_a_crop", false, 1, 1, 1),
				new Layout.Placement("carrot", false, 0, 0, 1), // same cell as the wheat
				new Layout.Placement("duskbloom", true, 4, 4, GameData.size("duskbloom")));
		Layout back = Layout.decode(LayoutEncoder.encode(list));
		assertEquals(Map.of("wheat", 1), back.counts(false));
		assertEquals(Map.of("duskbloom", 1), back.counts(true));
		assertNull(LayoutEncoder.encode(List.of()));
		assertTrue(LayoutEncoder.designerLink("abc").startsWith("https://greenhouse.skyshards.com/designer?layout="));
	}

	@Test
	void growingMutationsBecomeTargets() {
		assertTrue(PlotCopy.isTarget(true, false, 3, 10));
		assertFalse(PlotCopy.isTarget(true, false, 10, 10)); // grown: you'd place it
		assertFalse(PlotCopy.isTarget(true, true, 10, 10));
		assertFalse(PlotCopy.isTarget(false, false, 1, 4)); // base crop
	}

	// ---- Fitting -----------------------------------------------------------------------------------------------------

	@Test
	void turningFourTimesOrMirroringTwiceChangesNothing() {
		for (int r = 0; r < 10; r++) {
			for (int c = 0; c < 10; c++) {
				int[] x = {r, c};
				for (int i = 0; i < 4; i++) x = PlotMatch.cell(x[0], x[1], 1);
				assertArrayEquals(new int[] {r, c}, x);
				int[] m = PlotMatch.cell(r, c, 4);
				assertArrayEquals(new int[] {r, c}, PlotMatch.cell(m[0], m[1], 4));
			}
		}
		assertArrayEquals(new int[] {0, 9}, PlotMatch.cell(0, 0, 1)); // turned right: top-left goes top-right
	}

	@Test
	void bigPlantsKeepTheirTopLeftWhenTurned() {
		List<Layout.Placement> turned = PlotMatch.transform(List.of(new Layout.Placement("x", false, 0, 0, 2)), 1);
		assertEquals(new Layout.Placement("x", false, 0, 8, 2), turned.getFirst());
	}

	@Test
	void aPlotBuiltTurnedStillFits() {
		Layout l = Layout.decode(SCOURROOT);
		List<PlotMatch.Plant> plot = plantsOf(PlotMatch.transform(l.placements(), 3), false);
		PlotMatch.Result r = PlotMatch.best(l, plot);
		assertTrue(r.matches());
		assertEquals(1.0, r.score(), 1e-9);
	}

	@Test
	void showOnPlotTurnsToFitWhatsPlanted() {
		Layout l = Layout.decode(CHLORONITE);
		for (int t = 0; t < 8; t++) {
			// Half of it planted, turned every way: the turn it picks puts every plant on its place
			List<PlotMatch.Plant> all = plantsOf(PlotMatch.transform(l.placements(), t), false);
			List<PlotMatch.Plant> half = all.subList(0, all.size() / 2);
			PlotMatch.Result r = PlotMatch.match(l, half, PlotMatch.turnFor(l, half));
			assertTrue(r.inTheWay().isEmpty(), "turn " + t);
			assertEquals(0, r.stray(), "turn " + t);
		}
		assertEquals(0, PlotMatch.turnFor(l, List.of()));
		assertEquals(0, PlotMatch.turnFor(l, List.of(new PlotMatch.Plant("godseed", 3, 4, 1, 1, 40, true, false))));
		assertEquals(0, PlotMatch.turnFor(null, plantsOf(l.placements(), false)));
	}

	/** Our turning is the same as Skyblocker's (GroundGrid has its formulas), so what we pick is what it shows. */
	@Test
	void turnsLikeSkyblocker() {
		Layout l = Layout.decode(CHLORONITE);
		for (int t = 0; t < 8; t++) {
			var grid = at.tpollheimer.greenhousetool.data.GroundGrid.of(l).transformed(t % 4, t >= 4);
			int[][] kind = new int[10][10];
			for (int[] col : kind) java.util.Arrays.fill(col, -1);
			for (Layout.Placement p : PlotMatch.transform(l.placements(), t))
				for (int r = 0; r < p.size(); r++) for (int c = 0; c < p.size(); c++) kind[p.col() + c][p.row() + r] = p.target() ? 0 : 1;
			for (int x = 0; x < 10; x++) assertArrayEquals(kind[x], grid.kind[x], "turn " + t + " column " + x);
		}
	}

	@Test
	void missingAndInTheWay() {
		Layout l = Layout.decode(SCOURROOT);
		List<PlotMatch.Plant> plot = new ArrayList<>(plantsOf(l.placements(), false));
		PlotMatch.Plant gone = plot.removeFirst();
		// A melon where nothing should be, and a scourroot that grew in its spot
		Layout.Placement spot = null;
		for (Layout.Placement p : l.placements()) if (p.target()) spot = p;
		boolean[][] used = new boolean[10][10];
		for (Layout.Placement p : l.placements()) used[p.row()][p.col()] = true;
		plot.add(new PlotMatch.Plant("scourroot", spot.row(), spot.col(), 1, 2, 10, true, false));
		PlotMatch.Result r = PlotMatch.match(l, plot, 0);
		assertFalse(r.matches());
		assertEquals(Map.of(gone.id(), 1), r.missing());
		assertEquals(1, r.filled());
		assertTrue(r.inTheWay().isEmpty());
		plot.add(new PlotMatch.Plant("melon", gone.row(), gone.col(), 1, 4, 4, false, false));
		r = PlotMatch.match(l, plot, 0);
		assertEquals(1, r.inTheWay().size());
		assertTrue(r.score() < 1);
	}

	@Test
	void theRightStepIsFoundOnThePlot() {
		FlowDetail d = twoStepFlow(SCOURROOT, CHLORONITE);
		List<PlotMatch.Plant> plot = plantsOf(Layout.decode(CHLORONITE).placements(), false);
		Layout a = d.plots.getFirst().steps.get(0).layout, b = d.plots.getFirst().steps.get(1).layout;
		assertTrue(PlotMatch.best(b, plot).score() > PlotMatch.best(a, plot).score());
	}

	// ---- Exits -------------------------------------------------------------------------------------------------------

	@Test
	void exitsOfTheSampleFlow() {
		FlowDetail d = FlowDetail.parse(TestFiles.json("flow-detail-sample.json"));
		FlowDetail.PlotFlow plot = d.plots.getFirst();
		Fake v = new Fake();
		// Step 1: 4 x Scourroot harvested
		List<FlowConditions.Exit> exits = FlowConditions.exits(plot, 0, v);
		assertEquals(1, exits.size());
		assertEquals(Tri.FALSE, exits.getFirst().state());
		assertEquals("0/4 harvested", exits.getFirst().progress());
		assertEquals(1, exits.getFirst().to());
		v.harvested.put("scourroot", 4);
		assertEquals(Tri.TRUE, FlowConditions.exits(plot, 0, v).getFirst().state());

		// Step 2: 3 cycles OR 64 wheat (the inventory alone can't say no: the rest may be in sacks)
		v.cycles = 1;
		v.inventory.put("wheat", 10);
		FlowConditions.Exit e = FlowConditions.exits(plot, 1, v).getFirst();
		assertEquals(Tri.UNKNOWN, e.state());
		assertEquals(0, e.to()); // last step of a loop: back to the first
		v.inventory.put("wheat", 64);
		assertEquals(Tri.TRUE, FlowConditions.exits(plot, 1, v).getFirst().state());
		v.inventory.put("wheat", 0);
		v.cycles = 3;
		assertEquals(Tri.TRUE, FlowConditions.exits(plot, 1, v).getFirst().state());
		assertNotNull(FlowConditions.firstMet(FlowConditions.exits(plot, 1, v)));
	}

	@Test
	void growthConditions() {
		FlowDetail d = twoStepFlow(SCOURROOT, SCOURROOT);
		FlowDetail.Step step = d.plots.getFirst().steps.getFirst();
		Fake v = new Fake();
		v.plants.add(new PlotMatch.Plant("chloronite", 5, 5, 1, 10, 10, true, false));
		v.plants.add(new PlotMatch.Plant("chloronite", 6, 6, 1, 4, 10, true, false));
		v.plants.add(new PlotMatch.Plant("wheat", 0, 0, 1, 4, 4, false, false));
		step.exitSpecs.clear();
		step.exits.clear();
		step.exitSpecs.add(exit("{\"when\":[{\"kind\":\"fullyGrown\",\"mutationId\":\"chloronite\",\"count\":2}]}"));
		step.exitSpecs.add(exit("{\"when\":[{\"kind\":\"highestStageAtLeast\",\"mutationId\":\"chloronite\",\"stage\":10}]}"));
		step.exitSpecs.add(exit("{\"when\":[{\"kind\":\"allFullyGrown\"}],\"to\":\"s1\"}"));
		step.exitSpecs.add(exit("{\"when\":[{\"kind\":\"script\",\"expr\":\"true\"},{\"kind\":\"cycles\",\"n\":0}],\"match\":\"any\"}"));
		List<FlowConditions.Exit> exits = FlowConditions.exits(d.plots.getFirst(), 0, v);
		assertEquals(Tri.FALSE, exits.get(0).state());
		assertEquals("1/2 Chloronite grown", exits.get(0).progress());
		assertEquals(Tri.TRUE, exits.get(1).state());
		assertEquals(Tri.FALSE, exits.get(2).state());
		assertEquals(0, exits.get(2).to());
		assertEquals(Tri.TRUE, exits.get(3).state()); // "any": one that holds is enough
		assertSame(exits.get(1), FlowConditions.firstMet(exits));
	}

	@Test
	void stepVisitsCountBackToTheStepNamed() {
		assertEquals(3, FlowFollow.visits(List.of("a", "b", "a", "c", "a"), null));
		assertEquals(1, FlowFollow.visits(List.of("a", "b", "a", "c", "a"), "c"));
		assertEquals(2, FlowFollow.visits(List.of("a", "b", "a", "c", "a"), "b"));
		assertEquals(0, FlowFollow.visits(List.of(), null));
	}

	@Test
	void spawnsAndHarvestsAreCountedBetweenReadings() {
		FlowFollow.State s = new FlowFollow.State();
		Layout l = Layout.decode(SCOURROOT);
		List<PlotMatch.Plant> plot = new ArrayList<>(plantsOf(l.placements(), false));
		PlotMatch.Result m = PlotMatch.match(l, plot, 0);
		s.present = FlowFollow.presence(plot);
		Layout.Placement spot = null;
		for (Layout.Placement p : l.placements()) if (p.target()) spot = p;
		plot.add(new PlotMatch.Plant("scourroot", spot.row(), spot.col(), 1, 1, 10, true, false));
		FlowFollow.count(s, plot, m);
		assertEquals(1, s.spawned.get("scourroot"));
		// Grows up, then is broken: harvested once
		plot.set(plot.size() - 1, new PlotMatch.Plant("scourroot", spot.row(), spot.col(), 1, 10, 10, true, false));
		FlowFollow.count(s, plot, m);
		plot.removeLast();
		FlowFollow.count(s, plot, m);
		assertEquals(1, s.harvested.get("scourroot"));
		assertEquals(1, s.spawned.get("scourroot"));
		// One that decays into a Dead Plant isn't a harvest
		plot.add(new PlotMatch.Plant("scourroot", spot.row(), spot.col(), 1, 10, 10, true, false));
		FlowFollow.count(s, plot, m);
		plot.set(plot.size() - 1, new PlotMatch.Plant("dead_plant", spot.row(), spot.col(), 1, 1, 1, true, false));
		FlowFollow.count(s, plot, m);
		assertEquals(1, s.harvested.get("scourroot"));
		assertEquals(2, s.spawned.get("scourroot"));
	}

	// ---- Helpers -----------------------------------------------------------------------------------------------------

	private static com.google.gson.JsonObject exit(String json) {
		return com.google.gson.JsonParser.parseString(json).getAsJsonObject();
	}

	private static FlowDetail twoStepFlow(String a, String b) {
		String json = "{\"id\":\"t\",\"title\":\"T\",\"payload\":{\"plots\":[{\"id\":1,\"flow\":{\"loop\":true,\"steps\":["
				+ "{\"id\":\"s1\",\"label\":\"A\",\"layout\":{\"code\":\"" + a + "\"}},"
				+ "{\"id\":\"s2\",\"label\":\"B\",\"layout\":{\"code\":\"" + b + "\"}}]}}]}}";
		return FlowDetail.parse(com.google.gson.JsonParser.parseString(json).getAsJsonObject());
	}

	/** The layout's plants standing on the plot (targets left empty unless asked). */
	private static List<PlotMatch.Plant> plantsOf(List<Layout.Placement> placements, boolean withTargets) {
		List<PlotMatch.Plant> out = new ArrayList<>();
		for (Layout.Placement p : placements) {
			if (p.target() && !withTargets) continue;
			out.add(new PlotMatch.Plant(p.itemId(), p.row(), p.col(), p.size(), 1, 4, GameData.isMutation(p.itemId()), GameData.isMutation(p.itemId())));
		}
		return out;
	}

	private static List<String> sorted(List<Layout.Placement> list) {
		List<String> out = new ArrayList<>();
		for (Layout.Placement p : list) out.add(p.toString());
		out.sort(null);
		return out;
	}

	private static final class Fake implements FlowConditions.View {
		final List<PlotMatch.Plant> plants = new ArrayList<>();
		final Map<String, Integer> harvested = new HashMap<>(), spawned = new HashMap<>(), inventory = new HashMap<>();
		int cycles;

		public List<PlotMatch.Plant> plants() {
			return plants;
		}

		public PlotMatch.Result layout() {
			return null;
		}

		public int cyclesInStep() {
			return cycles;
		}

		public int harvested(String id) {
			return harvested.getOrDefault(id, 0);
		}

		public int spawned(String id) {
			return spawned.getOrDefault(id, 0);
		}

		public Integer inventory(String id) {
			return inventory.getOrDefault(id, 0);
		}

		public Tri decaysWithin(int cycles) {
			return Tri.FALSE;
		}

		public int stepVisits(String since) {
			return 1;
		}
	}
}
