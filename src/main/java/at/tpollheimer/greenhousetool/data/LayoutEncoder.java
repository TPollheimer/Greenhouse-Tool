package at.tpollheimer.greenhousetool.data;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.zip.Deflater;

/**
 * Writes a SkyShards layout code, the same format {@link Layout#decode} reads and the SkyShards Designer shares:
 * {@code inputs|targets|grid}, raw-deflated, base64url without padding. Inputs (lowercase letters) are what you plant,
 * targets (uppercase) are empty spots a mutation should spawn in; a letter sits on the top-left cell of its plant.
 */
public final class LayoutEncoder {
	public static final String DESIGNER = "https://greenhouse.skyshards.com/designer?layout=";

	private LayoutEncoder() {
	}

	/** The code for these placements (item ids unknown to the palette, or off the grid, are left out); null if empty. */
	public static String encode(List<Layout.Placement> placements) {
		List<String> inputs = new ArrayList<>(), targets = new ArrayList<>();
		List<Layout.Placement> kept = new ArrayList<>();
		boolean[][] taken = new boolean[Layout.SIZE][Layout.SIZE];
		for (Layout.Placement p : placements) {
			if (GameData.paletteIndex(p.itemId()) < 0 || p.row() < 0 || p.col() < 0 || p.row() >= Layout.SIZE || p.col() >= Layout.SIZE) continue;
			if (taken[p.row()][p.col()]) continue;
			taken[p.row()][p.col()] = true;
			List<String> list = p.target() ? targets : inputs;
			if (!list.contains(p.itemId())) list.add(p.itemId());
			kept.add(p);
		}
		if (kept.isEmpty()) return null;
		boolean twoLetters = inputs.size() > 26 || targets.size() > 26;
		String empty = twoLetters ? ".." : ".";
		String[] grid = new String[Layout.SIZE * Layout.SIZE];
		java.util.Arrays.fill(grid, empty);
		for (Layout.Placement p : kept) {
			int index = (p.target() ? targets : inputs).indexOf(p.itemId());
			String letters = twoLetters ? "" + (char) ('a' + index / 26) + (char) ('a' + index % 26) : "" + (char) ('a' + index);
			grid[p.row() * Layout.SIZE + p.col()] = p.target() ? letters.toUpperCase(Locale.ROOT) : letters;
		}
		String text = palette(inputs) + "|" + palette(targets) + "|" + String.join("", grid);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(deflate(text.getBytes(StandardCharsets.UTF_8)));
	}

	public static String designerLink(String code) {
		return code == null ? null : DESIGNER + code;
	}

	private static String palette(List<String> ids) {
		StringBuilder sb = new StringBuilder();
		for (String id : ids) {
			if (!sb.isEmpty()) sb.append(',');
			sb.append(Integer.toString(GameData.paletteIndex(id), 36));
		}
		return sb.toString();
	}

	private static byte[] deflate(byte[] in) {
		Deflater d = new Deflater(Deflater.BEST_COMPRESSION, true);
		d.setInput(in);
		d.finish();
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] buf = new byte[512];
		while (!d.finished()) out.write(buf, 0, d.deflate(buf));
		d.end();
		return out.toByteArray();
	}
}
