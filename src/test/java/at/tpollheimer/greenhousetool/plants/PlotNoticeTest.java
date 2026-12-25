package at.tpollheimer.greenhousetool.plants;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.plants.PlotNotice.Say;

class PlotNoticeTest {
	private static final long CYCLE = 6_000_000;
	private final PlotNotice n = new PlotNotice();

	/** Ticks from {@code from} to {@code to}; how often it said START and DONE. */
	private String stay(String plot, boolean plants, boolean needed, long from, long to, long readyAt) {
		int start = 0, done = 0;
		for (long t = from; t <= to; t += 50) {
			Say s = n.on(plot, plants, needed, t >= readyAt, t);
			if (s == Say.START) start++;
			if (s == Say.DONE) done++;
		}
		return start + "/" + done;
	}

	@Test
	void oncePerVisitAndOnlyIfNeeded() {
		assertEquals("1/1", stay("a", true, true, 0, 120_000, 5_000));
		assertEquals("0/0", stay("b", true, false, 121_000, 180_000, 122_000));
		n.leave();
		assertEquals("0/0", stay("a", true, false, 200_000, 260_000, 201_000));
		n.leave();
		assertEquals("1/1", stay("a", true, true, 300_000, 330_000, 304_000));
	}

	@Test
	void runningAcrossSaysNothing() {
		assertEquals("0/0", stay("a", true, true, 0, 1_000, 5_000));
		assertEquals("0/0", stay("b", false, true, 1_050, 60_000, 22_000)); // no plants there
	}

	private static Greenhouses.Snapshot plot(long analysedAt) {
		var s = new Greenhouses.Snapshot();
		s.analysedAt = analysedAt;
		return s;
	}

	@Test
	void onlyAStageOrADecayAttemptChangesAPlot() {
		long anchor = 1_000_000_000L; // a growth stage passed exactly here, the next one CYCLE later
		assertTrue(Greenhouses.canHaveChanged(null, anchor, anchor, CYCLE));
		assertTrue(Greenhouses.canHaveChanged(plot(0), anchor, anchor, CYCLE), "never fully read");
		assertTrue(Greenhouses.canHaveChanged(plot(anchor + 1), anchor + 2, 0, CYCLE), "growth timer unknown");
		assertFalse(Greenhouses.canHaveChanged(plot(anchor + 1_000), anchor + CYCLE - 1, anchor, CYCLE), "same stage");
		assertTrue(Greenhouses.canHaveChanged(plot(anchor + 1_000), anchor + CYCLE + 1, anchor, CYCLE), "a stage passed");

		var s = plot(anchor + 1_000);
		var p = new Greenhouses.PlantSnap();
		p.canDecay = true;
		p.decayAt = anchor + 10_000;
		s.plants.add(p);
		assertFalse(Greenhouses.canHaveChanged(s, anchor + 9_000, anchor, CYCLE), "attempt not due yet");
		assertTrue(Greenhouses.canHaveChanged(s, anchor + 11_000, anchor, CYCLE), "attempt was due");
		p.canDecay = false;
		assertFalse(Greenhouses.canHaveChanged(s, anchor + 11_000, anchor, CYCLE), "still has mutations to help: can't decay");
	}
}
