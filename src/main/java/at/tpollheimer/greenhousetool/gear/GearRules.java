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

	/** The best tool for a mutation (any spelling: "Do Not Eat Shroom" finds "Do-not-eat-shroom"), or null. */
	public Best bestFor(String mutation) {
		return mutation == null ? null : best.get(norm(mutation));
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
