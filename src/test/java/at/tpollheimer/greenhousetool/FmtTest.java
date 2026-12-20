package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.util.Fmt;

class FmtTest {
	@Test
	void coinsLikeTheSite() {
		assertEquals("42.7M", Fmt.coins(42_712_345));
		assertEquals("1.23B", Fmt.coins(1_234_000_000));
		assertEquals("950.0K", Fmt.coins(950_000));
		assertEquals("12", Fmt.coins(12.4));
	}

	@Test
	void amounts() {
		assertEquals("521", Fmt.amount(521.2));
		assertEquals("45.4", Fmt.amount(45.43));
		assertEquals("1.94", Fmt.amount(1.94));
		assertEquals("0", Fmt.amount(0));
	}

	@Test
	void durations() {
		assertEquals(6_020_000, Fmt.parseDuration("1h 40m 20s"));
		assertEquals(2_400_000, Fmt.parseDuration("40m"));
		assertEquals(6_258_000, Fmt.parseDuration("104.3"));
		assertEquals(-1, Fmt.parseDuration("soon"));
		assertEquals("1h 44m", Fmt.duration(6_260_000));
		assertEquals("12m 5s", Fmt.duration(725_000));
		assertEquals("2d 3h", Fmt.duration((2 * 24 + 3) * 3_600_000L));
	}
}
