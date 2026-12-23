package at.tpollheimer.greenhousetool.data;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import at.tpollheimer.greenhousetool.GreenhouseTool;

/**
 * Crop and mutation data from greenhouse.skyshards.com (MIT, Copyright (c) 2026 Campion):
 * display names, rarities, sizes, NPC sell prices, and the palette order used by layout codes.
 * NPC prices can be overridden in config/greenhouse-tool/npc_prices.json.
 */
public final class GameData {
	public enum Rarity {
		COMMON(0xFFFFFFFF), UNCOMMON(0xFF55FF55), RARE(0xFF5555FF), EPIC(0xFFAA00AA), LEGENDARY(0xFFFFAA00), NONE(0xFFE0E0E0);

		public final int color;

		Rarity(int color) {
			this.color = color;
		}

		static Rarity of(String s) {
			if (s == null) return NONE;
			try {
				return valueOf(s.toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException e) {
				return NONE;
			}
		}
	}

	public record Item(String id, String name, boolean mutation, int size, Rarity rarity, double defaultNpc) {
	}

	private static final Map<String, Item> ITEMS = new LinkedHashMap<>();
	/** The block a crop or mutation is planted on: farmland, soul_sand, sand, end_stone, mycelium, netherrack. */
	private static final Map<String, String> GROUND = new java.util.HashMap<>();
	/** How many growth stages a mutation has (Magic Jellybean: 120); 0 = grows in one go. */
	private static final Map<String, Integer> STAGES = new java.util.HashMap<>();
	private static final List<String> PALETTE = new ArrayList<>();
	private static final Map<String, Double> NPC_OVERRIDES = new HashMap<>();
	private static final Map<String, String> NAME_ALIASES = Map.ofEntries(
			Map.entry("melon_slice", "melon"),
			Map.entry("wheat_seeds", "seeds"),
			Map.entry("dead_plants", "dead_plant"),
			Map.entry("dead_bush", "dead_plant"),
			Map.entry("cocoa_bean", "cocoa_beans"),
			Map.entry("nether_warts", "nether_wart"),
			Map.entry("rose", "wild_rose"),
			Map.entry("ethereal_vines", "ethereal_vine"),
			Map.entry("all_in_aloe_fragments", "all_in_aloe_fragment"),
			Map.entry("pumpkin_seeds", "pumpkin"),
			Map.entry("melon_seeds", "melon")
	);

	private GameData() {
	}

	public static void load() {
		loadBundled();
		loadNpcOverrides(GreenhouseTool.configDir().resolve("npc_prices.json"));
	}

	/** Just the data inside the jar (no player overrides). Used by tests. */
	public static synchronized void loadBundled() {
		if (!ITEMS.isEmpty()) return;
		try (InputStream in = GameData.class.getResourceAsStream("/greenhouse-tool/gamedata.json")) {
			if (in == null) throw new IllegalStateException("gamedata.json missing from the jar");
			JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			for (JsonElement e : root.getAsJsonArray("palette")) PALETTE.add(e.getAsString());
			for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("items").entrySet()) {
				JsonObject o = e.getValue().getAsJsonObject();
				boolean mutation = "mutation".equals(o.get("kind").getAsString());
				Rarity rarity = mutation && o.has("rarity") ? Rarity.of(o.get("rarity").getAsString()) : Rarity.NONE;
				if (o.has("ground") && !o.get("ground").isJsonNull()) GROUND.put(e.getKey(), o.get("ground").getAsString());
				if (o.has("stages") && !o.get("stages").isJsonNull()) STAGES.put(e.getKey(), o.get("stages").getAsInt());
				ITEMS.put(e.getKey(), new Item(e.getKey(), o.get("name").getAsString(), mutation, o.get("size").getAsInt(), rarity, o.get("npc").getAsDouble()));
			}
		} catch (Exception e) {
			GreenhouseTool.LOGGER.error("Failed to load game data", e);
		}
	}

	/** Writes the default NPC price table once so players can edit it, then reads it back. */
	private static void loadNpcOverrides(Path file) {
		Gson gson = new GsonBuilder().setPrettyPrinting().create();
		try {
			if (!Files.exists(file)) {
				Map<String, Double> defaults = new LinkedHashMap<>();
				for (Item item : ITEMS.values()) if (!item.mutation()) defaults.put(item.id(), item.defaultNpc());
				Files.createDirectories(file.getParent());
				Files.writeString(file, gson.toJson(defaults));
				return;
			}
			try (Reader reader = Files.newBufferedReader(file)) {
				JsonObject o = JsonParser.parseReader(reader).getAsJsonObject();
				for (Map.Entry<String, JsonElement> e : o.entrySet()) {
					try {
						NPC_OVERRIDES.put(e.getKey(), e.getValue().getAsDouble());
					} catch (Exception ignored) {
						// skip malformed entries
					}
				}
			}
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Could not read {}", file, e);
		}
	}

	public static Item item(String id) {
		return ITEMS.get(id);
	}

	public static String name(String id) {
		Item item = ITEMS.get(id);
		if (item != null) return item.name();
		// unknown ids like "evergreen_chip" -> "Evergreen Chip"
		StringBuilder sb = new StringBuilder();
		for (String part : id.split("_")) {
			if (part.isEmpty()) continue;
			if (!sb.isEmpty()) sb.append(' ');
			sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
		}
		return sb.toString();
	}

	public static boolean isMutation(String id) {
		Item item = ITEMS.get(id);
		return item != null && item.mutation();
	}

	public static Rarity rarity(String id) {
		Item item = ITEMS.get(id);
		return item == null ? Rarity.NONE : item.rarity();
	}

	public static int size(String id) {
		Item item = ITEMS.get(id);
		return item == null ? 1 : Math.max(1, item.size());
	}

	/** NPC sell price; mutation items can't be sold to NPCs and are worth 0 (same rule as the site's Ironman board). */
	public static double npcPrice(String id) {
		Double override = NPC_OVERRIDES.get(id);
		if (override != null) return override;
		Item item = ITEMS.get(id);
		if (item == null || item.mutation()) return 0;
		return item.defaultNpc();
	}

	public static boolean isPriced(String id) {
		return NPC_OVERRIDES.containsKey(id) || (ITEMS.containsKey(id) && !ITEMS.get(id).mutation());
	}

	/** Coins for a map of item id -> count at NPC prices. */
	public static double npcValue(Map<String, Double> items) {
		double total = 0;
		for (Map.Entry<String, Double> e : items.entrySet()) total += e.getValue() * npcPrice(e.getKey());
		return total;
	}

	/** Item id -> layout-code palette index, or -1. */
	public static int paletteIndex(String id) {
		return id == null ? -1 : PALETTE.indexOf(id);
	}

	/** Layout-code palette index -> item id, or null. */
	public static String paletteItem(int index) {
		return index >= 0 && index < PALETTE.size() ? PALETTE.get(index) : null;
	}

	/** In-game item name ("Melon Slice", "§aEthereal Vine") -> SkyShards item id ("melon", "ethereal_vine"). */
	public static String idFromDisplayName(String displayName) {
		String id = displayName.toLowerCase(Locale.ROOT).replaceAll("§.", "").replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
		return NAME_ALIASES.getOrDefault(id, id);
	}

	/** Words that mark an item as a crop or something made from crops ("Enchanted Hay Bale", "Mutant Nether Wart"). */
	private static final java.util.List<String> FARM_WORDS = java.util.List.of(
			"wheat", "seeds", "hay", "bread", "carrot", "potato", "pumpkin", "melon", "cocoa", "cookie", "sugar", "cactus",
			"mushroom", "wart", "sunflower", "moonflower", "rose", "cropie", "squash", "fermento", "helianthus", "vine");

	/** True for crops, mutations, rare crop drops and their enchanted/compacted forms; false for menus, blocks, tools. */
	public static boolean isFarmingItem(String id) {
		if (ITEMS.containsKey(id)) return true;
		for (String w : FARM_WORDS) if (id.contains(w)) return true;
		return false;
	}

	/** Growth stages of a mutation (0 if it has none or isn't known). */
	public static int stages(String id) {
		return STAGES.getOrDefault(id, 0);
	}

	/** The ground block id ("soul_sand"), or null if unknown. */
	public static String ground(String id) {
		return GROUND.get(id);
	}

	/** The item whose name matches, ignoring case, spaces and punctuation, and a trailing "Seeds"/"s" ("Melon Seeds" → melon, "Dead Plants" → dead_plant). */
	public static String idForName(String name) {
		String n = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
		for (String candidate : new String[] {n, n.replaceAll("seeds$", ""), n.replaceAll("s$", "")}) {
			if (candidate.isEmpty()) continue;
			for (Item item : ITEMS.values()) {
				if (item.name().toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "").equals(candidate)) return item.id();
			}
		}
		return null;
	}
}
