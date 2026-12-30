package at.tpollheimer.greenhousetool.ui;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;

import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.gear.GearCheck;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;
import at.tpollheimer.greenhousetool.theme.Theme;
import at.tpollheimer.greenhousetool.theme.Themes;

/** The gear check box: a coloured mark per item (green right, red wrong, grey not known yet) and the hoe line. */
public final class GearHud {
	private static final int PAD = 6, LINE = 10, MARK = 5;

	private GearHud() {
	}

	public static boolean visible() {
		ModConfig cfg = ModConfig.get();
		if (!cfg.gearCheck || !cfg.gearHud || Minecraft.getInstance().player == null) return false;
		if (cfg.gearOnlyInGarden && !SkyblockerBridge.isInGarden()) return false;
		return !(Platform.screen() instanceof HudEditScreen);
	}

	public static void render(Gfx g) {
		if (!visible()) return;
		ModConfig cfg = ModConfig.get();
		int[] place = HudPlaces.of(g, "gear", cfg.gearX, cfg.gearY);
		draw(g, place[0], place[1]);
	}

	private record Row(String text, String detail, GearCheck.State state, boolean heading) {
	}

	private static List<Row> cachedRows;
	private static long cachedAt;

	/** Gear is checked every 5 ticks, so the rows are rebuilt at most that often instead of every frame. */
	private static List<Row> rows() {
		long now = System.currentTimeMillis();
		if (cachedRows != null && now - cachedAt < 250 && now >= cachedAt) return cachedRows;
		cachedRows = buildRows();
		cachedAt = now;
		return cachedRows;
	}

	private static List<Row> buildRows() {
		ModConfig cfg = ModConfig.get();
		List<Row> rows = new ArrayList<>();
		List<GearCheck.Line> gear = GearCheck.gear();
		boolean gearOk = !gear.isEmpty();
		for (GearCheck.Line l : gear) gearOk &= l.state() == GearCheck.State.OK;
		if (gear.isEmpty()) {
			rows.add(new Row("Checking…", "", GearCheck.State.UNKNOWN, false));
		} else if (gearOk && cfg.gearCompact) {
			rows.add(new Row("Pet, armor, equipment", "all good", GearCheck.State.OK, false));
		} else {
			for (GearCheck.Line l : gear) rows.add(new Row(l.label(), l.detail(), l.state(), false));
		}
		GearCheck.Line hoe = GearCheck.hoe();
		if (hoe != null) rows.add(new Row("Tool · " + hoe.label(), hoe.detail(), hoe.state(), false));
		return rows;
	}

	/** Width and height the box has right now. */
	public static int[] size(Gfx g) {
		return layout(g, Themes.current(), rows());
	}

	private static final int MAX_W = 240;

	/** True when a row's detail doesn't fit beside its label and goes on a second line. */
	private static boolean wraps(Gfx g, Row r) {
		return !r.detail.isEmpty() && MARK + 4 + g.width(r.text) + 8 + g.width(r.detail) > MAX_W;
	}

	private static int[] layout(Gfx g, Theme t, List<Row> rows) {
		int w = g.width(t.label("Gear check"));
		int lines = 0;
		for (Row r : rows) {
			if (wraps(g, r)) {
				w = Math.max(w, MARK + 4 + Math.max(g.width(r.text), g.width(r.detail)));
				lines += 2;
			} else {
				w = Math.max(w, MARK + 4 + g.width(r.text) + (r.detail.isEmpty() ? 0 : 8 + g.width(r.detail)));
				lines++;
			}
		}
		return new int[] {Math.min(MAX_W, w) + 2 * PAD, 4 + LINE + lines * LINE + 3};
	}

	/** Draws the box at x/y; returns {width, height}. */
	public static int[] draw(Gfx g, int x, int y) {
		Theme t = Themes.current();
		List<Row> rows = rows();
		int[] size = layout(g, t, rows);
		int w = size[0], h = size[1];
		boolean ok = GearCheck.allGood() && !GearCheck.gear().isEmpty();
		int accent = ok ? t.good : t.hudAccent;
		g.fill(x, y, x + w, y + h, t.hudFill);
		g.fill(x, y, x + w, y + 1, t.hudBorder);
		g.fill(x, y + h - 1, x + w, y + h, t.hudBorder);
		g.fill(x + w - 1, y, x + w, y + h, t.hudBorder);
		g.fill(x, y, x + 2, y + h, accent);
		g.text(t.label("Gear check"), x + PAD, y + 4, t.hudAccent, t.textShadow);
		int ry = y + 4 + LINE;
		for (Row r : rows) {
			int color = switch (r.state) {
				case OK -> t.good;
				case BAD -> t.bad;
				case UNKNOWN -> t.textFaint;
			};
			g.fill(x + PAD, ry + 2, x + PAD + MARK, ry + 2 + MARK, color);
			int tx = x + PAD + MARK + 4;
			if (wraps(g, r)) {
				g.text(g.clip(r.text, w - 2 * PAD - MARK - 4), tx, ry, r.state == GearCheck.State.BAD ? t.text : t.textSecondary, t.textShadow);
				g.text(g.clip(r.detail, w - 2 * PAD - MARK - 4), tx, ry + LINE, color, t.textShadow);
				ry += 2 * LINE;
				continue;
			}
			int detailW = r.detail.isEmpty() ? 0 : g.width(r.detail);
			g.text(g.clip(r.text, w - 2 * PAD - MARK - 4 - (detailW > 0 ? detailW + 8 : 0)), tx, ry, r.state == GearCheck.State.BAD ? t.text : t.textSecondary, t.textShadow);
			if (detailW > 0) g.text(r.detail, x + w - PAD - detailW, ry, color, t.textShadow);
			ry += LINE;
		}
		return size;
	}
}
