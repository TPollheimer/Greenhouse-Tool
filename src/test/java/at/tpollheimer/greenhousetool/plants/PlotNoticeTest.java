package at.tpollheimer.greenhousetool.plants;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.plants.PlotNotice.Say;

class PlotNoticeTest {
	private final PlotNotice n = new PlotNotice();

	/** Ticks from {@code from} to {@code to}; how often it said START and DONE. */
	private String stay(String plot, boolean plants, long from, long to, long readyAt) {
		int start = 0, done = 0;
		for (long t = from; t <= to; t += 50) {
			Say s = n.on(plot, plants, t >= readyAt, t);
			if (s == Say.START) start++;
			if (s == Say.DONE) done++;
		}
		return start + "/" + done;
	}

	@Test
	void oncePerVisit() {
		assertEquals("1/1", stay("a", true, 0, 120_000, 21_000));
		assertEquals("1/1", stay("b", true, 121_000, 180_000, 142_000));
		// Back within five minutes of leaving: nothing new to say. Much later: again.
		assertEquals("0/0", stay("a", true, 181_000, 220_000, 202_000));
		stay("b", true, 221_000, 230_000, 242_000);
		assertEquals("1/1", stay("a", true, 700_000, 730_000, 721_000));
	}

	@Test
	void runningAcrossSaysNothing() {
		assertEquals("0/0", stay("a", true, 0, 1_000, 21_000));
		assertEquals("0/0", stay("b", false, 1_050, 60_000, 22_000)); // no plants there
	}

	@Test
	void leftTooEarlyStartsAgain() {
		assertEquals("1/0", stay("a", true, 0, 10_000, 21_000));
		stay("b", false, 10_050, 11_000, 31_000);
		assertEquals("1/1", stay("a", true, 11_050, 40_000, 32_000));
		n.leave();
		assertEquals("0/0", stay("a", true, 45_000, 70_000, 66_000));
		n.reset();
		assertEquals("1/1", stay("a", true, 75_000, 100_000, 96_000));
	}
}
