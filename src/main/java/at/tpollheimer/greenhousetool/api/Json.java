package at.tpollheimer.greenhousetool.api;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Null-safe JSON helpers: the API leaves fields out on older entries. */
public final class Json {
	private Json() {
	}

	public static JsonObject obj(JsonObject o, String key) {
		if (o == null || !o.has(key)) return null;
		JsonElement e = o.get(key);
		return e.isJsonObject() ? e.getAsJsonObject() : null;
	}

	public static String str(JsonObject o, String key, String def) {
		if (o == null || !o.has(key) || !o.get(key).isJsonPrimitive()) return def;
		return o.get(key).getAsString();
	}

	public static double num(JsonObject o, String key, double def) {
		if (o == null || !o.has(key) || !o.get(key).isJsonPrimitive()) return def;
		try {
			return o.get(key).getAsDouble();
		} catch (Exception e) {
			return def;
		}
	}

	public static int integer(JsonObject o, String key, int def) {
		return (int) Math.round(num(o, key, def));
	}

	public static boolean bool(JsonObject o, String key) {
		if (o == null || !o.has(key) || !o.get(key).isJsonPrimitive()) return false;
		try {
			return o.get(key).getAsBoolean();
		} catch (Exception e) {
			return false;
		}
	}

	public static List<String> strings(JsonObject o, String key) {
		List<String> out = new ArrayList<>();
		if (o == null || !o.has(key) || !o.get(key).isJsonArray()) return out;
		for (JsonElement e : o.getAsJsonArray(key)) if (e.isJsonPrimitive()) out.add(e.getAsString());
		return out;
	}

	public static Map<String, Double> numberMap(JsonObject o) {
		Map<String, Double> out = new LinkedHashMap<>();
		if (o == null) return out;
		for (Map.Entry<String, JsonElement> e : o.entrySet()) {
			if (e.getValue().isJsonPrimitive()) {
				try {
					out.put(e.getKey(), e.getValue().getAsDouble());
				} catch (Exception ignored) {
					// skip
				}
			}
		}
		return out;
	}

	public static Map<String, Integer> intMap(JsonObject o) {
		Map<String, Integer> out = new LinkedHashMap<>();
		numberMap(o).forEach((k, v) -> out.put(k, (int) Math.round(v)));
		return out;
	}
}
