package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.data.GameData;
import at.tpollheimer.greenhousetool.tracker.TrackerData;

class TrackerDataTest {
	private static final long DAY = 86_400_000L;

	@BeforeAll
	static void data() {
		GameData.loadBundled();
	}

	private static TrackerData.Session session(long end, double helianthus) {
		TrackerData.Session s = new TrackerData.Session();
		s.start = end - 60_000;
		s.end = end;
		s.cells = 10;
		s.items.put("helianthus", helianthus);
		return s;
	}

	@Test
	void profitPerDayOverAWeek() {
		long now = 100 * DAY;
		TrackerData d = new TrackerData();
		d.trackingSince = now - 10 * DAY;
		for (int day = 0; day < 10; day++) d.sessions.add(session(now - day * DAY - 1000, 2)); // 1M a day
		assertEquals(1_000_000, d.perDay(7, now), 1);
		assertEquals(1_000_000, d.valueSince(now - DAY), 1);
		assertEquals(10_000_000, d.totalValue(), 1);
		assertEquals(10, d.countSince(0));
	}

	@Test
	void aSingleEarlyHarvestIsNotExtrapolated() {
		long now = 100 * DAY;
		TrackerData d = new TrackerData();
		d.trackingSince = now - 3_600_000;
		d.sessions.add(session(now - 1000, 2));
		assertEquals(1_000_000, d.perDay(7, now), 1, "counts as at least one day");
	}
}
