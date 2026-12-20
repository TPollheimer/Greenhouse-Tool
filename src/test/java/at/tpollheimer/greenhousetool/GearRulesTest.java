package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import at.tpollheimer.greenhousetool.gear.GearRules;

class GearRulesTest {
	private static final GearRules RULES = GearRules.parse(TestFiles.json("greenhouse-tool/gear.json"));

	private static void best(String mutation, String hoe, String... turbo) {
		GearRules.Best b = RULES.bestFor(mutation);
		assertNotNull(b, mutation);
		assertEquals(hoe, b.hoe().name(), mutation);
		assertEquals(List.of(turbo), b.turbo(), mutation);
	}

	@Test
	void bestHoePerMutationMatchesTheList() {
		best("Scourroot", "Gauss Carrot Hoe", "turbo_potato");
		best("Coalroot", "Gauss Carrot Hoe", "turbo_potato", "turbo_warts");
		best("Chocoberry", "Melon Dicer", "turbo_coco", "turbo_pumpkin");
		best("Zombud", "Pumpkin Dicer", "turbo_rose");
		best("Chorus Fruit", "Turing Sugar Cane Hoe", "turbo_potato", "turbo_carrot");
		best("Glasscorn", "Cactus Knife", "turbo_potato");
		best("Cheesebite", "Fungi Cutter", "turbo_cane", "turbo_cactus");
		best("Blastberry", "Newton Nether Wart Hoe", "turbo_coco");
		best("Snoozling", "Eclipse Hoe", "turbo_cane", "turbo_cactus");
		best("Thunderling", "Wild Rose Hoe", "turbo_melon", "turbo_cactus");
		assertEquals(38, RULES.best.size());
	}

	@Test
	void mutationNamesMatchHowSkyblockerSpellsThem() {
		best("Do Not Eat Shroom", "Fungi Cutter", "turbo_potato", "turbo_carrot");
		best("All In Aloe", "Eclipse Hoe", "turbo_wheat");
		best("Plantboy Advance", "Eclipse Hoe", "turbo_wheat");
	}

	@Test
	void mutationsAddedFromTheirDrops() {
		best("Creambloom", "Cocoa Chopper");
		best("Dustgrain", "Euclid's Wheat Hoe");
		best("Veilshroom", "Fungi Cutter");
		best("Chloronite", "Fungi Cutter", "turbo_potato", "turbo_carrot", "turbo_rose");
		best("Duskbloom", "Eclipse Hoe", "turbo_wheat");
		best("Ashwreath", "Newton Nether Wart Hoe");
	}

	@Test
	void struckOutAndUnlistedMutationsHaveNoBestHoe() {
		assertNull(RULES.bestFor("Godseed"));
		assertNull(RULES.bestFor("Jerryflower"));
		assertNull(RULES.bestFor(null));
	}

	@Test
	void heldToolsAreRecognised() {
		assertEquals("Gauss Carrot Hoe", RULES.hoeFor("THEORETICAL_HOE_CARROT_3", "Bountiful Gauss Carrot Hoe").name());
		assertEquals("Gauss Carrot Hoe", RULES.hoeFor("", "Blessed Gauss Carrot Hoe").name());
		assertEquals("Melon Dicer", RULES.hoeFor("MELON_DICER_3", "Melon Dicer 3.0").name());
		assertEquals("Wild Rose Hoe", RULES.hoeFor("THEORETICAL_HOE_WILD_ROSE_2", "").name());
		assertEquals("Eclipse Hoe", RULES.hoeFor("THEORETICAL_HOE_SUNFLOWER_1", "").name());
		assertNull(RULES.hoeFor("ASPECT_OF_THE_END", "Aspect of the End"));
	}

	@Test
	void gearExpectations() {
		assertEquals("Rose Dragon", RULES.pet);
		assertEquals("rosedragon", GearRules.norm("ROSE_DRAGON"));
		assertEquals("Helianthus", RULES.armorName);
		assertEquals(4, RULES.armorPieces);
		assertEquals("Rooted", RULES.equipmentReforge);
		assertEquals(3, RULES.equipmentPieces);
		assertEquals("Zorro's Cape", RULES.cloak);
	}

	@Test
	void turboLabelsReadLikeInGame() {
		assertEquals("Turbo-Cocoa", GearRules.turboLabel("turbo_coco"));
		assertEquals("Turbo-Cacti", GearRules.turboLabel("turbo_cactus"));
		assertEquals("Turbo-Warts", GearRules.turboLabel("turbo_warts"));
	}

	@Test
	void everyListedMutationExistsInTheGameData() {
		JsonObject items = TestFiles.json("greenhouse-tool/gamedata.json").getAsJsonObject("items");
		Set<String> mutations = new HashSet<>();
		for (Map.Entry<String, JsonElement> e : items.entrySet()) {
			JsonObject o = e.getValue().getAsJsonObject();
			if ("mutation".equals(o.get("kind").getAsString())) mutations.add(GearRules.norm(o.get("name").getAsString()));
		}
		for (GearRules.Best b : RULES.best.values()) assertTrue(mutations.contains(GearRules.norm(b.mutation())), b.mutation());
	}
}
