package at.tpollheimer.greenhousetool.tracker;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.Gson;

/**
 * Which items a harvested crop can give, as words in our item ids ("wheat", "hay" for Wheat; "magic_jellybean",
 * "sunflower", "moonflower", "sugar" for Magic Jellybean), plus rare drops any crop can give ("cropie", "squash" …).
 * A harvest only counts items of the crops you broke, so crops from farming elsewhere that turn up in the same
 * {@code [Sacks]} message don't count as greenhouse profit. From GreenEssentials (LGPL-2.1, DefinetlyNotRay): its crop
 * families, mutation list and mutation drops. Pure.
 */
public final class HarvestFamilies {
	private static final class File {
		Map<String, List<String>> crops;
		List<String> always;
	}

	private static Map<String, List<String>> crops = Map.of();
	private static List<String> always = List.of();

	private HarvestFamilies() {
	}

	public static void load() {
		try (Reader r = new InputStreamReader(HarvestFamilies.class.getResourceAsStream("/greenhouse-tool/harvest-families.json"), StandardCharsets.UTF_8)) {
			File f = new Gson().fromJson(r, File.class);
			if (f != null && f.crops != null) crops = new HashMap<>(f.crops);
			if (f != null && f.always != null) always = List.copyOf(f.always);
		} catch (Exception e) {
			crops = Map.of();
		}
	}

	/** The words for a crop, or null if it isn't known (then everything counts, as before). */
	public static List<String> of(String crop) {
		return crops.get(crop);
	}

	/** Whether an item (our id, "enchanted_hay_bale") belongs to one of the words, or is a rare drop of any crop. */
	public static boolean allowed(String id, Set<String> words) {
		for (String a : always) if (id.contains(a)) return true;
		for (String w : words) if (id.contains(w)) return true;
		return false;
	}
}
