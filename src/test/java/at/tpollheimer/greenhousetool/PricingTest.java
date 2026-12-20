package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;

import at.tpollheimer.greenhousetool.api.FlowEntry;
import at.tpollheimer.greenhousetool.data.GameData;

/** The in-game coins/day must match greenhouse.skyshards.com's Ironman board. */
class PricingTest {
	@BeforeAll
	static void data() {
		GameData.loadBundled();
	}

	@Test
	void basicScourrootMatchesTheSiteExactly() {
		JsonObject root = TestFiles.json("flows-sample.json");
		FlowEntry e = FlowEntry.parse(root.getAsJsonArray("entries").get(0).getAsJsonObject());
		double siteMedian = root.getAsJsonArray("entries").get(0).getAsJsonObject().getAsJsonObject("spread").get("median").getAsDouble();
		assertEquals(siteMedian, e.coinsPerDay, siteMedian * 1e-6);
		assertEquals("scourroot", e.mainTarget);
		assertEquals(1.0, e.uptime);
		assertEquals(98.8884, e.effortAvg, 1e-9);
		assertTrue(e.verified());
		assertTrue(e.coinsAtEvery(1) > e.coinsAtEvery(12), "logging in less often earns less");
		assertEquals(-1, e.coinsAtEvery(5), "frequencies the server didn't run are unknown");
		assertEquals(Map.of("scourroot", 72), e.plotTargets.get(1));
	}

	@Test
	void devourerWithinTheSitesSeedSpread() {
		Map<String, Double> produced = Map.ofEntries(
				Map.entry("brown_mushroom", 852440.4275835674), Map.entry("red_mushroom", 852440.4275835674),
				Map.entry("veilshroom", 339.75318059463893), Map.entry("ethereal_vine", 146.80723814700096),
				Map.entry("helianthus", 2.6522792258825327), Map.entry("fermento", 4.008236823671295),
				Map.entry("pumpkin", 29484.768708849697), Map.entry("devourer", 0.0848832727490619),
				Map.entry("evergreen_chip", 0.007073606062421823), Map.entry("potato", 16542.670837662645),
				Map.entry("carrot", 19315.187904948336), Map.entry("lonelily", 0.4299142607048687),
				Map.entry("dead_plant", 11.642348178342573));
		assertEquals(11379842.52, GameData.npcValue(produced), 11379842.52 * 0.001);
	}

	@Test
	void mutationsAreWorthNothingToNpcs() {
		assertEquals(0, GameData.npcPrice("chloronite"));
		assertEquals(0, GameData.npcPrice("glasscorn"));
		assertEquals(500_000, GameData.npcPrice("helianthus"));
		assertEquals(0, GameData.npcPrice("something_unknown"));
	}

	@Test
	void searchMatchesTitlesAuthorsAndCrops() {
		FlowEntry e = FlowEntry.parse(TestFiles.json("flows-sample.json").getAsJsonArray("entries").get(0).getAsJsonObject());
		for (String q : List.of("basic", "mastertinker", "scourroot", "SCOUR", "")) assertTrue(e.matches(q), q);
		assertFalse(e.matches("glasscorn"));
	}
}
