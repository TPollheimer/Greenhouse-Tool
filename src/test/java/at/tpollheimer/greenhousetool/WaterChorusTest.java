package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.plants.ChorusRisk;
import at.tpollheimer.greenhousetool.plants.StageTable;
import at.tpollheimer.greenhousetool.plants.WaterModel;

class WaterChorusTest {
	private static StageTable.Crop crop(String name, List<StageTable.Effect> effects) {
		return new StageTable.Crop(name, name, 10, true, 1, 1, true, false, 10, Set.of("minecraft:farmland"), Map.of(), List.of(), List.of(),
				true, false, false, false, effects, -1, false, List.of(), Map.of(), 0, 0);
	}

	@Test
	void waterLoss() {
		// Measured in game: a flat 20, 26 with Water Drain; Retain ignored (doesn't apply while the Garden is unloaded)
		assertEquals(20, WaterModel.Effect.NONE.loss(), 1e-9);
		assertEquals(20, new WaterModel.Effect(50, false).loss(), 1e-9);
		assertEquals(20, new WaterModel.Effect(100, false).loss(), 1e-9);
		assertEquals(26, new WaterModel.Effect(0, true).loss(), 1e-9);
		assertEquals(26, new WaterModel.Effect(100, true).loss(), 1e-9);
		assertEquals(0, WaterModel.ticksUntilLow(-5, 20, 0));
		assertEquals(5, WaterModel.ticksUntilLow(80, 20, 0)); // 80 60 40 20 0 → below 0 on the 5th
		assertEquals(40, WaterModel.after(100, 3, 20, 0), 1e-9);
		assertEquals(-100, WaterModel.after(-90, 5, 20, 0), 1e-9);
		// A Soggybud drains 2.5 more per tick while there's water above 0
		assertEquals(-32.5, WaterModel.after(10, 2, 20, 1), 1e-9);
		assertEquals(10, WaterModel.ticksUntilHalt(100, 20, 0));
		assertEquals(-1, WaterModel.ticksUntilHalt(50, 0, 0));
		// Never watered: 0 % when it spawns at stage 1, one loss per stage it grew
		assertEquals(0.0, WaterModel.neverWatered(1, 1, 20));
		assertEquals(-40.0, WaterModel.neverWatered(3, 3, 20));
		assertEquals(-80.0, WaterModel.neverWatered(2, 5, 20)); // stage 2 to 5: the worst counts
		assertEquals(-80.0, WaterModel.neverWatered(4, 9, 20)); // 6 and up can't be reached dry
		assertNull(WaterModel.neverWatered(6, 6, 20)); // so this one was watered
		assertEquals(-78.0, WaterModel.neverWatered(4, 4, 26)); // beside Water Drain
		assertNull(WaterModel.neverWatered(5, 5, 26));
		assertEquals("Water 45% · needs water in " + at.tpollheimer.greenhousetool.util.Fmt.duration(7_200_000), WaterModel.text(45, false, 7_200_000));
		assertEquals("Water ~-100% · needs water now", WaterModel.text(-100, true, 0));
		assertEquals("Water 100%", WaterModel.text(100, false, -1));
		// The dry one at stage 5 stops at the next tick
		assertEquals(1, WaterModel.ticksUntilStopped(-80, 20, 0, 5));
		// Sunflower at stage 8/15 with full water: −40 % when it's grown, so it needs nothing
		assertEquals(-1, WaterModel.ticksUntilStopped(100, 20, 0, 7));
		assertEquals(-1, WaterModel.ticksUntilStopped(100, 20, 0, 9));
		assertEquals(10, WaterModel.ticksUntilStopped(100, 20, 0, 10)); // the last stage would reach −100
		assertEquals(5, WaterModel.ticksUntilStopped(0, 20, 0, 9)); // from 0 it grows 4 more
		assertEquals(0, WaterModel.ticksUntilStopped(-100, 20, 0, 3));
		assertEquals(-1, WaterModel.ticksUntilStopped(-100, 20, 0, 0));
	}

	@Test
	void waterColours() {
		assertEquals(0x000000, WaterModel.colour(-100));
		assertEquals(0x0B6B1E, WaterModel.colour(100));
		assertEquals(0xFFE030, WaterModel.colour(0));
		int nearDry = WaterModel.colour(-90), slightlyDry = WaterModel.colour(-10);
		assertTrue(((nearDry >> 8) & 0xFF) < ((slightlyDry >> 8) & 0xFF), "redder close to −100");
	}

	@Test
	void retainReachesTheNeighbour() {
		StageTable.Effect retain = new StageTable.Effect("WaterRetain", "Water", 50);
		List<WaterModel.Cell> cells = List.of(new WaterModel.Cell(0, 0, crop("Giver", List.of(retain)), false, false),
				new WaterModel.Cell(1, 0, crop("Taker", List.of()), false, false), new WaterModel.Cell(5, 5, crop("Far", List.of()), false, false));
		WaterModel.Effect[] e = WaterModel.waterEffects(cells);
		assertEquals(0, e[0].retain());
		assertEquals(50, e[1].retain());
		assertEquals(0, e[2].retain());
	}

	@Test
	void immunityBlocksDrain() {
		StageTable.Effect drain = new StageTable.Effect("WaterDrain", "Water", -30), immunity = new StageTable.Effect("Immunity", "Immunity", 0);
		List<WaterModel.Cell> cells = List.of(new WaterModel.Cell(0, 0, crop("Mushroom", List.of(drain)), false, false),
				new WaterModel.Cell(1, 0, crop("Taker", List.of()), false, false), new WaterModel.Cell(4, 0, crop("Mushroom", List.of(drain)), false, false),
				new WaterModel.Cell(5, 0, crop("Taker", List.of()), false, false), new WaterModel.Cell(6, 0, crop("Cocoa", List.of(immunity)), false, false));
		WaterModel.Effect[] e = WaterModel.waterEffects(cells);
		assertEquals(26, e[1].loss(), 1e-9);
		assertEquals(20, e[3].loss(), 1e-9);
	}

	@Test
	void chorusNextTick() {
		assertEquals(0, ChorusRisk.nextTick(3, 3, 10, 10), 1e-12);
		assertEquals(0.5, ChorusRisk.nextTick(2, 3, 10, 5), 1e-12);
		assertEquals(1 - 5.0 / 10 * 4 / 9, ChorusRisk.nextTick(1, 3, 10, 5), 1e-12);
		assertEquals(1, ChorusRisk.nextTick(0, 1, 10, 10), 1e-12);
	}

	@Test
	void breakOrderGetsUnderTheTolerance() {
		ChorusRisk.Tile[][] tiles = new ChorusRisk.Tile[10][10];
		int[][] stages = new int[10][10];
		for (ChorusRisk.Tile[] col : tiles) java.util.Arrays.fill(col, ChorusRisk.Tile.PLANT);
		tiles[0][0] = ChorusRisk.Tile.YOUNG;
		stages[0][0] = 5;
		tiles[0][1] = ChorusRisk.Tile.YOUNG;
		stages[0][1] = 2;
		tiles[0][2] = ChorusRisk.Tile.YOUNG;
		stages[0][2] = 8;
		tiles[9][9] = ChorusRisk.Tile.EMPTY;
		assertEquals(1, ChorusRisk.nextTick(tiles), 1e-12);
		var order = ChorusRisk.breakOrder(tiles, stages, 0.002);
		// Two chorus too many for one free tile: break one young (frees its tile and stops it jumping): done
		assertEquals(1, order.size());
		assertEquals(2, order.get(0).stage()); // the youngest
		assertEquals(0, order.get(0).chanceAfter(), 1e-12);
	}
}
