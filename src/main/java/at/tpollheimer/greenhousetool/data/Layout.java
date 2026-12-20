package at.tpollheimer.greenhousetool.data;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * One plot's 10x10 layout. Decodes SkyShards layout codes: raw-deflated, base64url text of the form
 * {@code inputs|targets|grid}, where both palettes are comma separated base-36 indices and the grid has
 * one or two letters per cell (lowercase = plant to place, uppercase = empty cell where a mutation should
 * spawn, '.' = nothing). A letter marks the top-left corner of a placement.
 */
public final class Layout {
	public static final int SIZE = 10;

	/** A placement: the item, whether it's a target (spawn spot) or a placed plant, its top-left cell and size. */
	public record Placement(String itemId, boolean target, int row, int col, int size) {
	}

	private final Placement[][] cover = new Placement[SIZE][SIZE];
	private final java.util.List<Placement> placements = new java.util.ArrayList<>();
	private final String code;

	private Layout(String code) {
		this.code = code;
	}

	public String code() {
		return code;
	}

	/** The placement covering this cell (any cell of a 2x2/3x3 counts), or null. */
	public Placement at(int row, int col) {
		return cover[row][col];
	}

	public java.util.List<Placement> placements() {
		return placements;
	}

	/** Count of placements per item, split into targets and plants. */
	public Map<String, Integer> counts(boolean targets) {
		Map<String, Integer> out = new LinkedHashMap<>();
		for (Placement p : placements) if (p.target() == targets) out.merge(p.itemId(), 1, Integer::sum);
		return out;
	}

	private void add(String itemId, boolean target, int row, int col) {
		if (itemId == null || row < 0 || col < 0 || row >= SIZE || col >= SIZE) return;
		int size = GameData.size(itemId);
		Placement p = new Placement(itemId, target, row, col, size);
		placements.add(p);
		for (int dr = 0; dr < size && row + dr < SIZE; dr++)
			for (int dc = 0; dc < size && col + dc < SIZE; dc++)
				cover[row + dr][col + dc] = p;
	}

	/** Decodes a share code; null if it isn't one. */
	public static Layout decode(String code) {
		if (code == null || code.isBlank()) return null;
		try {
			byte[] compressed = Base64.getUrlDecoder().decode(code.strip());
			String text;
			try (InputStream in = new InflaterInputStream(new ByteArrayInputStream(compressed), new Inflater(true))) {
				byte[] bytes = in.readNBytes(8192);
				text = new String(bytes, StandardCharsets.UTF_8);
			}
			String[] parts = text.split("\\|", -1);
			if (parts.length < 3) return null;
			int[] inputs = palette(parts[0]);
			int[] targets = palette(parts[1]);
			if (inputs == null || targets == null) return null;
			String grid = parts[2];
			int width = grid.length() == SIZE * SIZE ? 1 : grid.length() == SIZE * SIZE * 2 ? 2 : 0;
			if (width == 0) return null;

			Layout layout = new Layout(code.strip());
			for (int cell = 0; cell < SIZE * SIZE; cell++) {
				String chars = grid.substring(cell * width, (cell + 1) * width);
				int index = letterIndex(chars);
				if (index < 0) continue;
				boolean target = chars.equals(chars.toUpperCase(Locale.ROOT));
				int[] pal = target ? targets : inputs;
				if (index >= pal.length) continue;
				layout.add(GameData.paletteItem(pal[index]), target, cell / SIZE, cell % SIZE);
			}
			return layout;
		} catch (Exception e) {
			return null;
		}
	}

	/** Builds a layout from an explicit spec ({ plants: [{kindId,row,col}], slots: [{mutationId,row,col}] }). */
	public static Layout fromSpec(JsonObject spec) {
		Layout layout = new Layout(null);
		if (spec.has("plants")) for (JsonElement e : spec.getAsJsonArray("plants")) {
			JsonObject o = e.getAsJsonObject();
			layout.add(o.get("kindId").getAsString(), false, o.get("row").getAsInt(), o.get("col").getAsInt());
		}
		if (spec.has("slots")) for (JsonElement e : spec.getAsJsonArray("slots")) {
			JsonObject o = e.getAsJsonObject();
			layout.add(o.get("mutationId").getAsString(), true, o.get("row").getAsInt(), o.get("col").getAsInt());
		}
		return layout;
	}

	private static int[] palette(String s) {
		if (s.isEmpty()) return new int[0];
		String[] parts = s.split(",", -1);
		int[] out = new int[parts.length];
		for (int i = 0; i < parts.length; i++) {
			try {
				out[i] = Integer.parseInt(parts[i], 36);
			} catch (NumberFormatException e) {
				return null;
			}
		}
		return out;
	}

	private static int letterIndex(String chars) {
		boolean upper = chars.equals(chars.toUpperCase(Locale.ROOT));
		boolean lower = chars.equals(chars.toLowerCase(Locale.ROOT));
		if (!upper && !lower) return -1;
		int index = 0;
		for (int i = 0; i < chars.length(); i++) {
			char c = Character.toLowerCase(chars.charAt(i));
			if (c < 'a' || c > 'z') return -1;
			index = index * 26 + (c - 'a');
		}
		return index;
	}
}
