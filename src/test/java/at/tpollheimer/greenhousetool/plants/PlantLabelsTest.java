package at.tpollheimer.greenhousetool.plants;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.plants.PlantLabels.Plant;
import at.tpollheimer.greenhousetool.util.Fmt;

class PlantLabelsTest {
	private static final long H = 3_600_000;

	private static Plant plant(String crop, double x, double z, int stage, int max, double level, long dryIn) {
		return new Plant(crop, x, z, stage, stage, max, level, false, dryIn, false);
	}

	@Test
	void oneLabelPerKind() {
		List<Plant> plants = new ArrayList<>();
		for (int i = 0; i < 24; i++) plants.add(plant("Magic Jellybean", i % 6, i / 6, 47 + i % 15, 120, 100, 17 * H));
		for (int i = 0; i < 3; i++) plants.add(plant("Chorus Fruit", i, 8, 4 + i, 12, 100, PlantLabels.ENOUGH));
		var g = PlantLabels.groups(plants);
		assertEquals(2, g.size());
		assertEquals("24× Magic Jellybean 47–61/120", g.get(0).head());
		assertEquals("Water 100% · needs water in " + Fmt.duration(17 * H), g.get(0).water());
		assertEquals("3× Chorus Fruit 4–6/12", g.get(1).head());
		assertEquals("", g.get(1).water());
	}

	@Test
	void theFirstToStopCounts() {
		var g = PlantLabels.groups(List.of(plant("Chloronite", 0, 0, 3, 10, 40, 9 * H), plant("Chloronite", 1, 0, 3, 10, -60, 2 * H), plant("Chloronite", 2, 0, 9, 10, 80, PlantLabels.ENOUGH)));
		assertEquals("Water -60% · needs water in " + Fmt.duration(2 * H) + " (2 of 3)", g.getFirst().water());
		assertEquals("Chloronite 3/10", PlantLabels.groups(List.of(plant("Chloronite", 0, 0, 3, 10, 40, PlantLabels.ENOUGH))).getFirst().head());
	}

	@Test
	void unknownWaterAndCropsWithoutAStage() {
		Plant unread = new Plant("Magic Jellybean", 0, 0, 59, 59, 120, 0, false, PlantLabels.ENOUGH, true);
		assertEquals("Water ?", PlantLabels.groups(List.of(unread)).getFirst().water());
		var g = PlantLabels.groups(List.of(unread, plant("Magic Jellybean", 1, 0, 60, 120, 20, H)));
		assertEquals("Water 20% · needs water in " + Fmt.duration(H) + " (1 of 2) · 1× water ?", g.getFirst().water());
		// A normal crop only gets a label if it needs water
		assertTrue(PlantLabels.groups(List.of(plant("Wheat", 0, 0, 0, 0, 100, PlantLabels.ENOUGH))).isEmpty());
		assertEquals("Wheat", PlantLabels.groups(List.of(plant("Wheat", 0, 0, 0, 0, 0, H))).getFirst().head());
	}

	@Test
	void mixedRowsDontPutLabelsOnTopOfEachOther() {
		// Sunflower and Moonflower in turns: both have their middle in the same place
		List<Plant> plants = new ArrayList<>();
		for (int x = 0; x < 10; x++) for (int z = 0; z < 10; z++) plants.add(plant((x + z) % 2 == 0 ? "Sunflower" : "Moonflower", x, z, 8, 15, 0, H));
		var g = PlantLabels.groups(plants);
		Plant a = plants.get(g.get(0).at()), b = plants.get(g.get(1).at());
		assertTrue(Math.hypot(a.x() - b.x(), a.z() - b.z()) >= PlantLabels.APART);
		assertEquals("Sunflower", a.crop());
		assertEquals("Moonflower", b.crop());
	}
}
