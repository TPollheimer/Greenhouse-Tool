package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.plants.MutationCredit;
import at.tpollheimer.greenhousetool.plants.MutationCredit.Plant;
import at.tpollheimer.greenhousetool.plants.MutationRecipes.Need;

/** Which neighbours a spawn credits, and when the minimum is met (rules from SkyShards' simulator). */
class MutationCreditTest {
	private static Plant p(String key, int x, int z, String crop) {
		return new Plant(key, x, z, 1, crop, false);
	}

	@Test
	void creditsRequiredNeighboursInRingOrderUpToCount() {
		Plant spawned = p("s", 5, 5, "Chloronite");
		List<Plant> others = List.of(p("a", 4, 4, "Coalroot"), p("b", 5, 4, "Coalroot"), p("c", 6, 4, "Coalroot"), p("d", 4, 5, "Thornshade"),
				p("e", 6, 5, "Thornshade"), p("f", 4, 6, "Thornshade"), p("far", 8, 8, "Coalroot"), p("w", 6, 6, "Wheat"));
		// Needs 2 Coalroot cells and 2 Thornshade cells: the first two of each in ring order; not the far one, not wheat
		List<String> got = MutationCredit.credited(spawned, List.of(new Need("Coalroot", 2), new Need("Thornshade", 2)), others);
		assertEquals(List.of("a", "b", "d", "e"), got);
	}

	@Test
	void bigNeighbourCoversSeveralCellsButCountsOnce() {
		Plant spawned = p("s", 5, 5, "Something");
		Plant big = new Plant("big", 2, 4, 3, "Snoozling", false); // covers (4,4),(4,5),(4,6) of the ring
		List<String> got = MutationCredit.credited(spawned, List.of(new Need("Snoozling", 3)), List.of(big, p("x", 6, 6, "Snoozling")));
		assertEquals(List.of("big"), got);
	}

	@Test
	void dryAndNoRecipeGetNothing() {
		Plant spawned = p("s", 5, 5, "Lonelily");
		assertTrue(MutationCredit.credited(spawned, List.of(), List.of(p("a", 4, 4, "Wheat"))).isEmpty());
		Plant dry = new Plant("dry", 4, 4, 1, "Wheat", true);
		assertEquals(List.of("ok"), MutationCredit.credited(spawned, List.of(new Need("Wheat", 1)), List.of(dry, p("ok", 6, 6, "Wheat"))));
	}

	@Test
	void minimumAndExtension() {
		assertTrue(MutationCredit.minimumMet(false, 0, false, 0)); // unknown: no minimum
		assertFalse(MutationCredit.minimumMet(true, 3, false, 0));
		assertTrue(MutationCredit.minimumMet(true, 0, false, 0));
		assertTrue(MutationCredit.minimumMet(true, 3, true, -1)); // pooled: the shared count decides
		assertFalse(MutationCredit.minimumMet(true, -2, true, 4));
		long day = 24 * 3_600_000L, t = 1_000_000_000L;
		assertEquals(t + 5000, MutationCredit.extended(t + 5000, t));
		assertEquals(t - 1000 + day, MutationCredit.extended(t - 1000, t));
		assertEquals(t - day - 1000 + 2 * day, MutationCredit.extended(t - day - 1000, t));
	}
}
