package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.onboarding.Changelog;

class ChangelogTest {
	@Test
	void versionsCompareByNumber() {
		assertTrue(Changelog.compare("1.10.2", "1.9.0") > 0);
		assertEquals(0, Changelog.compare("1.16.0+26.2", "1.16.0"));
		assertEquals("1.16.0", Changelog.plain("1.16.0+26.3"));
	}

	@Test
	void onlyWhatsNewSinceYourVersion() {
		Changelog.load();
		List<Changelog.Entry> since = Changelog.between("1.14.0", "1.16.0");
		assertEquals(List.of("1.16.0", "1.15.0"), since.stream().map(Changelog.Entry::version).toList());
		assertTrue(Changelog.between(null, "1.16.0").size() > 10);
		assertTrue(Changelog.between("1.16.0", "1.16.0").isEmpty());
	}
}
