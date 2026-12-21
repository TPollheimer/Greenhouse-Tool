package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.meme.DropText;
import at.tpollheimer.greenhousetool.zoom.ZoomMath;

class DropAndZoomTest {
	@Test
	void ownDyeDropsCount() {
		assertEquals("Wild Strawberry Dye", DropText.dyeDrop("RARE DROP! Wild Strawberry Dye (+342% ✯ Magic Find)", "Tobi"));
		assertEquals("Mango Dye", DropText.dyeDrop("WOW! You found a Mango Dye!", "Tobi"));
		assertEquals("Nyanza Dye", DropText.dyeDrop("WOW! [MVP+] Tobi found a Nyanza Dye #1,234!", "Tobi"));
		assertEquals("Matcha Dye", DropText.dyeDrop("CRAZY RARE DROP! Matcha Dye", null));
	}

	@Test
	void otherDyeTextDoesNot() {
		assertNull(DropText.dyeDrop("WOW! [MVP+] SomeoneElse found a Nyanza Dye #1,234!", "Tobi"));
		assertNull(DropText.dyeDrop("[MVP+] Tobi: wild strawberry dye when? Wild Strawberry Dye pls", "Tobi"));
		assertNull(DropText.dyeDrop("[Bazaar] Bought 1x Wild Strawberry Dye for 40,000,000 coins!", "Tobi"));
		assertNull(DropText.dyeDrop("You purchased Mango Dye for 12,000,000 coins!", "Tobi"));
		assertNull(DropText.dyeDrop("[Greenhouse Tool] You found a Mango Dye!", "Tobi"));
		assertNull(DropText.dyeDrop("RARE DROP! Glossy Gemstone", "Tobi"));
	}

	@Test
	void rareDrops() {
		assertEquals(DropText.Rare.PHOENIX, DropText.rareDrop("PET DROP! Phoenix (+300% ✯ Magic Find)", "Tobi"));
		assertEquals(DropText.Rare.DAEDALUS_STICK, DropText.rareDrop("RARE DROP! Daedalus Stick (+250 ✯ Magic Find)", "Tobi"));
		assertEquals(DropText.Rare.ENDER_DRAGON, DropText.rareDrop("CRAZY RARE DROP! Ender Dragon", "Tobi"));
		assertEquals(DropText.Rare.ENDER_DRAGON, DropText.rareDrop("WOW! You found an Ender Dragon!", "Tobi"));
		assertNull(DropText.rareDrop("Autopet equipped your [Lvl 100] Ender Dragon! VIEW RULE", "Tobi"));
		assertNull(DropText.rareDrop("You summoned your Phoenix!", "Tobi"));
		assertNull(DropText.rareDrop("The Ender Dragon has been slain!", "Tobi"));
		assertNull(DropText.rareDrop("[MVP+] Tobi: daedalus stick when? Daedalus Stick pls", "Tobi"));
		assertNull(DropText.rareDrop("[Bazaar] Bought 1x Daedalus Stick for 30,000,000 coins!", "Tobi"));
		assertNull(DropText.rareDrop("WOW! [MVP+] Someone found a Phoenix!", "Tobi"));
	}

	@Test
	void rareItems() {
		assertEquals(DropText.Rare.PHOENIX, DropText.rareItem("PET", "[Lvl 1] Phoenix"));
		assertEquals(DropText.Rare.ENDER_DRAGON, DropText.rareItem("PET", "[Lvl 1] Ender Dragon"));
		assertEquals(DropText.Rare.DAEDALUS_STICK, DropText.rareItem("DAEDALUS_STICK", "Daedalus Stick"));
		assertNull(DropText.rareItem("PET", "[Lvl 100] Rose Dragon"));
		assertNull(DropText.rareItem("DAEDALUS_AXE", "Daedalus Axe"));
		assertNull(DropText.rareItem("PHOENIX_FEATHER", "Phoenix Feather"));
	}

	@Test
	void petFromTabList() {
		assertEquals("Rose Dragon", at.tpollheimer.greenhousetool.gear.PetTracker.fromTab(java.util.List.of("", " [Lvl 100] Rose Dragon", " MAX LEVEL")));
		assertEquals("Golden Dragon", at.tpollheimer.greenhousetool.gear.PetTracker.fromTab(java.util.List.of("[Lvl 200] Golden Dragon ✦")));
		assertEquals("-", at.tpollheimer.greenhousetool.gear.PetTracker.fromTab(java.util.List.of(" No pet selected")));
		assertNull(at.tpollheimer.greenhousetool.gear.PetTracker.fromTab(java.util.List.of(" 1,234 XP")));
	}

	@Test
	void slowerMouseWhileZoomed() {
		assertEquals(1f, ZoomMath.mouseFactor(0, 50), 1e-4);
		assertEquals(0.5f, ZoomMath.mouseFactor(1, 50), 1e-4);
		assertEquals(1f, ZoomMath.mouseFactor(1, 100), 1e-4);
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

	@Test
	void dyeItems() {
		assertTrue(DropText.isDye("DYE_WILD_STRAWBERRY", "Wild Strawberry Dye"));
		assertTrue(DropText.isDye("", "Mango Dye"));
		assertFalse(DropText.isDye("INK_SACK", "Ink Sack"));
		assertFalse(DropText.isDye("INK_SACK", "Lime Dye")); // plain vanilla dye: no montage
	}

	@Test
	void zoomEasesInAndOut() {
		float p = 0;
		for (int i = 0; i < 5; i++) p = ZoomMath.step(p, true, 0.02f, 0.2f);
		assertEquals(0.5f, p, 1e-4);
		assertEquals(0.85f, ZoomMath.factor(0.5f, 30), 1e-4); // halfway in time = halfway in zoom
		assertEquals(0.7f, ZoomMath.factor(1, 30), 1e-4);
		assertEquals(1f, ZoomMath.factor(0, 30), 1e-4);
		assertTrue(ZoomMath.factor(0.1f, 30) > 0.98f); // slow start
		assertEquals(1f, ZoomMath.step(0, true, 0.001f, 0), 0); // instant
		assertEquals(0f, ZoomMath.step(1, false, 1f, 0.2f), 0);
	}
}
