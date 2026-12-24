package at.tpollheimer.greenhousetool.plants;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.plants.Origins.Origin;
import at.tpollheimer.greenhousetool.plants.Usage.InLayout;

/** Harvest or ingredient: what the mod saw grow, the tracked layout, and the real recipes. */
class UsageTest {
	private static List<Usage.Kind> kinds;

	@BeforeAll
	static void load() {
		StageTable.load();
		MutationRecipes.load();
		kinds = Usage.kinds(MutationRecipes.all(), StageTable::named);
	}

	private static Usage.Plant plant(String crop, int x, int z, Origin o, InLayout l) {
		StageTable.Crop c = StageTable.named(crop);
		assertNotNull(c, crop);
		return new Usage.Plant(c.name(), x, z, c.w(), c.h(), c.mutation(), o, l);
	}

	private static Usage.Use use(List<Usage.Plant> plants, int i) {
		return Usage.of(plants, kinds, null).get(i);
	}

	/** 5 Chloronite and 3 Jellybean around (5,5): a Chorus can spawn in the middle. */
	private static List<Usage.Plant> chorusSpot(Origin o) {
		List<Usage.Plant> out = new ArrayList<>();
		int n = 0;
		for (int x = 4; x <= 6; x++) for (int z = 4; z <= 6; z++) if (x != 5 || z != 5) out.add(plant(n++ < 5 ? "Chloronite" : "Magic Jellybean", x, z, o, InLayout.NONE));
		return out;
	}

	@Test
	void everyRecipeIsUsable() {
		assertEquals(MutationRecipes.all().values().stream().filter(l -> !l.isEmpty()).count(), kinds.size(), "each recipe's mutation is in the stage table");
		for (Usage.Kind k : kinds) for (MutationRecipes.Need n : k.needs()) {
			StageTable.Crop c = StageTable.named(n.crop());
			assertNotNull(c, k.name() + " needs " + n.crop());
			assertEquals(n.crop(), c.name());
		}
	}

	@Test
	void ingredientsAroundASpotStay() {
		for (Usage.Use u : Usage.of(chorusSpot(Origin.GREW), kinds, null)) {
			assertTrue(u.ingredient());
			assertTrue(u.grows().contains("Chorus Fruit"));
		}
		// A growing Chorus on that spot: still needed for the next one
		List<Usage.Plant> withChorus = new ArrayList<>(chorusSpot(Origin.GREW));
		withChorus.add(plant("Chorus Fruit", 5, 5, Origin.GREW, InLayout.NONE));
		assertTrue(use(withChorus, 0).ingredient());
		assertFalse(use(withChorus, 8).ingredient(), "the Chorus itself is the harvest");
	}

	@Test
	void withoutTheWholeRecipeItsTheHarvest() {
		List<Usage.Plant> missing = chorusSpot(Origin.GREW).subList(0, 7);
		assertFalse(use(missing, 0).ingredient());
		// The spot taken by something else
		List<Usage.Plant> blocked = new ArrayList<>(chorusSpot(Origin.GREW));
		blocked.add(plant("Wheat", 5, 5, Origin.UNKNOWN, InLayout.NONE));
		assertFalse(use(blocked, 0).ingredient());
	}

	@Test
	void wrongSoilMeansNothingSpawnsThere() {
		String[][] soil = new String[10][10];
		for (String[] col : soil) java.util.Arrays.fill(col, "minecraft:farmland");
		assertFalse(Usage.of(chorusSpot(Origin.GREW), kinds, soil).getFirst().ingredient());
		soil[5][5] = "minecraft:end_stone";
		assertTrue(Usage.of(chorusSpot(Origin.GREW), kinds, soil).getFirst().ingredient());
	}

	@Test
	void placedOnesStayAndGrownOnesAreYours() {
		assertTrue(use(List.of(plant("Chloronite", 0, 0, Origin.PLACED, InLayout.NONE)), 0).ingredient());
		assertFalse(use(List.of(plant("Chloronite", 0, 0, Origin.GREW, InLayout.NONE)), 0).ingredient());
		assertFalse(use(List.of(plant("Chloronite", 0, 0, Origin.UNKNOWN, InLayout.NONE)), 0).ingredient());
		// Never seen growing, and a Chorus (they jump around) is on the plot: that's what it's for
		assertTrue(use(List.of(plant("Chloronite", 0, 0, Origin.UNKNOWN, InLayout.NONE), plant("Chorus Fruit", 8, 8, Origin.GREW, InLayout.NONE)), 0).ingredient());
	}

	@Test
	void theTrackedLayoutDecides() {
		assertTrue(use(List.of(plant("Magic Jellybean", 0, 0, Origin.GREW, InLayout.INGREDIENT)), 0).ingredient());
		assertFalse(use(List.of(plant("Magic Jellybean", 0, 0, Origin.PLACED, InLayout.TARGET)), 0).ingredient());
		List<Usage.Plant> target = new ArrayList<>(chorusSpot(Origin.GREW));
		Usage.Plant p = target.getFirst();
		target.set(0, new Usage.Plant(p.crop(), p.x(), p.z(), p.w(), p.h(), true, Origin.GREW, InLayout.TARGET));
		assertFalse(use(target, 0).ingredient());
	}

	@Test
	void cropsAreAlwaysHarvest() {
		// Sugar Cane that grows Jellybeans still counts as harvest, but says what it helps
		List<Usage.Plant> plants = new ArrayList<>();
		int n = 0;
		for (int x = 4; x <= 6; x++) for (int z = 4; z <= 6; z++) if (x != 5 || z != 5) plants.add(plant(n++ < 5 ? "Sugar Cane" : "Duskbloom", x, z, Origin.UNKNOWN, InLayout.INGREDIENT));
		assertFalse(use(plants, 0).ingredient());
		assertTrue(use(plants, 0).grows().contains("Magic Jellybean"));
		assertTrue(use(List.of(plant("Fire", 0, 0, Origin.UNKNOWN, InLayout.NONE)), 0).ingredient());
		assertFalse(Greenhouses.harvestable("Dead Plant", 1, 1));
		assertFalse(Greenhouses.harvestable("Fire", 1, 1));
		assertTrue(Greenhouses.harvestable("Wheat", 8, 8));
		assertTrue(Greenhouses.harvestable("Glasscorn", 7, 9));
		assertFalse(Greenhouses.harvestable("Magic Jellybean", 60, 120));
	}

	// ---- What was seen growing ---------------------------------------------------------------------------------------

	private static Origins.Seen seen(String crop, int x, int z, boolean growing, boolean look, boolean put) {
		return new Origins.Seen(crop, x, z, 1, 1, growing, look, put);
	}

	private static Origin at(Map<String, Origins.Entry> m, int x, int z) {
		return m.get(Origins.cell(x, z)).origin;
	}

	@Test
	void remembersWhatGrew() {
		var first = Origins.next(null, List.of(seen("Chloronite", 0, 0, true, false, false), seen("Chloronite", 1, 0, false, false, false), seen("Godseed", 2, 0, false, true, false)));
		assertEquals(Origin.GREW, at(first, 0, 0));
		assertEquals(Origin.UNKNOWN, at(first, 1, 0));
		assertEquals(Origin.PLACED, at(first, 2, 0));
		var later = Origins.next(first, List.of(seen("Chloronite", 0, 0, false, false, false), seen("Chloronite", 1, 0, false, false, false),
				seen("Lonelily", 3, 0, false, false, false), seen("Chloronite", 4, 0, false, false, true)));
		assertEquals(Origin.GREW, at(later, 0, 0), "fully grown now, but it grew here");
		assertEquals(Origin.UNKNOWN, at(later, 1, 0));
		assertEquals(Origin.GREW, at(later, 3, 0), "turned up on an empty cell");
		assertEquals(Origin.PLACED, at(later, 4, 0), "you put it there");
		assertFalse(later.containsKey("2,0"), "gone");
	}

	@Test
	void harvestedAndPlacedAgain() {
		var a = Origins.next(null, List.of(seen("Chloronite", 0, 0, true, false, false), seen("Wheat", 5, 5, false, false, false)));
		var b = Origins.next(a, List.of(seen("Chloronite", 0, 0, false, false, true)));
		assertEquals(Origin.PLACED, at(b, 0, 0));
		var c = Origins.next(b, List.of(seen("Chloronite", 0, 0, false, false, false)));
		assertEquals(Origin.PLACED, at(c, 0, 0), "stays that way");
		// Another plant on a cell that wasn't empty: can't tell
		var d = Origins.next(a, List.of(seen("Chloronite", 5, 5, false, false, false)));
		assertEquals(Origin.UNKNOWN, at(d, 5, 5));
	}

	@Test
	void whileLoadingOnlyWhatYouPlacedIsNoted() {
		var known = Origins.next(null, List.of(seen("Chloronite", 0, 0, true, false, false)));
		Origins.addCertain(known, List.of(seen("Chloronite", 1, 1, false, false, true), seen("Chloronite", 2, 2, false, false, false)));
		assertEquals(Set.of("0,0", "1,1"), known.keySet());
	}

	@Test
	void savedPlotsMoveToTheNewWaterRule() {
		var s = new Greenhouses.Snapshot();
		for (int i = 0; i < 2; i++) {
			var p = new Greenhouses.PlantSnap();
			p.crop = "Sunflower";
			p.key = "k" + i;
			p.max = 15;
			p.from = i == 0 ? 8 : 1; // 7 to go: enough; 14 to go: stops on the way
			p.water = 100.0;
			p.loss = 20;
			s.plants.add(p);
			s.events.add(new PlantEvents.Event(6_000, PlantEvents.Kind.DRY, "Sunflower needs water", "Plot 4", p.key));
		}
		Greenhouses.toWaterRule1(s, 1_000);
		Greenhouses.toWaterRule1(s, 1_000); // only once
		assertEquals(1, s.events.size());
		assertEquals("k1", s.events.getFirst().key());
		assertEquals(10_000, s.events.getFirst().at()); // the 6th tick was below 0, the 10th reaches −100
	}

	@Test
	void enoughWaterMeansNothingToDo() {
		assertTrue(new PlotInfo.Water(60, -1, 1000, 20, 0, false).enough());
		assertFalse(new PlotInfo.Water(20, 500, -1, 20, 0, false).enough());
		assertFalse(new PlotInfo.Water(100, -1, -1, 20, 0, false).enough(), "no growth timer yet: can't tell");
	}
}
