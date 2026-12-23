package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.plants.ProfileData;

/** When Skyblocker's profile ID is this connection's, even without seeing the "Profile ID:" chat line. */
class ProfileDataTest {
	private static final UUID ME = UUID.randomUUID(), ALT = UUID.randomUUID();

	@Test
	void firstConnectionOrFreshLine() {
		assertTrue(ProfileData.trusted("a", false, null, null, ME, 0));
		assertTrue(ProfileData.trusted("a", true, "a", ALT, ME, 0));
	}

	@Test
	void aDifferentIdIsNew() {
		assertTrue(ProfileData.trusted("b", false, "a", ME, ME, 0));
		assertTrue(ProfileData.trusted("b", false, "a", ALT, ME, 0));
	}

	@Test
	void theSameIdOnTheSameAccountAfterAWhile() {
		assertFalse(ProfileData.trusted("a", false, "a", ME, ME, 5_000));
		assertTrue(ProfileData.trusted("a", false, "a", ME, ME, 15_000));
	}

	@Test
	void anotherAccountNeverGetsTheOldId() {
		assertFalse(ProfileData.trusted("a", false, "a", ALT, ME, 600_000));
		assertFalse(ProfileData.trusted("a", false, "a", ME, null, 600_000));
	}
}
