package at.tpollheimer.greenhousetool.plants;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.plants.WaterPlan.Drinker;
import at.tpollheimer.greenhousetool.plants.WaterPlan.Plan;

class WaterPlanTest {
	private static Drinker d(int plot, double water, int left) {
		return new Drinker(plot, water, 20, 0, left);
	}

	@Test
	void nothingToDo() {
		assertNull(WaterPlan.of(List.of()));
		assertNull(WaterPlan.of(List.of(d(4, 20, 3)))); // grown at -40 %
	}

	@Test
	void takesAlongWhatWouldNeedASecondTrip() {
		// Stops at tick 5 and at tick 8: go once, before tick 5. Filled up after 4 ticks, a Jellybean lasts to tick 14.
		Plan p = WaterPlan.of(List.of(d(4, 0, 100), d(12, 60, 100)));
		assertEquals(5, p.tick());
		assertEquals(2, p.plants());
		assertEquals(List.of(4, 12), p.plots());
		assertEquals(14, p.next());
	}

	@Test
	void setForGood() {
		// Filled up they make it to full growth
		Plan p = WaterPlan.of(List.of(d(9, -80, 6), d(9, 0, 9)));
		assertEquals(1, p.tick());
		assertEquals(2, p.plants());
		assertEquals(-1, p.next());
	}

	@Test
	void stoppedAlreadyMeansNow() {
		Plan p = WaterPlan.of(List.of(d(4, -100, 100), d(4, 100, 100)));
		assertEquals(0, p.tick());
		assertEquals(1, p.plants()); // the full one lasts exactly as long as the watered one: leave it
		assertEquals(10, p.next());
	}

	/** Played out tick by tick: water what the plan says when it says, and nothing stops before the next trip. */
	@Test
	void keepsItsWord() {
		Random r = new Random(9);
		for (int n = 0; n < 2_000; n++) {
			List<Drinker> all = new ArrayList<>();
			for (int i = 0; i < 1 + r.nextInt(12); i++) all.add(new Drinker(r.nextInt(3), r.nextInt(180) - 80, r.nextBoolean() ? 20 : 26, 0, 1 + r.nextInt(40)));
			Plan p = WaterPlan.of(all);
			if (p == null) continue;
			int there = Math.max(0, p.tick() - 1), watered = 0, firstStop = -1;
			for (Drinker d : all) {
				double w = d.water();
				int left = d.left();
				boolean take = d.stops() >= 0 && (p.next() < 0 || d.stops() < p.next());
				if (take) watered++;
				for (int t = 1; left > 0 && t < 200; t++) {
					if (t == there + 1 && take) w = 100;
					w -= d.loss();
					if (w <= -100) {
						firstStop = firstStop < 0 ? t : Math.min(firstStop, t);
						break;
					}
					left--;
				}
			}
			assertEquals(p.next(), firstStop, all.toString());
			assertEquals(p.plants(), watered, all.toString());
		}
	}
}
