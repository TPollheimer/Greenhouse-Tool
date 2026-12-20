package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.util.StageText;

class StageTextTest {
	private static final long H = 3_600_000, M = 60_000, S = 1000;

	@Test
	void readsTheWordingsTheToolMayUse() {
		assertEquals(H + 40 * M + 20 * S, StageText.remaining("Next Stage: 1h 40m 20s"));
		assertEquals(H + 2 * M, StageText.remaining("§7Next Growth Stage in §a1h2m"));
		assertEquals(H + 2 * M + 3 * S, StageText.remaining("Time until next stage: 01:02:03"));
		assertEquals(2 * M + 3 * S, StageText.remaining("next stage 02:03"));
		assertEquals(45 * M, StageText.remaining("NEXT STAGE IN 45m"));
	}

	@Test
	void ignoresTextWithoutATime() {
		assertEquals(-1, StageText.remaining("Next Stage: 5 stages left"));
		assertEquals(-1, StageText.remaining("Growth Stage: 3/8"));
		assertEquals(-1, StageText.remaining(null));
	}
}
