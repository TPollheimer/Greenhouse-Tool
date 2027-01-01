package at.tpollheimer.greenhousetool.plants;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** The scoreboard's pest line, as in the user's Garden on 2026-12-29. */
class PestLineTest {
	@Test
	void readsTheGardenLine() {
		assertEquals(8, PestLine.pests(" ⏣ The Garden ൠ x8"));
		assertEquals(0, PestLine.pests("  Plot - 12 ൠ x1"));
		assertEquals(0, PestLine.pests(" ⏣ The Garden"));
		assertTrue(PestLine.debuff(" ⏣ The Garden ൠ x8", true));
		assertFalse(PestLine.debuff(" ⏣ The Garden ൠ x5", false), "green: Bonus Pest Chance allows that many");
		assertFalse(PestLine.debuff(" ⏣ The Garden ൠ x2", true), "fewer than 4 never cost fortune");
	}
}
