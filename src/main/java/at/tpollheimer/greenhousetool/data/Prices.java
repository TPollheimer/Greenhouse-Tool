package at.tpollheimer.greenhousetool.data;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * What a harvested item is worth. NPC prices for every SkyBlock item (enchanted and compacted ones too) come from
 * Hypixel's public item list; Bazaar prices from Hypixel's public Bazaar endpoint. Neither needs an API key.
 * <p>
 * Items are keyed like the tracker keys them: the display name in snake case ("Enchanted Sunflower" →
 * "enchanted_sunflower", see {@link GameData#idFromDisplayName}).
 */
public final class Prices {
	public enum Mode {
		NPC("NPC sell price"),
		BAZAAR_SELL("Bazaar instant-sell"),
		BAZAAR_OFFER("Bazaar sell offer"),
		BEST("Best of NPC and Bazaar");

		public final String label;

		Mode(String label) {
			this.label = label;
		}

		public boolean usesBazaar() {
			return this != NPC;
		}

		public Mode next() {
			return values()[(ordinal() + 1) % values().length];
		}

		public static Mode of(String s) {
			try {
				return valueOf(s);
			} catch (RuntimeException e) {
				return NPC;
			}
		}
	}

	/** One SkyBlock item from Hypixel's list. */
	public record HyItem(String id, String name, double npc) {
	}

	private static final URI ITEMS_URL = URI.create("https://api.hypixel.net/v2/resources/skyblock/items");
	private static final URI BAZAAR_URL = URI.create("https://api.hypixel.net/v2/skyblock/bazaar");
	private static final long ITEMS_MAX_AGE = 24 * 3600_000L, BAZAAR_MAX_AGE = 10 * 60_000L;
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build();

	private static volatile Mode mode = Mode.NPC;
	private static volatile Map<String, HyItem> items = Map.of();
	/** Hypixel ID → {instant-sell price, sell-offer price}. */
	private static volatile Map<String, double[]> bazaar = Map.of();
	private static volatile long bazaarAt;
	private static volatile boolean itemsLoading, bazaarLoading;
	private static Path cacheFile;

	private Prices() {
	}

	public static Mode mode() {
		return mode;
	}

	public static void setMode(Mode m) {
		mode = m;
		if (m.usesBazaar()) refreshBazaarIfStale();
	}

	/** Reads the cached item list (if any) and refreshes it in the background when it's older than a day. */
	public static void load(Path configDir) {
		cacheFile = configDir.resolve("hypixel_items.json");
		long fetched = 0;
		try {
			if (Files.exists(cacheFile)) {
				JsonObject o = JsonParser.parseString(Files.readString(cacheFile, StandardCharsets.UTF_8)).getAsJsonObject();
				items = parseItems(o);
				fetched = o.has("fetched") ? o.get("fetched").getAsLong() : 0;
			}
		} catch (Exception e) {
			log("Couldn't read " + cacheFile + ": " + e);
		}
		if (System.currentTimeMillis() - fetched > ITEMS_MAX_AGE || items.isEmpty()) refreshItems();
		if (mode.usesBazaar()) refreshBazaarIfStale();
	}

	public static void refreshItems() {
		if (itemsLoading) return;
		itemsLoading = true;
		HTTP.sendAsync(HttpRequest.newBuilder(ITEMS_URL).timeout(Duration.ofSeconds(30)).GET().build(), HttpResponse.BodyHandlers.ofString())
				.whenComplete((res, err) -> {
					itemsLoading = false;
					if (err != null || res.statusCode() != 200) {
						log("Couldn't load Hypixel's item list: " + (err != null ? err : "HTTP " + res.statusCode()));
						return;
					}
					try {
						JsonObject o = JsonParser.parseString(res.body()).getAsJsonObject();
						Map<String, HyItem> parsed = parseItems(o);
						if (parsed.isEmpty()) return;
						items = parsed;
						saveCache(parsed);
					} catch (Exception e) {
						log("Bad item list from Hypixel: " + e);
					}
				});
	}

	public static void refreshBazaarIfStale() {
		if (bazaarLoading || System.currentTimeMillis() - bazaarAt < BAZAAR_MAX_AGE) return;
		bazaarLoading = true;
		HTTP.sendAsync(HttpRequest.newBuilder(BAZAAR_URL).timeout(Duration.ofSeconds(30)).GET().build(), HttpResponse.BodyHandlers.ofString())
				.whenComplete((res, err) -> {
					bazaarLoading = false;
					if (err != null || res.statusCode() != 200) {
						log("Couldn't load Bazaar prices: " + (err != null ? err : "HTTP " + res.statusCode()));
						bazaarAt = System.currentTimeMillis() - BAZAAR_MAX_AGE + 60_000; // try again in a minute
						return;
					}
					try {
						bazaar = parseBazaar(JsonParser.parseString(res.body()).getAsJsonObject());
						bazaarAt = System.currentTimeMillis();
					} catch (Exception e) {
						log("Bad Bazaar data: " + e);
					}
				});
	}

	/** True once Hypixel's item list is available (from the cache or the network). */
	public static boolean haveItems() {
		return !items.isEmpty();
	}

	public static boolean haveBazaar() {
		return !bazaar.isEmpty();
	}

	/** NPC price: your npc_prices.json overrides, then the bundled table, then Hypixel's list. Mutations: 0. */
	public static double npc(String key) {
		if (GameData.isPriced(key)) return GameData.npcPrice(key);
		HyItem h = items.get(key);
		return h == null ? 0 : h.npc();
	}

	/** Bazaar price for the current mode (instant-sell or sell offer), or 0 if the item isn't on the Bazaar. */
	public static double bazaar(String key) {
		HyItem h = items.get(key);
		String id = h != null ? h.id() : key.toUpperCase(java.util.Locale.ROOT);
		double[] p = bazaar.get(id);
		if (p == null) return 0;
		return mode == Mode.BAZAAR_OFFER ? p[1] : p[0];
	}

	/** What one of the item is worth with the current setting. */
	public static double price(String key) {
		return switch (mode) {
			case NPC -> npc(key);
			case BAZAAR_SELL, BAZAAR_OFFER -> {
				double b = bazaar(key);
				yield b > 0 ? b : npc(key);
			}
			case BEST -> Math.max(npc(key), bazaar(key));
		};
	}

	public static boolean isPriced(String key) {
		return price(key) > 0;
	}

	public static double value(Map<String, Double> counts) {
		double total = 0;
		for (Map.Entry<String, Double> e : counts.entrySet()) total += e.getValue() * price(e.getKey());
		return total;
	}

	/** {"items":[{"id","name","npc_sell_price"}]} → by tracker key. Hypixel's names can carry § colour codes. */
	public static Map<String, HyItem> parseItems(JsonObject o) {
		Map<String, HyItem> out = new HashMap<>();
		JsonArray arr = o.has("items") ? o.getAsJsonArray("items") : new JsonArray();
		for (JsonElement el : arr) {
			JsonObject it = el.getAsJsonObject();
			if (!it.has("id") || !it.has("name")) continue;
			String name = it.get("name").getAsString().replaceAll("§.", "");
			double npc = it.has("npc_sell_price") ? it.get("npc_sell_price").getAsDouble() : it.has("npc") ? it.get("npc").getAsDouble() : 0;
			HyItem item = new HyItem(it.get("id").getAsString(), name, npc);
			// The first item with a name wins, except that one with an NPC price beats one without
			out.merge(GameData.idFromDisplayName(name), item, (a, b) -> a.npc() > 0 || b.npc() <= 0 ? a : b);
		}
		return out;
	}

	/** {"products":{"ID":{"quick_status":{"sellPrice","buyPrice"}}}} → ID → {instant-sell, sell offer}. */
	public static Map<String, double[]> parseBazaar(JsonObject o) {
		Map<String, double[]> out = new HashMap<>();
		if (!o.has("products")) return out;
		for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("products").entrySet()) {
			JsonObject q = e.getValue().getAsJsonObject().getAsJsonObject("quick_status");
			if (q == null) continue;
			double sell = q.has("sellPrice") ? q.get("sellPrice").getAsDouble() : 0;
			double offer = q.has("buyPrice") ? q.get("buyPrice").getAsDouble() : 0;
			if (sell > 0 || offer > 0) out.put(e.getKey(), new double[] {sell, offer});
		}
		return out;
	}

	/** For tests. */
	public static void setForTest(Map<String, HyItem> itemList, Map<String, double[]> bazaarPrices) {
		items = itemList;
		bazaar = bazaarPrices;
		bazaarAt = Long.MAX_VALUE / 2;
	}

	private static void saveCache(Map<String, HyItem> parsed) {
		if (cacheFile == null) return;
		try {
			JsonObject root = new JsonObject();
			root.addProperty("fetched", System.currentTimeMillis());
			JsonArray arr = new JsonArray();
			for (HyItem h : parsed.values()) {
				JsonObject it = new JsonObject();
				it.addProperty("id", h.id());
				it.addProperty("name", h.name());
				it.addProperty("npc", h.npc());
				arr.add(it);
			}
			root.add("items", arr);
			Files.createDirectories(cacheFile.getParent());
			Files.writeString(cacheFile, root.toString(), StandardCharsets.UTF_8);
		} catch (Exception e) {
			log("Couldn't save " + cacheFile + ": " + e);
		}
	}

	private static void log(String msg) {
		try {
			at.tpollheimer.greenhousetool.GreenhouseTool.LOGGER.warn(msg);
		} catch (Throwable ignored) {
			// unit tests: no logger
		}
	}
}
