package at.tpollheimer.greenhousetool.api;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import at.tpollheimer.greenhousetool.GreenhouseTool;

/**
 * Read-only client for the public SkyShards Greenhouse API (the same endpoints greenhouse.skyshards.com uses).
 * Results are cached for the session; failed requests are not.
 */
public final class SkyShardsApi {
	private static final String BASE = "https://api.skyshards.com";
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build();
	private static final Map<String, CompletableFuture<List<FlowEntry>>> LISTS = new ConcurrentHashMap<>();
	private static final Map<String, CompletableFuture<FlowDetail>> DETAILS = new ConcurrentHashMap<>();

	private SkyShardsApi() {
	}

	/**
	 * The rankings for one board ("ironman" / "normal"), login frequency and plot count (0 = any).
	 * {@code kit} = Ironman "I have the starting items".
	 */
	public static CompletableFuture<List<FlowEntry>> list(String board, boolean kit, int every, int plots, boolean force) {
		StringBuilder q = new StringBuilder("/flows?board=").append(board).append("&tier=max&every=").append(every);
		if (kit && "ironman".equals(board)) q.append("&kit=1");
		if (plots > 0) q.append("&plots=").append(plots);
		String path = q.toString();
		if (force) LISTS.remove(path);
		return cached(LISTS, path, () -> get(path).thenApply(root -> {
			List<FlowEntry> out = new ArrayList<>();
			if (root.has("entries") && root.get("entries").isJsonArray()) {
				for (JsonElement e : root.getAsJsonArray("entries")) {
					try {
						out.add(FlowEntry.parse(e.getAsJsonObject()));
					} catch (Exception ex) {
						GreenhouseTool.LOGGER.warn("Skipping unreadable flow entry", ex);
					}
				}
			}
			return out;
		}));
	}

	public static CompletableFuture<FlowDetail> detail(String id) {
		String path = "/flows/" + id + "?seeds=0";
		return cached(DETAILS, path, () -> get(path).thenApply(FlowDetail::parse));
	}

	private static <T> CompletableFuture<T> cached(Map<String, CompletableFuture<T>> cache, String key, java.util.function.Supplier<CompletableFuture<T>> loader) {
		CompletableFuture<T> hit = cache.get(key);
		if (hit != null && !hit.isCompletedExceptionally()) return hit;
		CompletableFuture<T> f = loader.get();
		if (cache.size() > 100) cache.clear(); // flows you looked at once don't stay in memory forever
		cache.put(key, f);
		f.whenComplete((v, err) -> {
			if (err != null) cache.remove(key, f);
		});
		return f;
	}

	private static CompletableFuture<JsonObject> get(String path) {
		HttpRequest request = HttpRequest.newBuilder(URI.create(BASE + path))
				.timeout(Duration.ofSeconds(30))
				.header("Accept", "application/json")
				.header("User-Agent", "GreenhouseTool/" + GreenhouseTool.version() + " (Minecraft mod; github.com/TPollheimer/Greenhouse-Tool)")
				.GET().build();
		return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenApply(res -> {
			if (res.statusCode() != 200) throw new IllegalStateException("SkyShards API answered HTTP " + res.statusCode());
			return JsonParser.parseString(res.body()).getAsJsonObject();
		});
	}
}
