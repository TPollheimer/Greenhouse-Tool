package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;

import at.tpollheimer.greenhousetool.plants.CellLook;

/** The look keys and the Jellybean shape reader, against looks and stages recorded in game (Greenhouse Companion). */
class CellLookTest {
	record Case(String plant, List<CellLook.Stand> stands, List<String> blocks, String key, int stage) {
	}

	record Cases(List<Case> keys, List<Case> jellybean) {
	}

	private static Cases cases() throws Exception {
		try (var r = new InputStreamReader(CellLookTest.class.getResourceAsStream("/look-cases.json"), StandardCharsets.UTF_8)) {
			return new Gson().fromJson(r, Cases.class);
		}
	}

	@Test
	void keysMatchTheRecordedOnes() throws Exception {
		Cases c = cases();
		assertTrue(c.keys().size() >= 40);
		for (Case k : c.keys()) assertEquals(k.key(), CellLook.key(k.stands(), k.blocks()), k.plant());
	}

	@Test
	void recordedKeysAreInTheTable() throws Exception {
		CellLook.load();
		int found = 0;
		for (Case k : cases().keys()) if (CellLook.read(k.plant(), k.key()) != null) found++;
		assertTrue(found > 30, "found " + found);
	}

	@Test
	void jellybeanShapeContainsEveryRecordedStage() throws Exception {
		List<String> wrong = new ArrayList<>();
		int checked = 0;
		for (Case j : cases().jellybean()) {
			CellLook.Range r = CellLook.jellybean(j.blocks(), j.stands());
			if (r == null) continue;
			checked++;
			if (j.stage() < r.lo() || j.stage() > r.hi()) wrong.add(j.stage() + " read as " + r.lo() + "-" + r.hi());
		}
		assertTrue(checked > 30, "checked " + checked);
		assertTrue(wrong.isEmpty(), wrong.toString());
	}

	@Test
	void jellybeanBasics() {
		List<String> ten = new ArrayList<>();
		for (int i = 0; i < 10; i++) ten.add("minecraft:sugar_cane[age=0]");
		assertEquals(new CellLook.Range(120, 120), CellLook.jellybean(ten, List.of()));
		List<String> four = new ArrayList<>(List.of("minecraft:sugar_cane[age=0]", "minecraft:sugar_cane[age=0]", "minecraft:sugar_cane[age=0]",
				"minecraft:sugar_cane[age=0]", "minecraft:melon_stem[age=3]"));
		assertEquals(new CellLook.Range(48, 50), CellLook.jellybean(four, List.of()));
		assertNull(CellLook.jellybean(List.of("minecraft:wheat[age=3]"), List.of()));
	}

	@Test
	void aloeHologram() {
		CellLook.Stand text = new CellLook.Stand(1.5, "", null, false, true, false, "Stage 13", false);
		assertEquals(13, CellLook.hologramStage(List.of(text)));
		assertNotNull(text);
	}
}
