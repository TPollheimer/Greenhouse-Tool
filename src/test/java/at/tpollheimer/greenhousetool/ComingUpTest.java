package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.integration.LayoutPlan;
import at.tpollheimer.greenhousetool.plants.PlantEvents;
import at.tpollheimer.greenhousetool.plants.StageTable;

/** Plant warnings (what's coming up) and the layout switch steps. */
class ComingUpTest {
	private static final long H = 3_600_000L, NOW = 1_000_000_000L, NEXT = NOW + H, CYCLE = 4 * H;

	private static StageTable.Crop crop(String name, int max, boolean resets, boolean hunger, List<Integer> sleep, Map<Integer, Integer> reset, int perStage,
			int limit) {
		return new StageTable.Crop(name, name, max, true, 1, 1, true, false, max, Set.of("minecraft:farmland"), Map.of(), List.of(), List.of(), true, false,
				false, resets, List.of(), 3 * 24 * H, hunger, sleep, reset, perStage, limit);
	}

	private static List<PlantEvents.Event> of(StageTable.Crop c, int stage, int hunger, long decayAt, long dryAt) {
		return PlantEvents.of(c, stage, false, NOW, NEXT, CYCLE, hunger, decayAt, dryAt, "Plot 1", "k");
	}

	private static PlantEvents.Event only(List<PlantEvents.Event> events, PlantEvents.Kind kind) {
		PlantEvents.Event found = null;
		for (PlantEvents.Event e : events) {
			if (e.kind() != kind) continue;
			assertNull(found, "two " + kind);
			found = e;
		}
		return found;
	}

	@Test
	void snoozlingSleeps() {
		StageTable.Crop c = crop("Snoozling", 20, false, false, List.of(5, 10, 15), Map.of(), 0, 0);
		assertEquals(NEXT + 2 * CYCLE, only(of(c, 2, -1, -1, -1), PlantEvents.Kind.SLEEP).at()); // 3 ticks to stage 5
		PlantEvents.Event asleep = only(of(c, 10, -1, -1, -1), PlantEvents.Kind.SLEEP);
		assertEquals(NOW, asleep.at());
		assertTrue(asleep.text().contains("asleep"));
	}

	@Test
	void thunderlingAndAloe() {
		StageTable.Crop thunder = crop("Thunderling", 16, false, false, List.of(), Map.of(), 2000, 16000);
		assertEquals(9, thunder.fullChargeStage());
		assertEquals(NEXT + 3 * CYCLE, only(of(thunder, 5, -1, -1, -1), PlantEvents.Kind.CHARGE).at());
		StageTable.Crop aloe = crop("All-in Aloe", 27, false, false, List.of(), Map.of(4, 3, 27, 72), 0, 0);
		assertEquals(NEXT, only(of(aloe, 3, -1, -1, -1), PlantEvents.Kind.ALOE).at());
		assertEquals(NOW, only(of(aloe, 12, -1, -1, -1), PlantEvents.Kind.ALOE).at());
	}

	@Test
	void glasscornAndFleshtrap() {
		StageTable.Crop glass = crop("Glasscorn", 9, true, false, List.of(), Map.of(), 0, 0);
		assertTrue(only(of(glass, 3, -1, -1, -1), PlantEvents.Kind.GLASSCORN).text().contains("harvestable"));
		PlantEvents.Event resets = only(of(glass, 8, -1, -1, -1), PlantEvents.Kind.GLASSCORN);
		assertTrue(resets.text().contains("resets"));
		assertEquals(NEXT, resets.at()); // wraps after stage 8
		StageTable.Crop flesh = crop("Fleshtrap", 14, false, true, List.of(), Map.of(), 0, 0);
		assertEquals(NEXT + CYCLE, only(of(flesh, 2, 40, -1, -1), PlantEvents.Kind.HUNGER).at()); // 40 food: 2 ticks
		assertNull(only(of(flesh, 2, -1, -1, -1), PlantEvents.Kind.HUNGER)); // no reading, no guess
	}

	@Test
	void decayDryAndPlaced() {
		StageTable.Crop c = crop("Lonelily", 10, false, false, List.of(), Map.of(), 0, 0);
		List<PlantEvents.Event> e = of(c, 4, -1, NOW + 5 * H, NOW + 2 * H);
		assertEquals(NOW + 5 * H, only(e, PlantEvents.Kind.DECAY).at());
		assertEquals(NOW + 2 * H, only(e, PlantEvents.Kind.DRY).at());
		// Placed plants only decay / dry, nothing about growing
		List<PlantEvents.Event> placed = PlantEvents.of(c, 10, true, NOW, NEXT, CYCLE, -1, NOW + H, -1, "Plot 1", "k");
		assertEquals(1, placed.size());
		assertEquals(PlantEvents.Kind.DECAY, placed.getFirst().kind());
		// No harvest/jelly chat line from the list: those have their own alerts
		assertFalse(PlantEvents.Kind.HARVEST.notifies);
		assertFalse(PlantEvents.Kind.JELLY.notifies);
		assertTrue(PlantEvents.Kind.DRY.notifies);
	}

	@Test
	void grownAndWaterOnlyWhileGrowing() {
		StageTable.Crop c = crop("Lonelily", 10, false, false, List.of(), Map.of(), 0, 0);
		// Stage 8 of 10: fully grown in 2 ticks
		assertEquals(NEXT + CYCLE, only(of(c, 8, -1, -1, -1), PlantEvents.Kind.GROWN).at());
		// Would run dry after it's grown: nothing to remind
		assertNull(only(of(c, 8, -1, -1, NEXT + 3 * CYCLE), PlantEvents.Kind.DRY));
		assertTrue(only(of(c, 8, -1, -1, NOW + H / 2), PlantEvents.Kind.DRY).text().contains("needs water"));
		// Fully grown counts as placed: only decay
		List<PlantEvents.Event> grown = of(c, 10, -1, NOW + H, NOW + H / 2);
		assertEquals(1, grown.size());
		assertEquals(PlantEvents.Kind.DECAY, grown.getFirst().kind());
		assertTrue(PlantEvents.essential(PlantEvents.Kind.GROWN));
		assertFalse(PlantEvents.essential(PlantEvents.Kind.SLEEP));
	}

	@Test
	void sameTimeIsOneLine() {
		List<PlantEvents.Event> events = List.of(new PlantEvents.Event(NOW, PlantEvents.Kind.GROWN, "Lonelily fully grown", "Plot 1", "a"),
				new PlantEvents.Event(NOW + 1000, PlantEvents.Kind.GROWN, "Lonelily fully grown", "Plot 1", "b"),
				new PlantEvents.Event(NOW, PlantEvents.Kind.GROWN, "Lonelily fully grown", "Plot 2", "c"),
				new PlantEvents.Event(NOW + H, PlantEvents.Kind.GROWN, "Lonelily fully grown", "Plot 1", "d"));
		List<PlantEvents.Event> g = PlantEvents.grouped(events);
		assertEquals(2, g.size());
		assertEquals("3× Lonelily fully grown", g.getFirst().text());
		assertEquals("Plots 1, 2", g.getFirst().plot());
		assertEquals("a;c;b", g.getFirst().key()); // in time order
		// Different crops, same thing, same time: one line too
		List<PlantEvents.Event> mixed = PlantEvents.grouped(List.of(new PlantEvents.Event(NOW, PlantEvents.Kind.DRY, "Magic Jellybean needs water", "Plot 4", "a"),
				new PlantEvents.Event(NOW, PlantEvents.Kind.DRY, "Magic Jellybean needs water", "Plot 4", "b"),
				new PlantEvents.Event(NOW, PlantEvents.Kind.DRY, "Lonelily needs water", "Plot 4", "c"),
				new PlantEvents.Event(NOW, PlantEvents.Kind.DECAY, "Lonelily may decay", "Plot 4", "c")));
		assertEquals(2, mixed.size());
		assertEquals("2× Magic Jellybean, 1× Lonelily needs water", mixed.getFirst().text());
		assertEquals("Plot 4", mixed.getFirst().plot());
	}

	@Test
	void longLinesKeepWhatHappens() {
		assertArrayEquals(new String[] {"2× Chorus Fruit, 1× Lonelily", " may decay"}, PlantEvents.split("2× Chorus Fruit, 1× Lonelily may decay"));
		assertArrayEquals(new String[] {"Chloronite", " needs water"}, PlantEvents.split("Chloronite needs water"));
		assertArrayEquals(new String[] {"2× Chorus Fruit, 1× Lonelily", " will decay"}, PlantEvents.split(PlantEvents.brief("2× Chorus Fruit, 1× Lonelily will decay")));
		assertArrayEquals(new String[] {"Chloronite", " water"}, PlantEvents.split(PlantEvents.brief("Chloronite needs water")));
		assertArrayEquals(new String[] {"Chloronite", " fully grown"}, PlantEvents.split("Chloronite fully grown"));
		assertArrayEquals(new String[] {"something else", ""}, PlantEvents.split("something else"));
	}

	@Test
	void jellybeanNeverDecays() {
		StageTable.Crop jelly = new StageTable.Crop("Magic Jellybean", "Magic Jellybean", 120, true, 1, 1, true, false, 120, Set.of("minecraft:farmland"),
				Map.of(), List.of(), List.of(), true, false, false, false, List.of(), -1, false, List.of(), Map.of(), 0, 0);
		assertNull(only(PlantEvents.of(jelly, 120, false, NOW, NEXT, CYCLE, -1, NOW + H, -1, "Plot 4", "k"), PlantEvents.Kind.DECAY));
	}

	@Test
	void summaryCountsGrownWaterDecay() throws Exception {
		var s = new at.tpollheimer.greenhousetool.plants.Greenhouses.Snapshot();
		s.number = 4;
		s.savedAt = NOW;
		var grown = new at.tpollheimer.greenhousetool.plants.Greenhouses.PlantSnap();
		grown.crop = "Lonelily";
		grown.max = 10;
		grown.from = grown.to = 10;
		grown.mutation = true;
		grown.key = "a";
		var thirsty = new at.tpollheimer.greenhousetool.plants.Greenhouses.PlantSnap();
		thirsty.crop = "Magic Jellybean";
		thirsty.max = 120;
		thirsty.from = thirsty.to = 50;
		thirsty.mutation = true;
		thirsty.key = "b";
		s.plants.add(grown);
		s.plants.add(thirsty);
		s.events.add(new PlantEvents.Event(NOW + 2 * H, PlantEvents.Kind.DRY, "Magic Jellybean needs water", "Plot 4", "b"));
		s.events.add(new PlantEvents.Event(NOW + 5 * H, PlantEvents.Kind.DECAY, "Lonelily will decay", "Plot 4", "a"));
		s.events.add(new PlantEvents.Event(NOW + 60 * H, PlantEvents.Kind.DECAY, "Lonelily may decay", "Plot 4", "c"));
		var m = Class.forName("at.tpollheimer.greenhousetool.plants.LoginSummary").getDeclaredMethod("lines", List.class, long.class);
		m.setAccessible(true);
		List<?> lines = (List<?>) m.invoke(null, List.of(s), NOW);
		assertEquals("PlotLine[plot=4, grown=1, water=1, decay=1, sure=1, decayIn=" + 5 * H + "]", lines.getFirst().toString());
	}

	@Test
	void willDecayOnlyWhenItsCertain() {
		for (String name : List.of("Coalroot", "Chorus Fruit")) {
			StageTable.Crop c = crop(name, 10, false, false, List.of(), Map.of(), 0, 0);
			assertEquals(name + " will decay", PlantEvents.of(c, 10, true, NOW, NEXT, CYCLE, -1, NOW + H, true, -1, "Plot 12", "k").getFirst().text());
			assertEquals(name + " may decay", PlantEvents.of(c, 10, true, NOW, NEXT, CYCLE, -1, NOW + H, false, -1, "Plot 12", "k").getFirst().text());
		}
		var p = new at.tpollheimer.greenhousetool.plants.Greenhouses.PlantSnap();
		p.decayAt = NOW + H;
		p.canDecay = true;
		assertFalse(at.tpollheimer.greenhousetool.plants.Greenhouses.willDecay(p), "count never read");
		p.mutatesKnown = true;
		assertTrue(at.tpollheimer.greenhousetool.plants.Greenhouses.willDecay(p));
		p.mutates = 5;
		assertFalse(at.tpollheimer.greenhousetool.plants.Greenhouses.willDecay(p), "a forecast isn't certain");
		assertEquals("31 will decay", at.tpollheimer.greenhousetool.plants.LoginSummary.decayText(31, 31));
		assertEquals("6 may decay", at.tpollheimer.greenhousetool.plants.LoginSummary.decayText(6, 0));
		assertEquals("31 will decay, 6 may", at.tpollheimer.greenhousetool.plants.LoginSummary.decayText(37, 31));
	}

	@Test
	void durations() {
		assertEquals(26 * H + 3 * 60_000L, PlantEvents.duration(" 1d 2h 3m"));
		assertEquals(45 * 60_000L + 10_000L, PlantEvents.duration("45m 10s"));
		assertEquals(-1, PlantEvents.duration("soon"));
	}

	private static int[][] grid(int fill) {
		int[][] g = new int[10][10];
		for (int[] col : g) java.util.Arrays.fill(col, fill);
		return g;
	}

	@Test
	void layoutSteps() {
		int[][] current = grid(0), target = grid(-1);
		// A 2x2 Fleshtrap (id 26) where the layout wants nothing: one plant to take out, not four
		for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) {
			current[x][z] = 26;
			target[x][z] = 0;
		}
		// Two wheat next to each other (id 1) still count as two
		target[5][5] = 1;
		target[6][5] = 1;
		// Mushrooms are interchangeable
		current[9][9] = 48;
		target[9][9] = 49;
		LayoutPlan.Plan plan = LayoutPlan.of(current, target, 0, id -> id == 26 ? "Fleshtrap" : id == 1 ? "Wheat" : "crop " + id, id -> id == 26 ? 4 : 1);
		assertEquals(1, plan.removes().size());
		assertEquals("Fleshtrap", plan.removes().getFirst().crop());
		assertEquals(Map.of("Wheat", 2), plan.plants());
		assertTrue(plan.next().remove());
		// Ground blocks to fix come before planting
		current[0][0] = current[1][0] = current[0][1] = current[1][1] = 0;
		LayoutPlan.Plan soil = LayoutPlan.of(current, target, 3, id -> "Wheat", id -> 1);
		assertNull(soil.next());
		assertTrue(soil.soilNext());
		LayoutPlan.Plan plant = LayoutPlan.of(current, target, 0, id -> "Wheat", id -> 1);
		assertEquals("row 6, col 6", plant.next().where());
		current[5][5] = current[6][5] = 1;
		assertTrue(LayoutPlan.of(current, target, 0, id -> "Wheat", id -> 1).done());
	}
}
