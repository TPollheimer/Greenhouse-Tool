package at.tpollheimer.greenhousetool.theme;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The built-in themes (listed in assets/greenhouse-tool/themes/index.json) plus any *.json in
 * config/greenhouse-tool/themes/. The first built-in theme is the base every other theme falls back to.
 */
public final class Themes {
	private static final Logger LOGGER = LoggerFactory.getLogger("Greenhouse Tool");
	private static final String DIR = "/assets/greenhouse-tool/themes/";
	private static final Map<String, Theme> THEMES = new LinkedHashMap<>();
	private static Theme current;

	private Themes() {
	}

	/** Loads the bundled themes and, if {@code userDir} exists, the player's own. */
	public static synchronized void load(Path userDir) {
		THEMES.clear();
		Theme base = null;
		for (String id : bundledIds()) {
			JsonObject o = readResource(DIR + id + ".json");
			if (o == null) continue;
			Theme t = Theme.parse(o, base);
			if (base == null) base = t;
			THEMES.put(t.id, t);
		}
		if (base == null) base = new Theme();
		if (userDir != null && Files.isDirectory(userDir)) {
			try (DirectoryStream<Path> files = Files.newDirectoryStream(userDir, "*.json")) {
				for (Path f : files) {
					try (Reader r = Files.newBufferedReader(f)) {
						JsonObject o = JsonParser.parseReader(r).getAsJsonObject();
						String parent = o.has("extends") ? o.get("extends").getAsString() : null;
						Theme t = Theme.parse(o, THEMES.getOrDefault(parent, base));
						if (!o.has("id")) t.id = f.getFileName().toString().replace(".json", "");
						THEMES.put(t.id, t);
					} catch (Exception e) {
						LOGGER.warn("Skipping theme {}: {}", f.getFileName(), e.getMessage());
					}
				}
			} catch (Exception e) {
				LOGGER.warn("Couldn't read {}", userDir, e);
			}
		}
		if (current == null || !THEMES.containsKey(current.id)) current = base;
		else current = THEMES.get(current.id);
	}

	public static List<String> bundledIds() {
		List<String> ids = new ArrayList<>();
		try (InputStream in = Themes.class.getResourceAsStream(DIR + "index.json")) {
			if (in == null) return ids;
			for (JsonElement e : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonArray()) ids.add(e.getAsString());
		} catch (Exception e) {
			LOGGER.error("Couldn't read the theme index", e);
		}
		return ids;
	}

	private static JsonObject readResource(String path) {
		try (InputStream in = Themes.class.getResourceAsStream(path)) {
			if (in == null) return null;
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (Exception e) {
			LOGGER.error("Broken theme file {}", path, e);
			return null;
		}
	}

	public static synchronized Theme current() {
		if (current == null) load(null);
		return current;
	}

	public static synchronized List<Theme> all() {
		if (THEMES.isEmpty()) load(null);
		return new ArrayList<>(THEMES.values());
	}

	public static synchronized Theme get(String id) {
		if (THEMES.isEmpty()) load(null);
		return THEMES.get(id);
	}

	/** Switches to the theme with this id; returns false if there's none. */
	public static synchronized boolean select(String id) {
		Theme t = get(id);
		if (t == null) return false;
		current = t;
		return true;
	}

	/** The theme after the current one, wrapping around. */
	public static synchronized Theme next() {
		List<Theme> list = all();
		int i = list.indexOf(current());
		return list.get((i + 1) % list.size());
	}
}
