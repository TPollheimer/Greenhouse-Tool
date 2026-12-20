package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.data.GameData;
import at.tpollheimer.greenhousetool.data.GroundGrid;
import at.tpollheimer.greenhousetool.data.Layout;

class GroundGridTest {
	private static final String CHLORONITE = "K9Yp0ynSMUzRSdEx1zHTMa2p1MmrSXdKS0lOzQBSiTDglOiY5AjG6YmJSYlgjBAjXZ0eAA";

	@BeforeAll
	static void data() {
		GameData.loadBundled();
	}

	@Test
	void groundBlocksFromTheGameData() {
		assertEquals("soul_sand", GameData.ground("cindershade"));
		assertEquals("soul_sand", GameData.ground("nether_wart"));
		assertEquals("sand", GameData.ground("cactus"));
		assertEquals("mycelium", GameData.ground("red_mushroom"));
		assertEquals("farmland", GameData.ground("wheat"));
	}

	@Test
	void everyPlacedCellGetsItsGround() {
		Layout l = Layout.decode(CHLORONITE);
		GroundGrid g = GroundGrid.of(l);
		for (int row = 0; row < Layout.SIZE; row++) {
			for (int col = 0; col < Layout.SIZE; col++) {
				Layout.Placement p = l.at(row, col);
				// Skyblocker's orientation: columns along x, rows along z
				assertEquals(p == null ? null : GameData.ground(p.itemId()), g.ground[col][row]);
				assertEquals(p == null ? -1 : p.target() ? 0 : 1, g.kind[col][row]);
			}
		}
	}

	@Test
	void fourTurnsAndTwoMirrorsGiveTheSameGrid() {
		GroundGrid g = GroundGrid.of(Layout.decode(CHLORONITE));
		GroundGrid four = g.rotateRight().rotateRight().rotateRight().rotateRight();
		GroundGrid twice = g.mirror().mirror();
		for (int x = 0; x < GroundGrid.SIZE; x++) {
			assertArrayEquals(g.ground[x], four.ground[x]);
			assertArrayEquals(g.ground[x], twice.ground[x]);
		}
	}

	@Test
	void rotateRightMatchesSkyblocker() {
		// Skyblocker: newTarget[9 - z][x] = targetGreenhouse[x][z]
		GroundGrid g = GroundGrid.of(Layout.decode(CHLORONITE));
		GroundGrid r = g.rotateRight();
		for (int x = 0; x < 10; x++) for (int z = 0; z < 10; z++) assertEquals(g.kind[x][z], r.kind[9 - z][x]);
	}

	@Test
	void findsTheOrientationSkyblockerShows() {
		GroundGrid g = GroundGrid.of(Layout.decode(CHLORONITE));
		GroundGrid shown = g.transformed(3, true);
		int[][] target = new int[10][10];
		for (int x = 0; x < 10; x++) for (int z = 0; z < 10; z++) target[x][z] = shown.kind[x][z] == 1 ? 7 : shown.kind[x][z];
		// We think it's unrotated, but the player turned it with Skyblocker's own command
		GroundGrid found = g.matching(target, 0, false);
		assertNotNull(found);
		for (int x = 0; x < 10; x++) for (int z = 0; z < 10; z++) assertEquals(shown.kind[x][z], found.kind[x][z]);
	}

	@Test
	void aDifferentPasteMatchesNothing() {
		GroundGrid g = GroundGrid.of(Layout.decode(CHLORONITE));
		int[][] empty = new int[10][10];
		for (int[] col : empty) java.util.Arrays.fill(col, -1);
		assertNull(g.matching(empty, 0, false));
	}

	@Test
	void skyblockerCropNamesFindOurItems() {
		assertEquals("melon", GameData.idForName("Melon Seeds"));
		assertEquals("wheat", GameData.idForName("Wheat Seeds"));
		assertEquals("cocoa_beans", GameData.idForName("Cocoa Beans"));
		assertEquals("dead_plant", GameData.idForName("Dead Plants"));
		assertEquals("do_not_eat_shroom", GameData.idForName("Do Not Eat Shroom"));
	}
}
