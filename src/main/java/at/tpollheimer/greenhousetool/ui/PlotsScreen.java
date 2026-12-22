package at.tpollheimer.greenhousetool.ui;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import at.tpollheimer.greenhousetool.compat.BaseScreen;
import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.plants.Greenhouses;
import at.tpollheimer.greenhousetool.plants.PlantEvents;
import at.tpollheimer.greenhousetool.plants.WaterModel;
import at.tpollheimer.greenhousetool.theme.Theme;
import at.tpollheimer.greenhousetool.util.Fmt;

/**
 * {@code /ght plots}: every greenhouse you've been on, one card each. A small map of the plot (coloured by water where
 * it's known, otherwise grown / growing / placed), what's on it, and what's next. Plots you aren't on are counted
 * forward from when you last saw them, so they're estimates; the card says how long ago that was.
 */
public class PlotsScreen extends BaseScreen {
	private static final int CARD_H = 64, CELL = 5;
	private final Screen parent;
	private final Hits hits = new Hits();
	private double scroll;

	public PlotsScreen(Screen parent) {
		super(Component.literal("All greenhouses"));
		this.parent = parent;
	}

	@Override
	protected void draw(Gfx g, int mx, int my, float delta) {
		hits.begin();
		Painter p = new Painter(g, hits, mx, my);
		Theme t = p.t;
		long now = System.currentTimeMillis();
		p.backdrop(width, height);
		int w = Math.min(520, width - 24);
		int x0 = (width - w) / 2, x1 = x0 + w, y0 = 14, y1 = height - 14;
		if (t.hasFrame) p.frame(x0 - 8, y0 - 8, x1 + 8, y1 + 8);
		p.panel(t.panel, x0, y0, x1, y1);
		p.title("ALL GREENHOUSES", x0 + 10, y0 + 8);
		p.rightText("Away plots are estimates", x1 - 10, y0 + 8, t.textFaint);
		int top = y0 + 26, bottom = y1 - 28;
		g.fill(x0 + 6, top - 3, x1 - 6, top - 2, Painter.alpha(t.chipBorder, 0x80));

		List<Greenhouses.Snapshot> plots = Greenhouses.all();
		if (plots.isEmpty()) {
			g.text("No greenhouse seen yet. Walk onto one of your plots and it shows up here.", x0 + 12, top + 8, t.textFaint, false);
		}
		double max = Math.max(0, plots.size() * (CARD_H + 4) - (bottom - top - 4));
		scroll = Math.max(0, Math.min(scroll, max));
		g.scissor(x0 + 6, top, x1 - 6, bottom);
		int y = top + 4 - (int) scroll;
		int i = 0;
		for (Greenhouses.Snapshot s : plots) {
			if (y + CARD_H >= top && y <= bottom) card(g, p, t, s, x0 + 8, y, x1 - 12, now, i);
			y += CARD_H + 4;
			i++;
		}
		g.endScissor();
		p.scrollbar(x1 - 9, top, bottom, scroll, max);

		int doneW = Math.max(50, g.width(t.chipLabel("Done")) + 12);
		p.button(x1 - 10 - doneW, y1 - 22, doneW, "Done", t.accentPrimary, true, true, this::onClose, null);
	}

	private void card(Gfx g, Painter p, Theme t, Greenhouses.Snapshot s, int x0, int y, int x1, long now, int index) {
		p.row(x0, y, x1, CARD_H, index, false, false);
		// Map: 10x10 cells
		int mx = x0 + 6, my = y + 6;
		g.fill(mx - 1, my - 1, mx + 10 * CELL + 1, my + 10 * CELL + 1, Painter.alpha(t.chipBorder, 0xA0));
		g.fill(mx, my, mx + 10 * CELL, my + 10 * CELL, 0xFF1A1A1A);
		int growing = 0, grown = 0, dry = 0;
		for (Greenhouses.PlantSnap pl : s.plants) {
			int stage = Greenhouses.stageNow(s, pl, now);
			Double water = Greenhouses.waterNow(s, pl, now);
			boolean done = pl.placed || stage >= pl.max;
			if (!pl.placed && pl.mutation) {
				if (done) grown++;
				else growing++;
			}
			if (water != null && water <= WaterModel.HALT) dry++;
			int colour = water != null && !done ? 0xFF000000 | WaterModel.colour(water) : done ? (pl.placed ? 0xFF6E6E6E : t.good | 0xFF000000) : t.accentPrimary | 0xFF000000;
			int cx = mx + pl.x * CELL, cy = my + pl.z * CELL;
			g.fill(cx, cy, cx + Math.min(10 - pl.x, pl.w) * CELL - 1, cy + Math.min(10 - pl.z, pl.h) * CELL - 1, colour);
		}
		// Text
		int tx = mx + 10 * CELL + 10, tw = x1 - tx - 6;
		String name = s.number > 0 ? "Plot " + s.number : "Plot";
		g.text(name, tx, y + 6, t.heading, t.textShadow);
		String seen = now - s.savedAt < 60_000 ? "here now" : "seen " + Fmt.duration(now - s.savedAt) + " ago";
		g.text(seen, x1 - 6 - g.width(seen), y + 6, t.textFaint, false);
		String summary = s.plants.size() + " plants · " + growing + " growing · " + grown + " grown" + (dry > 0 ? " · " + dry + " dry" : "");
		g.text(g.clip(summary, tw), tx, y + 17, dry > 0 ? t.bad : t.textSecondary, false);
		List<PlantEvents.Event> next = new ArrayList<>();
		for (PlantEvents.Event e : s.events) if (at.tpollheimer.greenhousetool.config.ModConfig.get().comingUpExtras || PlantEvents.essential(e.kind())) next.add(e);
		next = PlantEvents.grouped(next);
		next.removeIf(e -> (e.kind() == PlantEvents.Kind.GROWN || e.kind() == PlantEvents.Kind.GLASSCORN) && e.at() < now - 30 * 60_000L);
		next.sort(java.util.Comparator.comparingLong(PlantEvents.Event::at));
		int ly = y + 30;
		if (next.isEmpty()) g.text("Nothing coming up", tx, ly, t.textFaint, false);
		for (int k = 0; k < Math.min(3, next.size()); k++) {
			PlantEvents.Event e = next.get(k);
			String when = e.at() <= now ? "now" : Fmt.duration(e.at() - now);
			g.text(when, tx, ly, e.at() <= now ? t.warn : t.textSecondary, false);
			g.text(g.clip(e.text(), tw - 40), tx + 40, ly, t.text, false);
			ly += 10;
		}
	}

	@Override
	protected boolean click(double x, double y, int button) {
		return button == 0 && hits.click(x, y);
	}

	@Override
	protected boolean scroll(double x, double y, double amount) {
		scroll -= amount * (CARD_H + 4) / 2;
		return true;
	}

	@Override
	public void onClose() {
		Platform.setScreen(parent);
	}
}
