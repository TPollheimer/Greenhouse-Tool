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
		best("Scourroot", "Gauss Carrot Shovel", "turbo_potato");
		best("Coalroot", "Gauss Carrot Shovel", "turbo_potato", "turbo_warts");
		best("Chocoberry", "Melon Dicer", "turbo_coco", "turbo_pumpkin");
		best("Zombud", "Pumpkin Dicer", "turbo_rose");
		best("Chorus Fruit", "Turing Sugar Cane Cutter", "turbo_potato", "turbo_carrot");
		best("Glasscorn", "Cactus Knife", "turbo_potato");
		best("Cheesebite", "Fungi Cutter", "turbo_cane", "turbo_cactus");
		best("Blastberry", "Newton Nether Wart Cutter", "turbo_coco");
		best("Snoozling", "Eclipse Sickle", "turbo_cane", "turbo_cactus");
		best("Thunderling", "Wild Rose Cutter", "turbo_melon", "turbo_cactus");
		assertEquals(38, RULES.best.size());
	}

	@Test
	void normalCropsHaveTheirTool() {
		best("Wheat", "Euclid's Wheat Sickle");
		best("Carrot", "Gauss Carrot Shovel");
		best("Potato", "Pythagorean Potato Shovel");
		best("Melon", "Melon Dicer");
		best("Pumpkin", "Pumpkin Dicer");
		best("Cocoa Beans", "Cocoa Chopper");
		best("Sugar Cane", "Turing Sugar Cane Cutter");
		best("Cactus", "Cactus Knife");
		best("Red Mushroom", "Fungi Cutter");
		best("Brown Mushroom", "Fungi Cutter");
		best("Nether Wart", "Newton Nether Wart Cutter");
		best("Sunflower", "Eclipse Sickle");
		best("Moonflower", "Eclipse Sickle");
		best("Wild Rose", "Wild Rose Cutter");
		assertEquals(14, RULES.crops.size());
		// Every crop a block stands for has one
		for (String block : List.of("wheat", "carrots", "potatoes", "melon", "pumpkin", "carved_pumpkin", "cocoa", "sugar_cane", "cactus", "red_mushroom", "brown_mushroom",
				"nether_wart", "sunflower", "rose_bush")) assertNotNull(RULES.bestFor(GearRules.cropOfBlock(block)), block);
		assertNull(GearRules.cropOfBlock("farmland"));
	}

	@Test
	void wrongToolOnlyIfYouHaveTheRightOne() {
		GearRules.Hoe carrot = RULES.bestFor("Coalroot").hoe(), wheat = RULES.bestFor("Wheat").hoe();
		assertEquals(carrot, RULES.shouldHold("Coalroot", wheat, Set.of(carrot, wheat)));
		assertEquals(carrot, RULES.shouldHold("Carrot", null, Set.of(carrot)), "a sword or an empty hand");
		assertNull(RULES.shouldHold("Coalroot", carrot, Set.of(carrot, wheat)));
		assertNull(RULES.shouldHold("Coalroot", wheat, Set.of(wheat)), "you don't have it");
		assertNull(RULES.shouldHold("Dead Plant", wheat, Set.of(carrot, wheat)), "no tool is better");
	}

	@Test
	void theCropNamesAreTheOnesThePlotReaderUses() {
		Set<String> names = new HashSet<>();
		for (JsonElement e : TestFiles.json("greenhouse-tool/stages.json").getAsJsonArray("crops")) names.add(e.getAsJsonObject().get("name").getAsString());
		for (GearRules.Best b : RULES.crops.values()) assertTrue(names.contains(b.mutation()), b.mutation());
	}

	@Test
	void mutationNamesMatchHowSkyblockerSpellsThem() {
		best("Do Not Eat Shroom", "Fungi Cutter", "turbo_potato", "turbo_carrot");
		best("All In Aloe", "Eclipse Sickle", "turbo_wheat");
		best("Plantboy Advance", "Eclipse Sickle", "turbo_wheat");
	}

	@Test
	void mutationsAddedFromTheirDrops() {
		best("Creambloom", "Cocoa Chopper");
		best("Dustgrain", "Euclid's Wheat Sickle");
		best("Veilshroom", "Fungi Cutter");
		best("Chloronite", "Fungi Cutter", "turbo_potato", "turbo_carrot", "turbo_rose");
		best("Duskbloom", "Eclipse Sickle", "turbo_wheat");
		best("Ashwreath", "Newton Nether Wart Cutter");
	}

	@Test
	void struckOutAndUnlistedMutationsHaveNoBestHoe() {
		assertNull(RULES.bestFor("Godseed"));
		assertNull(RULES.bestFor("Jerryflower"));
		assertNull(RULES.bestFor(null));
	}

	@Test
	void heldToolsAreRecognised() {
		assertEquals("Gauss Carrot Shovel", RULES.hoeFor("THEORETICAL_HOE_CARROT_3", "Bountiful Gauss Carrot Shovel").name());
		assertEquals("Gauss Carrot Shovel", RULES.hoeFor("", "Blessed Gauss Carrot Shovel").name());
		assertEquals("Melon Dicer", RULES.hoeFor("MELON_DICER_3", "Melon Dicer 3.0").name());
		assertEquals("Wild Rose Cutter", RULES.hoeFor("THEORETICAL_HOE_WILD_ROSE_2", "").name());
		assertEquals("Eclipse Sickle", RULES.hoeFor("THEORETICAL_HOE_SUNFLOWER_1", "").name());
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
