package at.tpollheimer.greenhousetool.plants;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class SettleTest {
	private final Settle s = new Settle();

	/** Reads once a second; plants arrive one per second until {@code total}; returns the second it was done. */
	private int secondsUntilDone(int total, int known) {
		s.arrive(0);
		for (int t = 0; t <= 60; t++) {
			int there = Math.min(total, t + 1);
			if (s.read(there, true, known < 0 ? -1 : Math.max(0, known - there), true, t * 1000L)) return t;
		}
		return -1;
	}

	@Test
	void quickWhenEverythingKnownIsBack() {
		assertEquals(2, secondsUntilDone(1, 1));
		assertEquals(5, secondsUntilDone(4, 4)); // the 4th came after 3 s, then 2 s the same
	}

	@Test
	void aPlotReadForTheFirstTimeWaitsABitLonger() {
		assertEquals(5, secondsUntilDone(1, -1));
	}

	@Test
	void missingPlantsWaitButNeverLongerThan20Seconds() {
		assertEquals(20, secondsUntilDone(3, 5));
		assertEquals(20, secondsUntilDone(100, -1)); // keeps changing
	}

	@Test
	void notBeforeItsChunksAreThere() {
		s.arrive(0);
		assertFalse(s.read(1, true, 0, false, 30_000));
		assertTrue(s.read(1, true, 0, true, 31_000));
		assertTrue(s.read(2, true, 3, true, 32_000), "stays done while you're there");
		s.arrive(40_000);
		assertFalse(s.done());
		assertFalse(s.read(2, true, 0, true, 40_000));
	}

	@Test
	void anEmptyPlotTakesTheFullTime() {
		s.arrive(0);
		assertFalse(s.read(0, false, -1, true, 0));
		assertFalse(s.read(0, false, -1, true, 10_000));
		assertTrue(s.read(0, false, -1, true, 20_000));
	}
}
