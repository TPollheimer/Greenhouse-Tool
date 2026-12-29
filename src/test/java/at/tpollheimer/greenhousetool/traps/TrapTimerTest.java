package at.tpollheimer.greenhousetool.traps;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Set;

import com.google.gson.Gson;

import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.traps.TrapTimer.Alert;
import at.tpollheimer.greenhousetool.traps.TrapTimer.Reading;

/** Pest traps: reading the tab list, when they're full while you're away, and how often that's said. */
class TrapTimerTest {
	private static final long M = TrapTimer.MINUTE, NOW = 1_800_000_000_000L, FIVE = 5 * M;
	private static final Reading EMPTY = new Reading(3, Set.of(), Set.of()), FULL = new Reading(3, Set.of(1, 2, 3), Set.of());

	/** In the Garden: full traps, emptied at NOW while you're there. */
	private static TrapTimer emptied() {
		TrapTimer t = new TrapTimer();
		t.read(FULL, NOW - 2_000);
		t.read(FULL, NOW - 1_000);
		assertTrue(t.read(EMPTY, NOW));
		return t;
	}

	@Test
	void readsTheTabList() {
		// The user's Garden, 2026-12-27
		assertEquals(new Reading(3, Set.of(1, 2, 3), Set.of()), Reading.parse(List.of("Area: Garden", " Pest Traps: 3/3", " Full Traps: #1, #2, #3", " No Bait: None")));
		assertEquals(new Reading(2, Set.of(), Set.of(2)), Reading.parse(List.of("Pest Traps: 2/3", "Full Traps: None", "No Bait: #2")));
		assertNull(Reading.parse(List.of("Area: Hub")));
		assertNull(Reading.parse(List.of("Pest Traps: 3/3")), "half a widget says nothing");
	}

	@Test
	void saysItOnceWhenFullAndRemindsEveryFiveMinutes() {
		TrapTimer t = emptied();
		t.left();
		assertNull(t.due(NOW + 39 * M, false, FIVE));
		long full = NOW + 40 * M;
		assertEquals(new Alert(Set.of(1, 2, 3), false), t.due(full, false, FIVE));
		for (long s = 1; s < 300; s++) assertNull(t.due(full + s * 1_000, false, FIVE), "once is enough");
		assertNotNull(t.due(full + FIVE, false, FIVE));
		assertNull(t.due(full + FIVE + 1_000, false, FIVE));
		// Reminder off: only the first line
		TrapTimer once = emptied();
		assertNotNull(once.due(full, false, 0));
		assertNull(once.due(full + 1_000 * M, false, 0));
	}

	@Test
	void stopLastsUntilTheyFillUpAgain() {
		TrapTimer t = emptied();
		long full = NOW + 40 * M;
		assertNotNull(t.due(full, false, FIVE));
		t.stop();
		assertNull(t.due(full + 60 * M, false, FIVE));
		// Back in the Garden: seen full, emptied, and full again later
		t.left();
		t.read(FULL, full + 61 * M);
		assertNull(t.due(full + 61 * M, true, FIVE));
		t.read(EMPTY, full + 61 * M + 1_000);
		assertNull(t.due(full + 61 * M + 1_000, true, FIVE));
		assertNotNull(t.due(full + 61 * M + 1_000 + t.fillMs, false, FIVE));
	}

	@Test
	void leavingThemFullKeepsReminding() {
		TrapTimer t = new TrapTimer();
		t.read(new Reading(3, Set.of(2), Set.of()), NOW);
		assertEquals(new Alert(Set.of(2), true), t.due(NOW, true, FIVE));
		assertEquals(new Alert(Set.of(2), true), t.due(NOW + FIVE, false, FIVE));
	}

	@Test
	void inTheGardenOnlyTheTabListCounts() {
		TrapTimer t = emptied();
		assertNull(t.due(NOW + 50 * M, true, FIVE), "worked out as full, but the tab list doesn't say so");
	}

	@Test
	void trapsEmptiedOneAfterTheOtherAreOneMessage() {
		TrapTimer t = new TrapTimer();
		t.read(FULL, NOW - 1_000);
		t.read(new Reading(3, Set.of(2, 3), Set.of()), NOW);
		t.read(new Reading(3, Set.of(3), Set.of()), NOW + 20_000);
		t.read(EMPTY, NOW + 40_000);
		assertNull(t.due(NOW + 40 * M, false, FIVE));
		assertNull(t.due(NOW + 40 * M + 20_000, false, FIVE));
		assertEquals(Set.of(1, 2, 3), t.due(NOW + 40 * M + 40_000, false, FIVE).traps());
	}

	@Test
	void withoutBaitNothingFillsUp() {
		TrapTimer t = emptied();
		Reading noBait = new Reading(3, Set.of(), Set.of(1, 2, 3));
		t.read(noBait, NOW + 1_000);
		assertNull(t.due(NOW + 500 * M, false, FIVE));
		// Bait put in a minute later: counts from then
		t.read(EMPTY, NOW + M);
		assertNull(t.due(NOW + 40 * M, false, FIVE));
		assertNotNull(t.due(NOW + 41 * M, false, FIVE));
	}

	@Test
	void learnsHowLongYoursTake() {
		// Back after 30 minutes and full: at most 30
		TrapTimer t = emptied();
		t.left();
		t.read(FULL, NOW + 30 * M);
		assertEquals(30 * M, t.fillMs);
		assertTrue(t.learned);
		// Back after 60 minutes and full: that says nothing about 40
		t = emptied();
		t.left();
		t.read(FULL, NOW + 60 * M);
		assertEquals(40 * M, t.fillMs);
		// Still not full after 50: longer than that
		t = emptied();
		t.left();
		t.read(EMPTY, NOW + 50 * M);
		assertEquals(62 * M + 30_000, t.fillMs);
		// Watched it fill: exactly that
		for (long s = 1; s < 5 * 60; s++) t.read(EMPTY, NOW + 50 * M + s * 1_000);
		t.read(FULL, NOW + 55 * M);
		assertEquals(55 * M, t.fillMs);
	}

	@Test
	void emptiedBeforeItWasFull() {
		// The user, 2026-12-29: trap #3 had pests in it but wasn't full, emptied it, "#3 should be full by now" kept coming
		TrapTimer t = new TrapTimer();
		t.read(EMPTY, NOW);
		t.left();
		assertNotNull(t.due(NOW + 41 * M, false, FIVE));
		t.opened(3, NOW + 42 * M);
		t.opened(1, NOW + 43 * M);
		t.opened(2, NOW + 44 * M);
		t.read(EMPTY, NOW + 44 * M + 1_000);
		t.left();
		for (long m = 45; m < 82; m++) assertNull(t.due(NOW + m * M, false, FIVE), "minute " + m);
		assertNotNull(t.due(NOW + 85 * M, false, FIVE));
		assertEquals(TrapTimer.DEFAULT_FILL, t.fillMs, "nothing learned from that");
	}

	@Test
	void theTabListEndsAWrongReminderEvenIfTheMenuWasMissed() {
		TrapTimer t = new TrapTimer();
		t.read(EMPTY, NOW);
		t.left();
		assertNotNull(t.due(NOW + 41 * M, false, FIVE));
		t.read(EMPTY, NOW + 45 * M); // in the Garden: not full
		t.left();
		for (long m = 45; m < 85; m++) assertNull(t.due(NOW + m * M, false, FIVE), "minute " + m);
	}

	@Test
	void lookingIntoAFullTrapKeepsItFull() {
		TrapTimer t = new TrapTimer();
		t.read(FULL, NOW);
		assertFalse(t.opened(0, NOW + 1_000));
		assertEquals(new Alert(Set.of(1, 2, 3), true), t.due(NOW + 2_000, false, FIVE));
	}

	@Test
	void labelsAndOldFiles() {
		assertEquals(3, TrapTimer.labelNumber("VERMIN TRAP #3"));
		assertEquals(2, TrapTimer.labelNumber("MOUSE TRAP #2"));
		assertEquals(0, TrapTimer.labelNumber("Bait: Tasty Cheese"));
		TrapTimer old = new Gson().fromJson("{\"traps\":{\"3\":{\"since\":1,\"known\":true}},\"fillMs\":9000000,\"learned\":true}", TrapTimer.class);
		old.afterLoad();
		assertEquals(TrapTimer.DEFAULT_FILL, old.fillMs);
		assertFalse(old.traps.get(3).known);
	}

	@Test
	void someoneElseEmptiedThemTeachesNothing() {
		TrapTimer t = new TrapTimer();
		t.read(FULL, NOW);
		t.left();
		t.read(EMPTY, NOW + 60 * M); // a co-op member, sometime
		t.left();
		t.read(FULL, NOW + 65 * M);
		assertEquals(TrapTimer.DEFAULT_FILL, t.fillMs);
	}

	@Test
	void survivesARestart() {
		TrapTimer t = new Gson().fromJson(new Gson().toJson(emptied()), TrapTimer.class);
		assertEquals(new Alert(Set.of(1, 2, 3), false), t.due(NOW + 40 * M, false, FIVE));
		assertEquals("#1, #2 and #3", TrapTimer.names(Set.of(3, 1, 2)));
		assertEquals("#2", TrapTimer.names(Set.of(2)));
	}
}
