package at.tpollheimer.greenhousetool.flow;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.data.GameData;
import at.tpollheimer.greenhousetool.data.Layout;

/** Which way a plot is turned, on the layouts of "Ironman Chorus + Jellybean" (SkyShards flow SScol2UvuuHN, by apple). */
class TurnToFitTest {
	private static List<Layout> steps;

	@BeforeAll
	static void load() {
		GameData.loadBundled();
		steps = List.of(Layout.decode("M9Mp1THQsdRJ1DGvMTTUydLJ18mrSYSB1ETHJEcwdk5MSkpMAhEpiY5Q6JwIFAHjVCQxJHVQvS5w89KSnaDQBQA"),
				Layout.decode("MzTUqawxNK3RS0oEQz09vURHMASykiAAVQy_OijECgA"), Layout.decode("MzTUSdEx1bGoqdFLggA9Pb1EKNQDiaVgEUvGIoahFwsAAA"));
	}

	private record Plot(List<PlotMatch.Plant> plants, String[][] soil) {
	}

	/** A plot set up for a step, turned: {@code keep} of its plants stand, and its chorus has jumped around. */
	private static Plot plot(Layout l, int turn, double keep, boolean chloronite, Random r) {
		String[][] soil = new String[10][10];
		for (String[] col : soil) java.util.Arrays.fill(col, "minecraft:farmland");
		List<PlotMatch.Plant> plants = new ArrayList<>();
		boolean[][] taken = new boolean[10][10];
		int jumping = 0;
		for (Layout.Placement p : PlotMatch.transform(l.placements(), turn)) {
			soil[p.col()][p.row()] = "minecraft:" + GameData.ground(p.itemId());
			if (p.itemId().equals("chorus_fruit")) {
				jumping++;
				continue;
			}
			if (r.nextDouble() >= keep || (!chloronite && p.itemId().equals("chloronite"))) continue;
			taken[p.col()][p.row()] = true;
			plants.add(plant(p.itemId(), p.row(), p.col()));
		}
		while (jumping > 0) {
			int x = r.nextInt(10), z = r.nextInt(10);
			if (taken[x][z]) continue;
			taken[x][z] = true;
			soil[x][z] = "minecraft:end_stone";
			plants.add(plant("chorus_fruit", z, x));
			jumping--;
		}
		return new Plot(plants, soil);
	}

	private static PlotMatch.Plant plant(String id, int row, int col) {
		return new PlotMatch.Plant(id, row, col, 1, 5, 10, GameData.isMutation(id), false);
	}

	@Test
	void theUsersPlot() {
		// The Chorus step stands turned 90 degrees; Buffies alone fits better mirrored (the bug)
		Layout chorus = steps.get(1), buffies = steps.get(2);
		Plot p = plot(chorus, 1, 1, true, new Random(1));
		List<PlotMatch.Plant> still = p.plants().stream().filter(q -> !q.id().equals("chorus_fruit")).toList();
		assertEquals(4, PlotMatch.turnFor(buffies, still));
		assertEquals(1, PlotMatch.turnFor(steps, buffies, still, null));
		assertEquals(1, PlotMatch.turnFor(steps, buffies, p.plants(), p.soil()));
	}

	@Test
	void everyStepEveryTurn() {
		Random r = new Random(7);
		for (Layout standing : steps) for (Layout shown : steps) for (int t = 0; t < 8; t++) for (double keep : new double[] {1, 0.5, 0.25}) for (boolean chloronite : new boolean[] {true, false}) {
			Plot p = plot(standing, t, keep, chloronite, r);
			int got = PlotMatch.turnFor(steps, shown, p.plants(), p.soil());
			assertEquals(java.util.Set.copyOf(PlotMatch.transform(shown.placements(), t)), java.util.Set.copyOf(PlotMatch.transform(shown.placements(), got)),
					"turn " + t + " got " + got + ", " + keep + " standing");
		}
	}

	@Test
	void theGroundAloneIsEnoughAndNothingMeansUnturned() {
		for (int t = 0; t < 8; t++) assertEquals(t, PlotMatch.turnFor(steps, steps.get(2), List.of(), plot(steps.get(1), t, 0, false, new Random(t)).soil()), "ground only");
		String[][] bare = new String[10][10];
		for (String[] col : bare) java.util.Arrays.fill(col, "minecraft:farmland");
		assertEquals(0, PlotMatch.turnFor(steps, steps.get(2), List.of(), bare));
		assertEquals(0, PlotMatch.turnFor(steps, steps.get(2), List.of(), null));
	}
}
