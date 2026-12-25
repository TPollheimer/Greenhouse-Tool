package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class StagesAndClockTest {
	@Test
	void petFromTabList() {
		assertEquals("Rose Dragon", at.tpollheimer.greenhousetool.gear.PetTracker.fromTab(java.util.List.of("", " [Lvl 100] Rose Dragon", " MAX LEVEL")));
		assertEquals("Golden Dragon", at.tpollheimer.greenhousetool.gear.PetTracker.fromTab(java.util.List.of("[Lvl 200] Golden Dragon ✦")));
		assertEquals("-", at.tpollheimer.greenhousetool.gear.PetTracker.fromTab(java.util.List.of(" No pet selected")));
		assertNull(at.tpollheimer.greenhousetool.gear.PetTracker.fromTab(java.util.List.of(" 1,234 XP")));
	}


	@Test
	void plantStages() {
		assertEquals(37, at.tpollheimer.greenhousetool.plants.PlantStages.read("Growth Stage: 37/120", 120));
		assertEquals(3, at.tpollheimer.greenhousetool.plants.PlantStages.read("Stage 3 of 8", 8));
		assertEquals(12, at.tpollheimer.greenhousetool.plants.PlantStages.read("12/120", 120));
		assertEquals(-1, at.tpollheimer.greenhousetool.plants.PlantStages.read("Water: 40/100", 120));
		assertEquals(-1, at.tpollheimer.greenhousetool.plants.PlantStages.read("Stage 3/8", 120));
		assertEquals(37, at.tpollheimer.greenhousetool.plants.PlantStages.fromHeadName("magicjellybean_37", 120));
		assertEquals(-1, at.tpollheimer.greenhousetool.plants.PlantStages.fromHeadName("magicjellybean", 120));
		assertEquals("~12/120", at.tpollheimer.greenhousetool.plants.PlantStages.range(12, 12, 120));
		assertEquals("12–20/120", at.tpollheimer.greenhousetool.plants.PlantStages.range(12, 20, 120));
		long h = 3_600_000L;
		// ticks at 10h, 12h, 14h …: from 11h to 15h passes 12h and 14h
		assertEquals(2, at.tpollheimer.greenhousetool.plants.PlantStages.ticksBetween(11 * h, 15 * h, 10 * h, 2 * h));
		assertEquals(39, at.tpollheimer.greenhousetool.plants.PlantStages.stageNow(37, 11 * h, 15 * h, 120, 10 * h, 2 * h));
		assertEquals(8, at.tpollheimer.greenhousetool.plants.PlantStages.stageNow(7, 0, 100 * h, 8, 0, 2 * h));
		// at stage 118/120, next tick in 30 min, cycle 2h: full in 30 min + 2h
		assertEquals(150 * 60_000L, at.tpollheimer.greenhousetool.plants.PlantStages.untilFull(118, 120, 30 * 60_000L, 0, 2 * h));
	}

	@Test
	void growthClock() {
		// 1 s real, 19 server ticks: 50 ms of lag
		assertEquals(50, at.tpollheimer.greenhousetool.tracker.GrowthClock.lag(1000, 19));
		assertEquals(0, at.tpollheimer.greenhousetool.tracker.GrowthClock.lag(60_000, 10)); // away
		// Max upgrades with growth attribute 50: 1h 44m 20.87s
		assertEquals(6_260_870, at.tpollheimer.greenhousetool.tracker.GrowthClock.formula(10, 200, 9, 50), 1);
		// Two readings 3 cycles apart, the real cycle 2 s shorter than set
		long len = 6_262_000, real = 6_260_000;
		assertEquals(real, at.tpollheimer.greenhousetool.tracker.GrowthClock.measuredCycle(1_000_000, 1_000_000 + 3 * real, 0, len));
		// With lag counted in between, that time isn't part of the cycle
		assertEquals(real, at.tpollheimer.greenhousetool.tracker.GrowthClock.measuredCycle(1_000_000, 1_000_000 + 3 * real + 900, 900, len));
		assertEquals(-1, at.tpollheimer.greenhousetool.tracker.GrowthClock.measuredCycle(1_000_000, 1_000_000 + 1000, 0, len));
	}
}
