package at.tpollheimer.greenhousetool.tracker;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;

import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.ui.HudEditScreen;
import at.tpollheimer.greenhousetool.ui.HudPlaces;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;
import at.tpollheimer.greenhousetool.theme.Theme;
import at.tpollheimer.greenhousetool.theme.Themes;
import at.tpollheimer.greenhousetool.util.Fmt;

/** Small overlay in the current theme: next growth stage, next harvest, today's and average profit. */
public final class TrackerHud {
	private TrackerHud() {
	}

	public static boolean visible() {
		ModConfig cfg = ModConfig.get();
		if (!cfg.hudEnabled || Minecraft.getInstance().player == null) return false;
		if (cfg.hudOnlyInGarden && !SkyblockerBridge.isInGarden()) return false;
		return !(Platform.screen() instanceof HudEditScreen); // the editor draws it where it's being dragged
	}

	public static void render(Gfx g) {
		if (!visible()) return;
		int[] place = HudPlaces.of(g, "tracker", ModConfig.get().hudX, ModConfig.get().hudY);
		draw(g, place[0], place[1], System.currentTimeMillis());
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

	private static List<Line> cachedLines;
	private static long cachedAt;
	private static Theme cachedTheme;

	/** The text only changes once a second, and "today" / "per day" add up the whole history: so 4 times a second. */
	private static List<Line> lines(long now, Theme t) {
		if (cachedLines != null && t == cachedTheme && now - cachedAt < 250 && now >= cachedAt) return cachedLines;
		cachedLines = buildLines(now, t);
		cachedAt = now;
		cachedTheme = t;
		return cachedLines;
	}

	private static List<Line> buildLines(long now, Theme t) {
		ModConfig cfg = ModConfig.get();
		TrackerData data = TrackerData.get();
		List<Line> out = new ArrayList<>();
		out.add(new Line(t.label("Greenhouse") + (cfg.activeFlowTitle != null ? " · " + cfg.activeFlowTitle : ""), "", 0));
		long stage = HarvestTracker.nextStageAt(now);
		out.add(new Line("Next stage", stage < 0 ? "use Diagnostics Tool" : Fmt.duration(stage - now), stage < 0 ? t.textFaint : t.warn));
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
		double chorus = at.tpollheimer.greenhousetool.plants.PlotInfo.chorusChance();
		int young = at.tpollheimer.greenhousetool.plants.PlotInfo.chorusYoung();
		if (cfg.chorusWarning && young > 0) {
			// Shown whenever chorus is growing here; 0% while there are enough free cells for all of them to jump to
			int breaks = at.tpollheimer.greenhousetool.plants.PlotInfo.breakOrder().size();
			int free = at.tpollheimer.greenhousetool.plants.PlotInfo.chorusFree();
			String detail = breaks > 0 ? " · take " + breaks : " · " + young + " grow, " + free + " free";
			out.add(new Line("Chorus risk", String.format(java.util.Locale.ROOT, "%.1f%%", chorus * 100) + detail,
					chorus * 100 > cfg.chorusTolerance ? t.bad : chorus > 0 ? t.warn : t.good));
		}
		long jelly = at.tpollheimer.greenhousetool.plants.JellyAlert.eta();
		if (cfg.jellyAlert && jelly >= 0) out.add(new Line("Jellybean 108", jelly == 0 ? "NOW" : "~" + Fmt.duration(jelly), jelly == 0 ? t.good : t.warn));
		if (cfg.activeFlowExpected > 0) out.add(new Line("SkyShards expects", Fmt.coins(cfg.activeFlowExpected) + "/d", t.textSecondary));
		return out;
	}
}
