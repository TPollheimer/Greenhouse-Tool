package at.tpollheimer.greenhousetool.gear;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * What the gear check expects: pet, armor, equipment, and the best hoe (with which Turbo enchants) per mutation.
 * Loaded from {@code gear.json}; no game classes, so it can be unit tested.
 */
public final class GearRules {
	/** A farming tool. Held items match it by Skyblock ID prefix or, failing that, by a part of the name. */
	public record Hoe(String name, String idPrefix, String match) {
		public boolean matches(String itemId, String displayName) {
			if (itemId != null && !itemId.isEmpty() && !idPrefix.isEmpty() && itemId.startsWith(idPrefix)) return true;
			return displayName != null && !match.isEmpty() && displayName.contains(match);
		}
	}

	/** The best tool for one mutation: the hoe and the Turbo enchants (enchant IDs such as turbo_potato) it needs. */
	public record Best(String mutation, Hoe hoe, List<String> turbo) {
	}

	public String pet = "Rose Dragon";
	public String armorName = "Helianthus";
	public int armorPieces = 4;
	public String equipmentReforge = "Rooted";
	public int equipmentPieces = 3;
	public String cloak = "Zorro's Cape";
	public final List<Hoe> hoes = new ArrayList<>();
	/** Keyed by {@link #norm(String)} of the mutation name. */
	public final Map<String, Best> best = new LinkedHashMap<>();
	/** The normal crops, keyed the same way: the tool made for it. */
	public final Map<String, Best> crops = new LinkedHashMap<>();

	public static GearRules parse(JsonObject o) {
		GearRules r = new GearRules();
		if (o.has("pet")) r.pet = o.get("pet").getAsString();
		if (o.has("armor")) {
			JsonObject a = o.getAsJsonObject("armor");
			if (a.has("name")) r.armorName = a.get("name").getAsString();
			if (a.has("pieces")) r.armorPieces = a.get("pieces").getAsInt();
		}
		if (o.has("equipment")) {
			JsonObject e = o.getAsJsonObject("equipment");
			if (e.has("reforge")) r.equipmentReforge = e.get("reforge").getAsString();
			if (e.has("pieces")) r.equipmentPieces = e.get("pieces").getAsInt();
			if (e.has("cloak")) r.cloak = e.get("cloak").getAsString();
		}
		if (o.has("hoes")) {
			for (JsonElement el : o.getAsJsonArray("hoes")) {
				JsonObject h = el.getAsJsonObject();
				Hoe hoe = new Hoe(h.get("name").getAsString(), h.has("id") ? h.get("id").getAsString() : "", h.has("match") ? h.get("match").getAsString() : "");
				r.hoes.add(hoe);
				if (h.has("crops")) for (JsonElement c : h.getAsJsonArray("crops")) r.crops.put(norm(c.getAsString()), new Best(c.getAsString(), hoe, List.of()));
				if (!h.has("best_for")) continue;
				for (Map.Entry<String, JsonElement> m : h.getAsJsonObject("best_for").entrySet()) {
					List<String> turbo = new ArrayList<>();
					JsonArray arr = m.getValue().getAsJsonArray();
					for (JsonElement t : arr) turbo.add(t.getAsString().toLowerCase(Locale.ROOT));
					r.best.put(norm(m.getKey()), new Best(m.getKey(), hoe, List.copyOf(turbo)));
				}
			}
		}
		return r;
	}

	/** The tool the held item is, or null if it isn't one of the listed farming tools. */
	public Hoe hoeFor(String itemId, String displayName) {
		for (Hoe h : hoes) if (h.matches(itemId, displayName)) return h;
		return null;
	}

	/** The best tool for a mutation or crop (any spelling: "Do Not Eat Shroom" finds "Do-not-eat-shroom"), or null. */
	public Best bestFor(String plant) {
		if (plant == null) return null;
		Best b = best.get(norm(plant));
		return b != null ? b : crops.get(norm(plant));
	}

	/**
	 * The tool you should be holding for this plant, or null if yours is fine: you hold another one (or none) and the
	 * right one is with you. Without it, nobody is kept from harvesting.
	 */
	public Hoe shouldHold(String plant, Hoe held, java.util.Collection<Hoe> withYou) {
		Best b = bestFor(plant);
		return b == null || b.hoe().equals(held) || !withYou.contains(b.hoe()) ? null : b.hoe();
	}

	/** Your own gear.json from before 1.22.1 has no normal crops: take them from the built-in rules, with your tools. */
	void addMissingCrops(GearRules bundled) {
		if (!crops.isEmpty()) return;
		for (Best b : bundled.crops.values()) {
			Hoe mine = b.hoe();
			for (Hoe h : hoes) if (!h.idPrefix().isEmpty() && h.idPrefix().equals(mine.idPrefix())) mine = h;
			crops.put(norm(b.mutation()), new Best(b.mutation(), mine, b.turbo()));
		}
	}

	/** The normal crop a block belongs to ("carrots" is Carrot), or null. For crops outside a greenhouse. */
	public static String cropOfBlock(String id) {
		return switch (id) {
			case "wheat" -> "Wheat";
			case "carrots" -> "Carrot";
			case "potatoes" -> "Potato";
			case "melon" -> "Melon";
			case "pumpkin", "carved_pumpkin" -> "Pumpkin";
			case "cocoa" -> "Cocoa Beans";
			case "sugar_cane" -> "Sugar Cane";
			case "cactus" -> "Cactus";
			case "red_mushroom" -> "Red Mushroom";
			case "brown_mushroom" -> "Brown Mushroom";
			case "nether_wart" -> "Nether Wart";
			case "sunflower" -> "Sunflower";
			case "rose_bush" -> "Wild Rose";
			default -> null;
		};
	}

	public static String norm(String s) {
		return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
	}

	/** "turbo_coco" → "Turbo-Cocoa", the way the enchant is shown in game. */
	public static String turboLabel(String enchant) {
		String crop = enchant.startsWith("turbo_") ? enchant.substring(6) : enchant;
		crop = switch (crop) {
			case "coco" -> "cocoa";
			case "cactus" -> "cacti";
			default -> crop;
		};
		return "Turbo-" + (crop.isEmpty() ? "" : Character.toUpperCase(crop.charAt(0)) + crop.substring(1));
	}
}
