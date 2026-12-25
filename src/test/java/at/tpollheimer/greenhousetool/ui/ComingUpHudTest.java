package at.tpollheimer.greenhousetool.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.util.Fmt;

class ComingUpHudTest {
	@Test
	void theWateringLineIsShort() {
		assertEquals("Water 24 plants, free 16h", ComingUpHud.tripText(24, 16 * 3_600_000L + 59 * 60_000L));
		assertEquals("Water 1 plant, free " + Fmt.duration(7_200_000), ComingUpHud.tripText(1, 7_200_000));
		assertEquals("Water 3 plants, then done", ComingUpHud.tripText(3, -1));
	}
}
