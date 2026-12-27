package at.tpollheimer.greenhousetool.plants;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

/** The total ready to harvest over all greenhouses. */
class ReadyTotalTest {
	private static final long NOW = 1_800_000_000_000L;

	private static Greenhouses.Snapshot plot(int number) {
		var s = new Greenhouses.Snapshot();
		s.number = number;
		s.savedAt = NOW;
		return s;
	}

	private static Greenhouses.PlantSnap add(Greenhouses.Snapshot s, String crop, int stage, int max, int n) {
		Greenhouses.PlantSnap p = null;
		for (int i = 0; i < n; i++) {
			p = new Greenhouses.PlantSnap();
			p.crop = crop;
			p.from = p.to = stage;
			p.max = max;
			s.plants.add(p);
		}
		return p;
	}

	@Test
	void addsUpAllPlotsAndOnlyWhatsToHarvest() {
		var a = plot(4);
		var b = plot(12);
		add(a, "Chorus Fruit", 12, 12, 3);
		add(a, "Chorus Fruit", 5, 12, 9); // still growing
		add(b, "Chorus Fruit", 12, 12, 2);
		add(b, "Cactus", 8, 8, 6); // normal crops count
		add(b, "Coalroot", 8, 8, 1).ingredient = true; // stays
		add(b, "Thornshade", 8, 8, 1).placed = true;
		add(b, "Dead Plant", 1, 1, 1);
		assertEquals("Total ready to harvest: 11 (6× Cactus, 5× Chorus Fruit)", Greenhouses.readyTotal(List.of(a, b), NOW));
		assertEquals(3, LoginSummary.lines(List.of(a, b), NOW).get(0).grown());
		assertEquals(8, LoginSummary.lines(List.of(a, b), NOW).get(1).grown());
	}

	@Test
	void manyKindsStayShortAndNothingSaysNothing() {
		var s = plot(1);
		assertNull(Greenhouses.readyTotal(List.of(s), NOW));
		String[] crops = {"Wheat", "Carrot", "Potato", "Melon", "Pumpkin", "Cactus", "Sunflower"};
		for (int i = 0; i < crops.length; i++) add(s, crops[i], 8, 8, 10 - i);
		assertEquals("Total ready to harvest: 49 (10× Wheat, 9× Carrot, 8× Potato, 7× Melon, 6× Pumpkin, 9 more)", Greenhouses.readyTotal(List.of(s), NOW));
	}
}
