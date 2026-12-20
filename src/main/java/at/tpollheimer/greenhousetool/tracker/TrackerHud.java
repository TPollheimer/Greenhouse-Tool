package at.tpollheimer.greenhousetool.tracker;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.integration.Hologram;
import at.tpollheimer.greenhousetool.ui.HudEditScreen;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;
import at.tpollheimer.greenhousetool.theme.Theme;
import at.tpollheimer.greenhousetool.theme.Themes;
import at.tpollheimer.greenhousetool.util.Fmt;

/** Small overlay in the current theme: next growth stage, next harvest, today's and average profit. */
public final class TrackerHud {
	private TrackerHud() {
	}

	public static void render(Gfx g) {
		Minecraft client = Minecraft.getInstance();
		ModConfig cfg = ModConfig.get();
		if (!cfg.hudEnabled || client.player == null) return;
		if (cfg.hudOnlyInGarden && !SkyblockerBridge.isInGarden()) return;
		if (Platform.screen() instanceof HudEditScreen) return; // the editor draws it where it's being dragged
		draw(g, cfg.hudX, cfg.hudY, System.currentTimeMillis());
	}

	/** Draws the HUD box at x/y; returns its height. */
	public static int draw(Gfx g, int x, int y, long now) {
		Theme t = Themes.current();
		List<Line> lines = lines(now, t);
		int w = width(g, lines);
		int h = lines.size() * 10 + 5;
		g.fill(x, y, x + w, y + h, t.hudFill);
		g.fill(x, y, x + w, y + 1, t.hudBorder);
		g.fill(x, y + h - 1, x + w, y + h, t.hudBorder);
		g.fill(x + w - 1, y, x + w, y + h, t.hudBorder);
		g.fill(x, y, x + 2, y + h, t.hudAccent);
		for (int i = 0; i < lines.size(); i++) {
			Line l = lines.get(i);
			int ly = y + 3 + i * 10;
			g.text(l.label, x + 6, ly, i == 0 ? t.hudAccent : t.textSecondary, t.textShadow);
			if (!l.value.isEmpty()) g.text(l.value, x + w - 5 - g.width(l.value), ly, l.color, t.textShadow);
		}
		return h;
	}

	/** Width and height the HUD has right now. */
	public static int[] size(Gfx g, long now) {
		List<Line> lines = lines(now, Themes.current());
		return new int[] {width(g, lines), lines.size() * 10 + 5};
	}

	private static int width(Gfx g, List<Line> lines) {
		int w = 0;
		for (Line l : lines) w = Math.max(w, g.width(l.label) + (l.value.isEmpty() ? 0 : g.width(l.value) + 8));
		return w + 12;
	}

	private record Line(String label, String value, int color) {
	}

	/** "[R] rotate · [N]/[B] layout · [H] hide", only for keys that are bound. */
	private static String keyHints() {
		List<String> parts = new ArrayList<>();
		String rot = join(GreenhouseTool.keyName("rotate_left"), GreenhouseTool.keyName("rotate_right"));
		if (!rot.isEmpty()) parts.add(rot + " rotate");
		String mir = GreenhouseTool.keyName("mirror");
		if (!mir.isEmpty()) parts.add("[" + mir + "] mirror");
		String lay = join(GreenhouseTool.keyName("next_layout"), GreenhouseTool.keyName("previous_layout"));
		if (!lay.isEmpty()) parts.add(lay + " layout");
		String tog = GreenhouseTool.keyName("toggle_hologram");
		if (!tog.isEmpty()) parts.add("[" + tog + "] " + (Hologram.shown() ? "hide" : "show"));
		return String.join(" · ", parts);
	}

	private static String join(String a, String b) {
		if (a.isEmpty() && b.isEmpty()) return "";
		if (a.isEmpty()) return "[" + b + "]";
		if (b.isEmpty()) return "[" + a + "]";
		return "[" + a + "]/[" + b + "]";
	}

	private static List<Line> lines(long now, Theme t) {
		ModConfig cfg = ModConfig.get();
		TrackerData data = TrackerData.get();
		List<Line> out = new ArrayList<>();
		out.add(new Line(t.label("Greenhouse") + (cfg.activeFlowTitle != null ? " · " + cfg.activeFlowTitle : ""), "", 0));
		long stage = HarvestTracker.nextStageAt(now);
		out.add(new Line("Next stage", stage < 0 ? "open Diagnostics" : Fmt.duration(stage - now), stage < 0 ? t.textFaint : t.warn));
		if (HarvestTracker.sessionOpen()) {
			TrackerData.Session s = HarvestTracker.openSession();
			out.add(new Line("Harvesting… " + s.cells + " plants", Fmt.coins(s.value()), t.coins));
		} else {
			long harvest = HarvestTracker.nextHarvestAt();
			String when = harvest < 0 ? "after 1st harvest" : harvest <= now ? "READY" : Fmt.duration(harvest - now);
			out.add(new Line("Next harvest (every " + cfg.every + ")", when, harvest > 0 && harvest <= now ? t.good : t.warn));
		}
		long dayStart = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
		out.add(new Line("Today", Fmt.coins(data.valueSince(dayStart)), t.coins));
		out.add(new Line("Per day (7d)", Fmt.coins(data.perDay(7, now)), t.coins));
		if (cfg.activeFlowExpected > 0) out.add(new Line("SkyShards expects", Fmt.coins(cfg.activeFlowExpected) + "/d", t.textSecondary));
		if (cfg.hudHologram && (Hologram.hasFlow() || cfg.activeFlowId != null)) {
			if (Hologram.hasFlow()) {
				out.add(new Line("Hologram", Hologram.shown() ? "on" : "hidden", Hologram.shown() ? t.good : t.textFaint));
				out.add(new Line(" " + Hologram.describe(), "", 0));
			}
			String hints = keyHints();
			if (!hints.isEmpty()) out.add(new Line(" " + hints, "", 0));
		}
		return out;
	}
}
