package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.tracker.HarvestFamilies;

/** A harvest only counts items of the crops broken (plus rare drops). */
class HarvestFamiliesTest {
	@Test
	void onlyTheBrokenCropsCount() {
		HarvestFamilies.load();
		Set<String> words = new HashSet<>(HarvestFamilies.of("Magic Jellybean"));
		assertTrue(HarvestFamilies.allowed("magic_jellybean", words));
		assertTrue(HarvestFamilies.allowed("enchanted_sugar", words)); // a Jellybean drops sugar cane
		assertTrue(HarvestFamilies.allowed("cropie", words)); // rare drop of any crop
		assertFalse(HarvestFamilies.allowed("enchanted_wheat", words)); // farmed elsewhere
		assertFalse(HarvestFamilies.allowed("enchanted_nether_wart", words));
		Set<String> wheat = new HashSet<>(HarvestFamilies.of("Wheat"));
		assertTrue(HarvestFamilies.allowed("enchanted_hay_bale", wheat));
		assertNotNull(HarvestFamilies.of("Chorus Fruit"));
	}
}
