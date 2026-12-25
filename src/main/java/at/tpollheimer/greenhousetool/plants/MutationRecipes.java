package at.tpollheimer.greenhousetool.plants;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;

/**
 * Which crops (and how many of the cells around it) each mutation needs, from SkyShards' Greenhouse data (MIT,
 * bundled as {@code mutations.json}). Used to tell which neighbours helped a new mutation spawn.
 */
public final class MutationRecipes {
	public record Need(String crop, int count) {
	}

	private static final class File {
		Map<String, List<Need>> recipes;
		Map<String, Double> weights;
	}

	private static Map<String, List<Need>> recipes = Map.of();
	private static Map<String, Double> weights = Map.of();

	private MutationRecipes() {
	}

	public static void load() {
		try (Reader r = new InputStreamReader(MutationRecipes.class.getResourceAsStream("/greenhouse-tool/mutations.json"), StandardCharsets.UTF_8)) {
			File f = new Gson().fromJson(r, File.class);
			if (f != null && f.recipes != null) recipes = new HashMap<>(f.recipes);
			if (f != null && f.weights != null) weights = new HashMap<>(f.weights);
		} catch (Exception e) {
			recipes = Map.of();
		}
	}

	/** What a mutation needs around it (empty for unknown ones and those with no recipe, like Lonelily). */
	public static List<Need> of(String mutation) {
		return recipes.getOrDefault(mutation, List.of());
	}

	/** Its spawn weight: alone on a spot, the chance in % that it spawns there at a growth tick. */
	static double weight(String mutation) {
		return weights.getOrDefault(mutation, 0.0);
	}

	/** Every recipe, by the mutation it makes. */
	static Map<String, List<Need>> all() {
		return recipes;
	}

	/** For tests. */
	static void set(Map<String, List<Need>> r) {
		recipes = r;
	}
}
