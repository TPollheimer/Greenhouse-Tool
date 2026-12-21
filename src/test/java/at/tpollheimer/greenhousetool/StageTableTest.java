package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;

import at.tpollheimer.greenhousetool.plants.StageTable;

class StageTableTest {
	private static void loadBundled() {
		var in = StageTableTest.class.getResourceAsStream("/greenhouse-tool/stages.json");
		StageTable.parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
	}

	@Test
	void bundledTableHasEveryMutation() {
		loadBundled();
		assertTrue(StageTable.crops().size() >= 60);
		StageTable.Crop jelly = StageTable.crops().stream().filter(c -> c.name().equals("Magic Jellybean")).findFirst().orElseThrow();
		assertEquals(120, jelly.maxStage());
		assertTrue(jelly.mutation());
		assertFalse(jelly.growing().isEmpty());
		// Every stage from 0 or 1 up to 120 is covered by some look
		for (int stage = 1; stage <= 120; stage++) {
			int s = stage;
			assertTrue(jelly.growing().stream().anyMatch(g -> g.from() <= s && s <= g.to()), "stage " + stage);
		}
		assertTrue(StageTable.forSoil("minecraft:sand").contains(jelly));
	}

	@Test
	void plantsTurnWithThePlot() {
		assertArrayEquals(new double[] {1, 2, 3}, StageTable.turned(1, 2, 3, 0), 1e-9);
		assertArrayEquals(new double[] {-3, 2, 1}, StageTable.turned(1, 2, 3, 1), 1e-9);
		assertArrayEquals(new double[] {-1, 2, -3}, StageTable.turned(1, 2, 3, 2), 1e-9);
		assertArrayEquals(new double[] {3, 2, -1}, StageTable.turned(1, 2, 3, 3), 1e-9);
		assertEquals(3, StageTable.quarterTurnsAt(1, 0));
	}
}
