package at.tpollheimer.greenhousetool.plants;

import static org.junit.jupiter.api.Assertions.*;

import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.plants.JellyContest.Contest;
import at.tpollheimer.greenhousetool.plants.JellyContest.Jelly;

/** All Magic Jellybeans done, and the Sugar Cane contest after that. */
class JellyContestTest {
	private static final long M = 60_000L, H = 60 * M, CYCLE = 107 * M;
	private static final ZoneId VIENNA = ZoneId.of("Europe/Vienna");
	/** From the calendar Skyblocker loads (hysky.de/api/calendar, 2026-12-29); the last three of that SkyBlock year. */
	private static final List<Contest> CONTESTS = List.of(contest(1798208100, "Cocoa Beans", "Melon Slice", "Sugar Cane"),
			contest(1798643700, "Sunflower", "Sugar Cane", "Cactus"), contest(1798647300, "Melon Slice", "Moonflower", "Potato"),
			contest(1798650900, "Pumpkin", "Cocoa Beans", "Mushroom"));
	private static final long CANE = 1798643700_000L, NOW = CANE - 10 * H;

	private static Contest contest(long start, String... crops) {
		return new Contest(start * 1000, (start + 1199) * 1000, List.of(crops));
	}

	private static Greenhouses.Snapshot plot(int number, int... stages) {
		var s = new Greenhouses.Snapshot();
		s.number = number;
		s.savedAt = NOW;
		for (int stage : stages) {
			var p = new Greenhouses.PlantSnap();
			p.crop = "Magic Jellybean";
			p.from = p.to = stage;
			p.max = 120;
			s.plants.add(p);
		}
		return s;
	}

	@Test
	void theLastOneOnAnyPlotCounts() {
		var other = plot(12);
		var placed = plot(9, 120, 118);
		placed.plants.getFirst().placed = true; // placed ones don't grow
		Jelly j = JellyContest.jelly(List.of(plot(4, 120, 117), placed, other), NOW, NOW + H, CYCLE);
		assertEquals(3, j.total());
		assertEquals(1, j.done());
		assertEquals(NOW + H + 2 * CYCLE, j.doneAt());
		assertEquals(2, j.plots().size());
		assertEquals("Magic Jellybean: 1 of 3 done, all in 4h 34m", JellyContest.jellyText(j, NOW));
		assertNull(JellyContest.jelly(List.of(other), NOW, NOW + H, CYCLE));
	}

	@Test
	void theContestAfterThat() {
		Jelly j = JellyContest.jelly(List.of(plot(4, 117)), NOW, NOW + H, CYCLE);
		assertEquals("Sugar Cane contest after that: " + JellyContest.clock(CANE, NOW, VIENNA) + " (in 10h 0m)", JellyContest.contestText(j, CONTESTS, NOW, VIENNA));
		assertEquals("16:15", JellyContest.clock(CANE, CANE, VIENNA));
		// All done, and it's running
		Jelly done = JellyContest.jelly(List.of(plot(4, 120)), CANE + 5 * M, 0, CYCLE);
		assertEquals("Magic Jellybean: all 1 done", JellyContest.jellyText(done, CANE));
		assertEquals("Sugar Cane contest is on NOW, 14m 59s left", JellyContest.contestText(done, CONTESTS, CANE + 5 * M, VIENNA));
	}

	@Test
	void aContestThatsNearlyOverDoesntCount() {
		assertEquals(1, JellyContest.next(CONTESTS, "Sugar Cane", CANE + 14 * M, 5).size());
		assertEquals(0, JellyContest.next(CONTESTS, "Sugar Cane", CANE + 16 * M, 5).size());
	}

	@Test
	void saysSoWhenItCantKnow() {
		// Done after this year's last Sugar Cane contest: next year's crops aren't drawn yet
		Jelly late = JellyContest.jelly(List.of(plot(4, 100)), NOW, NOW + H, CYCLE);
		assertTrue(JellyContest.contestText(late, CONTESTS, NOW, VIENNA).startsWith("No Sugar Cane contest after that this SkyBlock year (known until "));
		assertTrue(JellyContest.contestText(late, List.of(), NOW, VIENNA).startsWith("Contest times not loaded"));
		// No growth timer read yet
		Jelly unknown = JellyContest.jelly(List.of(plot(4, 100), plot(9, 120)), NOW, 0, CYCLE);
		assertEquals("Magic Jellybean: 1 of 2 done, no growth timer yet", JellyContest.jellyText(unknown, NOW));
		assertNull(JellyContest.contestText(unknown, CONTESTS, NOW, VIENNA));
	}
}
