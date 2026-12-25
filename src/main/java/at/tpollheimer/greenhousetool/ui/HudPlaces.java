package at.tpollheimer.greenhousetool.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.tracker.TrackerHud;

/** Where each HUD box is drawn right now: your places, moved apart if they'd overlap ({@link HudStack}). */
public final class HudPlaces {
	private static Map<String, int[]> places = Map.of();
	private static long at;
	private static int screenW, screenH;

	private HudPlaces() {
	}

	/** {x, y} for a box; {@code wanted} if boxes aren't kept apart. */
	public static int[] of(Gfx g, String id, int wantedX, int wantedY) {
		if (!ModConfig.get().hudApart) return new int[] {wantedX, wantedY};
		long now = System.currentTimeMillis();
		int w = Platform.guiWidth(), h = Platform.guiHeight();
		// Sizes change a few times a second at most
		if (now - at > 100 || now < at || w != screenW || h != screenH) {
			at = now;
			screenW = w;
			screenH = h;
			places = work(g, w, h, now);
		}
		int[] p = places.get(id);
		return p == null ? new int[] {wantedX, wantedY} : p;
	}

	private static Map<String, int[]> work(Gfx g, int w, int h, long now) {
		ModConfig cfg = ModConfig.get();
		List<HudStack.Box> boxes = new ArrayList<>();
		if (TrackerHud.visible()) add(boxes, "tracker", cfg.hudX, cfg.hudY, TrackerHud.size(g, now));
		if (HologramHud.visible()) add(boxes, "hologram", cfg.holoX, cfg.holoY, HologramHud.size(g));
		if (GearHud.visible()) add(boxes, "gear", cfg.gearX, cfg.gearY, GearHud.size(g));
		if (ComingUpHud.visible()) {
			int[] size = ComingUpHud.size(g), p = ComingUpHud.position(g, size);
			add(boxes, "coming", p[0], p[1], size);
		}
		Map<String, int[]> out = new HashMap<>();
		for (HudStack.Box b : HudStack.apart(boxes, w, h)) out.put(b.id(), new int[] {b.x(), b.y()});
		return out;
	}

	private static void add(List<HudStack.Box> boxes, String id, int x, int y, int[] size) {
		boxes.add(new HudStack.Box(id, x, y, size[0], size[1]));
	}
}
