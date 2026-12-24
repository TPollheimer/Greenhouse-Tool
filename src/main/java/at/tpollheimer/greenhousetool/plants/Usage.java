package at.tpollheimer.greenhousetool.plants;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;

/**
 * What each plant on a plot is there for: to be harvested, or to help grow other mutations. In this order:
 * <ol>
 * <li>Normal crops are always there to be harvested.</li>
 * <li>The tracked flow's layout: a plant it has you place is an ingredient, one on its target spot is the harvest.</li>
 * <li>A mutation you placed is an ingredient.</li>
 * <li>Otherwise the recipes: it's an ingredient if a mutation that needs it stands, or could spawn, right next to it
 * with everything else it needs around it too. Else it's the harvest.</li>
 * </ol>
 * Pure: no game classes.
 */
public final class Usage {
	/** What the tracked flow's layout has at a plant's place (NONE: no layout, or nothing about this plant). */
	public enum InLayout {
		NONE, INGREDIENT, TARGET
	}

	public record Plant(String crop, int x, int z, int w, int h, boolean mutation, Origins.Origin origin, InLayout layout) {
		boolean covers(int cx, int cz) {
			return cx >= x && cx < x + w && cz >= z && cz < z + h;
		}
	}

	/** A mutation that could spawn: its recipe, footprint and the soils it grows on (empty: any). */
	public record Kind(String name, int size, Set<String> soils, List<MutationRecipes.Need> needs) {
	}

	/** {@code ingredient}: once fully grown, keep it standing; {@code grows}: the mutations it helps here. */
	public record Use(boolean ingredient, List<String> grows) {
	}

	/** Crops that don't grow into anything to harvest. */
	private static final Set<String> NOT_HARVESTED = Set.of("Fire", "Fermento", "DevourerRoots", "Cropie", "Squash", "Helianthus");
	private static final String DEAD = "Dead Plant";

	private Usage() {
	}

	/** Never something to harvest, whatever its stage (Dead Plants, Fire …). */
	public static boolean notHarvested(String crop) {
		return DEAD.equals(crop) || NOT_HARVESTED.contains(crop);
	}

	/** One {@link Use} per plant, in the same order. {@code soil[x][z]}: the block under a cell, or null if unknown. */
	public static List<Use> of(List<Plant> plants, List<Kind> kinds, String[][] soil) {
		int[][] at = new int[10][10];
		for (int[] col : at) java.util.Arrays.fill(col, -1);
		for (int i = 0; i < plants.size(); i++) {
			Plant p = plants.get(i);
			for (int x = p.x(); x < Math.min(10, p.x() + p.w()); x++) for (int z = p.z(); z < Math.min(10, p.z() + p.h()); z++) at[x][z] = i;
		}
		List<Set<String>> grows = new ArrayList<>();
		for (int i = 0; i < plants.size(); i++) grows.add(new TreeSet<>());
		Set<String> neededHere = new HashSet<>();
		for (Kind k : kinds) {
			if (k.needs().isEmpty()) continue;
			for (Plant p : plants) {
				if (!p.crop().equals(k.name()) || p.origin() == Origins.Origin.PLACED) continue;
				for (MutationRecipes.Need n : k.needs()) neededHere.add(n.crop());
				break;
			}
			for (int x = 0; x + k.size() <= 10; x++) for (int z = 0; z + k.size() <= 10; z++) if (canStand(k, x, z, plants, at, soil)) spot(k, x, z, plants, at, grows);
		}
		List<Use> out = new ArrayList<>();
		for (int i = 0; i < plants.size(); i++) {
			Plant p = plants.get(i);
			boolean ingredient;
			if (notHarvested(p.crop())) ingredient = !DEAD.equals(p.crop()) || !grows.get(i).isEmpty();
			else if (!p.mutation()) ingredient = false;
			else if (p.layout() != InLayout.NONE) ingredient = p.layout() == InLayout.INGREDIENT;
			else if (p.origin() == Origins.Origin.PLACED) ingredient = true;
			// Not seen growing: also when what it's needed for is on the plot, but not right beside it just now
			else ingredient = !grows.get(i).isEmpty() || (p.origin() == Origins.Origin.UNKNOWN && neededHere.contains(p.crop()));
			out.add(new Use(ingredient, List.copyOf(grows.get(i))));
		}
		return out;
	}

	/** The spot is empty and has the right soil, or that mutation stands on exactly it (and wasn't placed). */
	private static boolean canStand(Kind k, int x0, int z0, List<Plant> plants, int[][] at, String[][] soil) {
		int first = at[x0][z0];
		if (first >= 0) {
			Plant p = plants.get(first);
			return p.crop().equals(k.name()) && p.origin() != Origins.Origin.PLACED && p.x() == x0 && p.z() == z0;
		}
		for (int x = x0; x < x0 + k.size(); x++) {
			for (int z = z0; z < z0 + k.size(); z++) {
				if (at[x][z] >= 0) return false;
				if (soil != null && soil[x][z] != null && !k.soils().isEmpty() && !k.soils().contains(soil[x][z])) return false;
			}
		}
		return true;
	}

	/** If everything the mutation needs is around this spot, those plants help grow it. */
	private static void spot(Kind k, int x0, int z0, List<Plant> plants, int[][] at, List<Set<String>> grows) {
		int[] cells = new int[k.needs().size()];
		Set<Integer> helpers = new HashSet<>();
		for (int x = x0 - 1; x <= x0 + k.size(); x++) {
			for (int z = z0 - 1; z <= z0 + k.size(); z++) {
				if (x < 0 || z < 0 || x > 9 || z > 9 || at[x][z] < 0) continue;
				if (x >= x0 && x < x0 + k.size() && z >= z0 && z < z0 + k.size()) continue;
				String crop = plants.get(at[x][z]).crop();
				for (int n = 0; n < cells.length; n++) {
					if (!k.needs().get(n).crop().equals(crop)) continue;
					cells[n]++;
					helpers.add(at[x][z]);
				}
			}
		}
		for (int n = 0; n < cells.length; n++) if (cells[n] < k.needs().get(n).count()) return;
		for (int i : helpers) grows.get(i).add(k.name());
	}

	/** Every mutation with a recipe, with its footprint and soils from the stage table. */
	static List<Kind> kinds(Map<String, List<MutationRecipes.Need>> recipes, Function<String, StageTable.Crop> table) {
		List<Kind> out = new ArrayList<>();
		for (var e : recipes.entrySet()) {
			StageTable.Crop c = table.apply(e.getKey());
			if (c != null && !e.getValue().isEmpty()) out.add(new Kind(e.getKey(), Math.max(1, c.w()), c.soils(), e.getValue()));
		}
		return out;
	}
}
