package at.tpollheimer.greenhousetool.meme;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import at.tpollheimer.greenhousetool.compat.Gfx;

/**
 * A short animation from your own files: a PNG strip of frames side by side ({@code name.png}) and
 * {@code name.json} = {"frames": 120, "fps": 12, "width": 64, "height": 96}. Transparent pixels stay see-through.
 * Frames are turned into runs of same-coloured pixels and drawn as plain rectangles, so this needs no texture
 * code that changes between Minecraft versions.
 */
public final class FrameClip {
	public final String name;
	public final int width, height, fps, frames;
	/** Optional sound to play with it: a sound id from a resource pack, e.g. "greenhouse_tool:meme.clip1". */
	public String sound;
	/** Overlay that runs for the whole chaos (instead of taking its turn in the sequence). */
	public boolean loop;
	/** Stretched over the whole screen (an ending like a TV test card). */
	public boolean fullscreen;
	/** Per frame: runs packed as y, x0, x1, argb. */
	private final int[][] runs;

	private FrameClip(String name, int width, int height, int fps, int[][] runs) {
		this.name = name;
		this.width = width;
		this.height = height;
		this.fps = fps;
		this.frames = runs.length;
		this.runs = runs;
	}

	/** Loads name.png + name.json from a folder, or null if they aren't there. */
	public static FrameClip load(Path dir, String name) throws IOException {
		Path png = dir.resolve(name + ".png"), json = dir.resolve(name + ".json");
		if (!Files.exists(png) || !Files.exists(json)) return null;
		JsonObject o;
		try (Reader r = Files.newBufferedReader(json, StandardCharsets.UTF_8)) {
			o = JsonParser.parseReader(r).getAsJsonObject();
		}
		BufferedImage sheet = ImageIO.read(png.toFile());
		if (sheet == null) throw new IOException(png + " isn't a PNG");
		int w = o.get("width").getAsInt(), h = o.get("height").getAsInt();
		int n = o.has("frames") ? o.get("frames").getAsInt() : sheet.getWidth() / w;
		int fps = o.has("fps") ? o.get("fps").getAsInt() : 12;
		FrameClip clip = fromSheet(name, sheet, n, Math.max(1, fps), w, h);
		if (o.has("sound")) clip.sound = o.get("sound").getAsString();
		if (o.has("loop")) clip.loop = o.get("loop").getAsBoolean();
		if (o.has("fullscreen")) clip.fullscreen = o.get("fullscreen").getAsBoolean();
		return clip;
	}

	public long durationMs() {
		return frames * 1000L / fps;
	}

	/** All clips (name.png + name.json pairs) in a folder. */
	public static List<FrameClip> loadAll(Path dir) {
		List<FrameClip> out = new ArrayList<>();
		if (!Files.isDirectory(dir)) return out;
		try (var files = Files.list(dir)) {
			for (Path p : files.sorted().toList()) {
				String f = p.getFileName().toString();
				if (!f.endsWith(".png") || f.equals("ending.png")) continue;
				try {
					FrameClip c = load(dir, f.substring(0, f.length() - 4));
					if (c != null) out.add(c);
				} catch (IOException | RuntimeException e) {
					log("Couldn't load " + p + ": " + e);
				}
			}
		} catch (IOException e) {
			log("Couldn't list " + dir + ": " + e);
		}
		return out;
	}

	static FrameClip fromSheet(String name, BufferedImage sheet, int frames, int fps, int w, int h) {
		frames = Math.max(1, Math.min(frames, sheet.getWidth() / w));
		int[][] runs = new int[frames][];
		int rows = Math.min(h, sheet.getHeight());
		int[] px = new int[w * rows];
		int[] buf = new int[256];
		for (int f = 0; f < frames; f++) {
			// One frame's pixels in one go, runs into a plain int buffer (no boxing: loading stays light on memory)
			sheet.getRGB(f * w, 0, w, rows, px, 0, w);
			int n = 0;
			for (int y = 0; y < rows; y++) {
				int row = y * w;
				int x = 0;
				while (x < w) {
					int c = px[row + x];
					if ((c >>> 24) < 128) {
						x++;
						continue;
					}
					int key = c & 0xFFF8F8F8; // merge nearly equal neighbours into one rectangle
					int x0 = x;
					while (x < w && (px[row + x] >>> 24) >= 128 && (px[row + x] & 0xFFF8F8F8) == key) x++;
					if (n + 4 > buf.length) buf = java.util.Arrays.copyOf(buf, buf.length * 2);
					buf[n++] = y;
					buf[n++] = x0;
					buf[n++] = x;
					buf[n++] = 0xFF000000 | c;
				}
			}
			runs[f] = java.util.Arrays.copyOf(buf, n);
		}
		return new FrameClip(name, w, h, fps, runs);
	}

	public int frameAt(long elapsedMs) {
		return (int) ((elapsedMs * fps / 1000) % frames);
	}

	/** Rectangles in frame {@code f}: how heavy it is to draw. */
	public int runCount(int f) {
		return runs[f].length / 4;
	}

	/** Draws a frame with its top-left at x/y, one image pixel per unit (scale with the pose). */
	public void draw(Gfx g, int frame, int x, int y) {
		int[] r = runs[Math.floorMod(frame, frames)];
		for (int i = 0; i < r.length; i += 4) g.fill(x + r[i + 1], y + r[i], x + r[i + 2], y + r[i] + 1, r[i + 3]);
	}

	private static void log(String msg) {
		try {
			at.tpollheimer.greenhousetool.GreenhouseTool.LOGGER.warn(msg);
		} catch (Throwable ignored) {
			// unit tests
		}
	}
}
