package at.tpollheimer.greenhousetool.ui;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;

import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;
import at.tpollheimer.greenhousetool.flow.KeepList;
import at.tpollheimer.greenhousetool.plants.Greenhouses;
import at.tpollheimer.greenhousetool.plants.PlantEvents;
import at.tpollheimer.greenhousetool.theme.Theme;
import at.tpollheimer.greenhousetool.theme.Themes;
import at.tpollheimer.greenhousetool.util.Fmt;

/**
 * "Coming up": the next things that need you, across all your greenhouses, soonest first (harvest, Jellybean 108, a
 * plant running dry or decaying, Glasscorn, Aloe, Snoozling asleep, Thunderling charged, Fleshtrap hungry).
 * By default it sits on the right, so it doesn't land on the tracker, hologram or gear boxes.
 */
public final class ComingUpHud {
	private static final int PAD = 6, LINE = 10, MAX_W = 260;

	private ComingUpHud() {
	}

	public static boolean visible() {
		ModConfig cfg = ModConfig.get();
		if (!cfg.comingUp || Minecraft.getInstance().player == null) return false;
		if (cfg.comingUpOnlyInGarden && !SkyblockerBridge.isInGarden()) return false;
		return !(Platform.screen() instanceof HudEditScreen);
	}

	public static void render(Gfx g) {
		if (!visible()) return;
		int[] size = size(g);
		int[] at = position(g, size);
		at = HudPlaces.of(g, "coming", at[0], at[1]);
		draw(g, at[0], at[1], System.currentTimeMillis());
	}

	private static int[] autoAt;
	/** Where it was last drawn (the HUD editor drags from there). */
	static int[] lastAt = {-1, 40};
	private static long autoAtWhen;

	/**
	 * Where it goes. Until you move it (x/y -1), it sits just left of the scoreboard, level with its top: the right
	 * edge is the scoreboard's, the left column has the tracker, hologram and gear boxes.
	 */
	public static int[] position(Gfx g, int[] size) {
		ModConfig cfg = ModConfig.get();
		if (cfg.comingX >= 0 && cfg.comingY >= 0) return new int[] {cfg.comingX, cfg.comingY};
		long now = System.currentTimeMillis();
		if (autoAt == null || now - autoAtWhen > 2000) {
			autoAt = besideScoreboard(g);
			autoAtWhen = now;
		}
		int w = Platform.guiWidth();
		int x = cfg.comingX >= 0 ? cfg.comingX : Math.max(0, w - autoAt[0] - size[0] - 6);
		int y = cfg.comingY >= 0 ? cfg.comingY : autoAt[1];
		lastAt = new int[] {x, y};
		return lastAt;
	}

	/** {scoreboard width, its top}, the way vanilla lays the sidebar out (centred a bit low on the right). */
	private static int[] besideScoreboard(Gfx g) {
		var lines = SkyblockerBridge.scoreboardLines();
		if (lines.isEmpty()) return new int[] {0, 40};
		int width = 0;
		for (var l : lines) width = Math.max(width, g.width(l.getString()) + 16);
		int height = (lines.size() + 1) * 9;
		int top = Platform.guiHeight() / 2 + height / 3 - height;
		return new int[] {width + 3, Math.max(4, top)};
	}

	public record Row(String when, String text, String plot, boolean now, PlantEvents.Kind kind) {
	}

	private static List<Row> cached;
	private static long cachedAt;

	static List<Row> rows(long now) {
		if (cached != null && now - cachedAt < 500 && now >= cachedAt) return cached;
		List<Row> out = new ArrayList<>();
		int max = Math.max(1, ModConfig.get().comingUpLines);
		// One watering trip instead of a line per kind of plant
		// Something you'd need again is ready: don't sell it all
		var keep = KeepList.harvestable(KeepList.now(now));
		if (!keep.isEmpty()) out.add(new Row("keep", KeepList.text(keep), "", true, null));
		Greenhouses.WaterTrip plan = ModConfig.get().waterPlan ? Greenhouses.waterTrip(now) : null;
		Row trip = plan == null ? null : tripRow(plan, now);
		for (PlantEvents.Event e : Greenhouses.upcoming(now)) {
			if (trip != null && e.at() >= plan.at()) {
				out.add(trip);
				trip = null;
			}
			if (out.size() >= max) break;
			if (plan != null && e.kind() == PlantEvents.Kind.DRY) continue;
			if (e.at() < now - 30 * 60_000L && stale(e.kind())) continue; // long gone (harvested, or started over)
			boolean due = e.at() <= now;
			out.add(new Row(due ? "now" : Fmt.duration(e.at() - now), PlantEvents.brief(e.text()), e.plot(), due, e.kind()));
		}
		if (trip != null && out.size() < max) out.add(trip);
		cached = out;
		cachedAt = now;
		return out;
	}

	/** "Water 24 plants, free 16h": short, so it isn't cut off; {@code free} -1: they never need water again. */
	static String tripText(int plants, long free) {
		String text = "Water " + plants + (plants == 1 ? " plant" : " plants");
		if (free < 0) return text + ", then done";
		return text + ", free " + (free >= 3 * 3_600_000L ? free / 3_600_000L + "h" : Fmt.duration(free));
	}

	/** "Water 24 plants, then free for 16h" */
	private static Row tripRow(Greenhouses.WaterTrip t, long now) {
		String text = tripText(t.plants(), t.nextAt() < 0 ? -1 : t.nextAt() - Math.max(now, t.at()));
		return new Row(t.at() <= now ? "now" : Fmt.duration(t.at() - now), text, t.plots(), t.at() <= now, PlantEvents.Kind.DRY);
	}

	public static int[] size(Gfx g) {
		return layout(g, Themes.current(), rows(System.currentTimeMillis()));
	}

	private static int[] layout(Gfx g, Theme t, List<Row> rows) {
		int w = g.width(t.label("Coming up"));
		for (Row r : rows) w = Math.max(w, g.width(r.when) + 6 + g.width(r.text) + (r.plot.isEmpty() ? 0 : 6 + g.width(r.plot)));
		if (rows.isEmpty()) w = Math.max(w, g.width("Nothing known yet"));
		return new int[] {Math.min(MAX_W, w) + 2 * PAD, 4 + LINE + Math.max(1, rows.size()) * LINE + 3};
	}

	public static int[] draw(Gfx g, int x, int y, long now) {
		Theme t = Themes.current();
		List<Row> rows = rows(now);
		int[] size = layout(g, t, rows);
		int w = size[0], h = size[1];
		g.fill(x, y, x + w, y + h, t.hudFill);
		g.fill(x, y, x + w, y + 1, t.hudBorder);
		g.fill(x, y + h - 1, x + w, y + h, t.hudBorder);
		g.fill(x + w - 1, y, x + w, y + h, t.hudBorder);
		g.fill(x, y, x + 2, y + h, t.hudAccent);
		g.text(t.label("Coming up"), x + PAD, y + 4, t.hudAccent, t.textShadow);
		int ry = y + 4 + LINE;
		if (rows.isEmpty()) {
			g.text("Nothing known yet", x + PAD, ry, t.textFaint, t.textShadow);
			return size;
		}
		int whenW = 0;
		for (Row r : rows) whenW = Math.max(whenW, g.width(r.when));
		for (Row r : rows) {
			int colour = r.kind == null ? t.warn : PlotLook.eventColour(t, r.kind); // no kind: what to keep
			g.text(r.when, x + PAD, ry, r.now ? colour : t.textSecondary, t.textShadow);
			int plotW = r.plot.isEmpty() ? 0 : g.width(r.plot);
			int tx = x + PAD + whenW + 6;
			PlotLook.event(g, r.text, tx, ry, x + w - PAD - tx - (plotW > 0 ? plotW + 6 : 0), colour, t.textShadow);
			if (plotW > 0) g.text(r.plot, x + w - PAD - plotW, ry, t.textFaint, t.textShadow);
			ry += LINE;
		}
		return size;
	}

	/** Events that are over once they're past (the others hold until you act: asleep, charged, hungry, dry). */
	private static boolean stale(PlantEvents.Kind k) {
		return k == PlantEvents.Kind.HARVEST || k == PlantEvents.Kind.JELLY || k == PlantEvents.Kind.GROWN || k == PlantEvents.Kind.GLASSCORN || k == PlantEvents.Kind.CHORUS;
	}
}
