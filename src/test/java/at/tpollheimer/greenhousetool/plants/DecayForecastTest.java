package at.tpollheimer.greenhousetool.plants;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.plants.DecayForecast.Spot;
import at.tpollheimer.greenhousetool.plants.DecayForecast.Used;

/** Decay with mutations still to go: reading the count, and when it's used up. */
class DecayForecastTest {
	private static final long H = 3_600_000L, CYCLE = 107 * 60_000L, NOW = 1_800_000_000_000L;
	private static List<Usage.Kind> kinds;

	@BeforeAll
	static void load() {
		StageTable.load();
		MutationRecipes.load();
		kinds = Usage.kinds(MutationRecipes.all(), StageTable::named);
	}

	@Test
	void readsTheCombinedCount() {
		// The user's Coalroot, 2026-12-25
		DecayInfo i = DecayInfo.parse(List.of("Age: 65d 0h 58m 27s", "Stage: FULLY GROWN", "Next Stage: FULLY GROWN", "Times Mutated: 13", "",
				"Decay Info", " Combined Mutates Remaining: 34", " Decay attempt in: 23h 01m 32s"));
		assertEquals(34, i.mutates());
		assertEquals(23 * H + 60_000 + 32_000, i.attemptIn());
		assertEquals(8, DecayInfo.parse(List.of("Mutates Remaining: 8")).mutates());
		assertEquals(34, DecayInfo.parse(List.of("Combined Mutates Remaining: 34", "Mutates Remaining: 2")).mutates());
		assertEquals(new DecayInfo(-1, -1), DecayInfo.parse(List.of("Times Mutated: 13", "Stage: 3/8")));
	}

	@Test
	void everyMutationWithARecipeHasAWeight() {
		for (String m : MutationRecipes.all().keySet()) if (!m.equals("Shellfruit") && !m.equals("Jerryflower")) assertTrue(MutationRecipes.weight(m) > 0, m);
	}

	private static Usage.Plant plant(String crop, int x, int z, Origins.Origin o) {
		StageTable.Crop c = StageTable.named(crop);
		assertNotNull(c, crop);
		return new Usage.Plant(c.name(), x, z, c.w(), c.h(), c.mutation(), o, Usage.InLayout.NONE);
	}

	/** 6 Coalroot and 2 Thornshade around (5,5), and a Chloronite in the middle at {@code stage} (0: empty). */
	private static List<Spot> chloronite(int stage) {
		List<Usage.Plant> plants = new ArrayList<>();
		for (int x = 4; x <= 6; x++) for (int z = 4; z <= 6; z++) if (x != 5 || z != 5) plants.add(plant(plants.size() < 6 ? "Coalroot" : "Thornshade", x, z, Origins.Origin.PLACED));
		if (stage > 0) plants.add(plant("Chloronite", 5, 5, Origins.Origin.GREW));
		int[][] stages = new int[plants.size()][];
		for (int i = 0; i < stages.length; i++) stages[i] = i < 8 ? new int[] {8, 8} : new int[] {stage, 10};
		List<Spot> all = DecayForecast.spots(plants, Usage.of(plants, kinds, null), stages, kinds, null);
		return all.stream().filter(s -> s.uses().containsKey("Coalroot")).toList();
	}

	@Test
	void aHarvestedSpotSpawnsAgainAndAgain() {
		List<Spot> spots = chloronite(7);
		assertEquals(1, spots.size());
		Spot s = spots.getFirst();
		assertEquals(3, s.first());
		assertEquals(4, s.empty(), 1e-9); // weight 25: a quarter chance per tick
		assertEquals(9, s.grow(), 1e-9);
		assertEquals(Map.of("Coalroot", 6.0, "Thornshade", 2.0), s.uses());
		assertEquals(0, chloronite(0).getFirst().first());
		// The 6th spawn takes the last of 34: 3 + 4, then every 13 ticks
		assertEquals(3 + 4 + 5 * 13, DecayForecast.ticksUntilUsed(34, "Coalroot", spots), 1e-9);
		assertEquals(7, DecayForecast.ticksUntilUsed(6, "Coalroot", spots), 1e-9);
		assertEquals(0, DecayForecast.ticksUntilUsed(0, "Coalroot", spots));
		assertEquals(-1, DecayForecast.ticksUntilUsed(5, "Duskbloom", spots)); // nothing here needs it
	}

	@Test
	void fewSpotsMeanALaterAttempt() {
		// 34 left over 5 Chloronite spots at different stages, next attempt in 23 h
		List<Spot> spots = new ArrayList<>();
		for (int stage : new int[] {5, 7, 5, 7, 5}) spots.addAll(chloronite(stage));
		long attempt = NOW + 23 * H;
		long used = DecayForecast.usedUpAt(34, "Coalroot", spots, null, 0, NOW, NOW + H, CYCLE);
		assertTrue(used > attempt, "not used up at the first attempt");
		long decay = DecayForecast.decayAt(attempt, used, NOW, "Coalroot");
		assertTrue(decay == attempt + 24 * H || decay == attempt + 48 * H, "a later attempt: " + (decay - NOW) / H);
		var p = new Greenhouses.PlantSnap();
		p.mutatesKnown = true;
		p.mutates = 34;
		p.decayAt = attempt;
		p.decayExpected = decay;
		assertFalse(Greenhouses.decaysSoon(p, NOW));
		assertTrue(Greenhouses.decaysSoon(p, decay - 23 * H));
		// Few left: used up before the attempt, so that one counts
		long soon = DecayForecast.usedUpAt(5, "Coalroot", spots, null, 0, NOW, NOW + H, CYCLE);
		assertEquals(attempt, DecayForecast.decayAt(attempt, soon, NOW, "Coalroot"));
		// Nothing uses them: no decay in sight
		p.decayExpected = DecayForecast.decayAt(attempt, DecayForecast.usedUpAt(34, "Coalroot", List.of(), null, 0, NOW, NOW + H, CYCLE), NOW, "Coalroot");
		assertFalse(Greenhouses.decaysSoon(p, NOW + 1_000 * H));
	}

	@Test
	void theUsersPlotIn21Hours() {
		// Plot 12 on 2026-12-25: 34 left, 7 Chloronite growing at 5 or 7 of 10 and one free spot, attempt in 23 h. 20.6 h later it was at 0.
		List<Spot> spots = new ArrayList<>();
		for (int stage : new int[] {5, 7, 5, 7, 5, 7, 5, 0}) spots.addAll(chloronite(stage));
		assertEquals(8, spots.size());
		long attempt = NOW + 23 * H;
		long used = DecayForecast.usedUpAt(34, "Coalroot", spots, null, 0, NOW, NOW + H, CYCLE);
		assertTrue(used <= NOW + 21 * H, "used up in " + (used - NOW) / H + " h");
		assertEquals(attempt, DecayForecast.decayAt(attempt, used, NOW, "Coalroot"));
	}

	@Test
	void theRealPaceCountsAfterTwoDays() {
		List<Used> used = List.of(new Used(NOW - 50 * H, 6), new Used(NOW - 30 * H, 6), new Used(NOW - 2 * H, 6));
		assertEquals(60.0 * H / 18, DecayForecast.msPerUse(used, NOW - 60 * H, NOW), 1);
		assertEquals(-1, DecayForecast.msPerUse(used, NOW - 40 * H, NOW), "not watched long enough");
		assertEquals(-1, DecayForecast.msPerUse(used.subList(0, 2), NOW - 60 * H, NOW), "too few spawns");
		assertEquals(NOW + 120 * H, DecayForecast.usedUpAt(36, "Coalroot", List.of(), used, NOW - 60 * H, NOW, NOW + H, CYCLE), 10);
	}

	@Test
	void aDeadPlantIsPushedBackThreeDays() {
		assertEquals(NOW + 73 * H, DecayForecast.decayAt(NOW + H, NOW + 2 * H, NOW, "Dead Plant"));
		assertEquals(NOW + 25 * H, DecayForecast.decayAt(NOW + H, NOW + 2 * H, NOW, "Coalroot"));
	}

	@Test
	void aLowerReadingIsSpawnsWeMissed() {
		var k = new PlotInfo.KindDecay();
		assertTrue(PlotInfo.reading(k, new DecayInfo(23 * H, 34), 31, NOW));
		assertFalse(PlotInfo.reading(k, new DecayInfo(23 * H - 1_000, 34), 31, NOW + 1_000), "same reading again");
		assertTrue(PlotInfo.reading(k, new DecayInfo(20 * H, 28), 31, NOW + 3 * H));
		assertEquals(28, k.mutates);
		assertEquals(1, k.used.size());
		assertEquals(6, k.used.getFirst().n);
		// Three of them were taken away: their share is gone too, that says nothing about spawns
		assertTrue(PlotInfo.reading(k, new DecayInfo(19 * H, 20), 28, NOW + 4 * H));
		assertEquals(1, k.used.size());
	}
}
