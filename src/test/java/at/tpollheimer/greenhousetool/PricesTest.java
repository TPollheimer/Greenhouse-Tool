package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;

import at.tpollheimer.greenhousetool.data.GameData;
import at.tpollheimer.greenhousetool.data.Prices;
import at.tpollheimer.greenhousetool.util.Fmt;

class PricesTest {
	private static final String ITEMS = """
			{"success":true,"items":[
			 {"id":"ENCHANTED_SUNFLOWER","name":"Enchanted Sunflower","npc_sell_price":640},
			 {"id":"ENCHANTED_SUGAR","name":"§aEnchanted Sugar","npc_sell_price":320},
			 {"id":"MAGIC_JELLYBEAN","name":"Magic Jellybean"},
			 {"id":"COMPACTED_MOONFLOWER","name":"Compacted Moonflower","npc_sell_price":102400}
			]}""";
	private static final String BAZAAR = """
			{"success":true,"products":{
			 "ENCHANTED_SUNFLOWER":{"quick_status":{"sellPrice":700.5,"buyPrice":810}},
			 "MAGIC_JELLYBEAN":{"quick_status":{"sellPrice":25000,"buyPrice":31000}}
			}}""";

	@BeforeAll
	static void load() {
		GameData.loadBundled();
		Prices.setForTest(Prices.parseItems(JsonParser.parseString(ITEMS).getAsJsonObject()),
				Prices.parseBazaar(JsonParser.parseString(BAZAAR).getAsJsonObject()));
	}

	@AfterEach
	void npcAgain() {
		Prices.setMode(Prices.Mode.NPC);
	}

	@Test
	void enchantedAndCompactedItemsHaveNpcPrices() {
		assertEquals(640, Prices.npc("enchanted_sunflower"));
		assertEquals(320, Prices.npc(GameData.idFromDisplayName("Enchanted Sugar")), "colour codes in Hypixel's names are ignored");
		assertEquals(102400, Prices.npc("compacted_moonflower"));
		assertEquals(0, Prices.npc("magic_jellybean"), "mutations have no NPC price");
		assertFalse(Prices.isPriced("skyblock_menu_click"));
	}

	@Test
	void bundledCropPricesStillWin() {
		assertEquals(GameData.npcPrice("wheat"), Prices.npc("wheat"));
	}

	@Test
	void bazaarModes() {
		Prices.setMode(Prices.Mode.BAZAAR_SELL);
		assertEquals(700.5, Prices.price("enchanted_sunflower"));
		assertEquals(25000, Prices.price("magic_jellybean"));
		assertEquals(320, Prices.price("enchanted_sugar"), "not on the Bazaar: NPC price");
		Prices.setMode(Prices.Mode.BAZAAR_OFFER);
		assertEquals(810, Prices.price("enchanted_sunflower"));
		Prices.setMode(Prices.Mode.BEST);
		assertEquals(700.5, Prices.price("enchanted_sunflower"));
		assertEquals(320, Prices.price("enchanted_sugar"));
	}

	@Test
	void harvestValue() {
		Map<String, Double> items = Map.of("enchanted_sunflower", 2304.0, "magic_jellybean", 110.0, "skyblock_menu_click", 3.0);
		assertEquals(2304 * 640.0, Prices.value(items));
		Prices.setMode(Prices.Mode.BAZAAR_SELL);
		assertEquals(2304 * 700.5 + 110 * 25000.0, Prices.value(items));
	}

	@Test
	void onlyCropItemsCountFromTheInventory() {
		assertTrue(GameData.isFarmingItem("enchanted_sunflower"));
		assertTrue(GameData.isFarmingItem("enchanted_hay_bale"));
		assertTrue(GameData.isFarmingItem("mutant_nether_wart"));
		assertTrue(GameData.isFarmingItem("magic_jellybean"));
		assertFalse(GameData.isFarmingItem("skyblock_menu_click"));
		assertFalse(GameData.isFarmingItem("end_stone"));
		assertFalse(GameData.isFarmingItem("soul_sand"));
	}

	@Test
	void countsShowWithoutDecimals() {
		assertEquals("2304", Fmt.count(2304.0));
		assertEquals("22", Fmt.count(22.0));
		assertEquals("1.3M", Fmt.count(1_300_000));
	}
}
