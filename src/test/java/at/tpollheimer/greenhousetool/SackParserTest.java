package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.data.GameData;
import at.tpollheimer.greenhousetool.tracker.SackParser;

class SackParserTest {
	@BeforeAll
	static void data() {
		GameData.loadBundled();
	}

	@Test
	void readsAddedItemsAndIgnoresRemovals() {
		String hover = "Added items:\n§a+1,280 §fMelon Slice §7(Agronomy Sack)\n§a+64 §fSeeds §7(Agronomy Sack)\n§a+3 §aEthereal Vine §7(Agronomy Sack)\n"
				+ "§c-12 §fSugar Cane §7(Agronomy Sack)\nThis message can be disabled in the settings.";
		Map<String, Double> added = SackParser.added(hover);
		assertEquals(Map.of("melon", 1280.0, "seeds", 64.0, "ethereal_vine", 3.0), added);
		assertEquals(1280 * 0.5 + 64 + 3 * 20_000, GameData.npcValue(added), 1e-9);
	}

	@Test
	void displayNamesMapToIds() {
		assertEquals("nether_wart", GameData.idFromDisplayName("§fNether Warts"));
		assertEquals("cocoa_beans", GameData.idFromDisplayName("Cocoa Beans"));
		assertEquals("dead_plant", GameData.idFromDisplayName("Dead Plants"));
	}
}
