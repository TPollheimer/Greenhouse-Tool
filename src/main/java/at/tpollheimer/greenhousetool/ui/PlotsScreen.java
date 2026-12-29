package at.tpollheimer.greenhousetool.ui;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import at.tpollheimer.greenhousetool.compat.BaseScreen;
import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.flow.KeepList;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;
import at.tpollheimer.greenhousetool.plants.Greenhouses;
import at.tpollheimer.greenhousetool.plants.JellyContest;
import at.tpollheimer.greenhousetool.plants.PlantEvents;
import at.tpollheimer.greenhousetool.theme.Theme;
import at.tpollheimer.greenhousetool.tracker.HarvestTracker;
import at.tpollheimer.greenhousetool.util.Fmt;

/**
 * {@code /ght plots}: every greenhouse you've been on, one card each. A small map of the plot (coloured by what
 * to do: ready to harvest, growing, needs water, ingredient, decays soon), what's on it, and what's next. Plots you aren't on are counted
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
		p.rightText("Click a plot to see it from above", x1 - 10, y0 + 8, t.textFaint);
		int top = y0 + 26, bottom = y1 - 42;
		g.fill(x0 + 6, top - 3, x1 - 6, top - 2, Painter.alpha(t.chipBorder, 0x80));

		List<Greenhouses.Snapshot> plots = Greenhouses.all();
		if (plots.isEmpty()) {
			g.text(at.tpollheimer.greenhousetool.plants.ProfileData.ready() ? "No greenhouse seen yet. Walk onto one of your plots and it shows up here."
					: "Waiting for your SkyBlock profile (Skyblocker reads it a few seconds after you join SkyBlock)…", x0 + 12, top + 8, t.textFaint, false);
		}
		// What not to sell when you harvest; hover it for the reasons
		List<KeepList.Item> keep = KeepList.now(now);
		if (!keep.isEmpty()) {
			g.text(g.clip("Keep for later: " + KeepList.text(keep), x1 - x0 - 24), x0 + 12, top + 2, t.warn, false);
			List<Component> why = new java.util.ArrayList<>();
			for (KeepList.Item k : keep) why.add(Component.literal(k.why()));
			hits.add(x0 + 8, top, x1 - x0 - 16, 12, () -> { }, why);
			top += 14;
		}
		// All Magic Jellybeans done, and the Sugar Cane contest after that; hover it for each plot and more contests
		var jelly = JellyContest.jelly(plots, now, HarvestTracker.nextStageAt(now), ModConfig.get().cycleMillis());
		if (jelly != null) {
			var contests = SkyblockerBridge.contests();
			var zone = java.time.ZoneId.systemDefault();
			String contest = JellyContest.contestText(jelly, contests, now, zone);
			int tw = x1 - x0 - 24, h = contest == null ? 12 : 22;
			g.text(g.clip(JellyContest.jellyText(jelly, now), tw), x0 + 12, top + 2, jelly.done() == jelly.total() ? t.eventGrown : t.textSecondary, false);
			if (contest != null) g.text(g.clip(contest, tw), x0 + 12, top + 12, contest.contains("NOW") ? t.eventGrown : t.textSecondary, false);
			List<Component> more = new java.util.ArrayList<>();
			for (String line : JellyContest.details(jelly, contests, now, zone)) more.add(Component.literal(line));
			hits.add(x0 + 8, top, x1 - x0 - 16, h, () -> { }, more);
			top += h + 2;
		}
		double max = Math.max(0, plots.size() * (CARD_H + 4) - (bottom - top - 4));
		scroll = Math.max(0, Math.min(scroll, max));
		g.scissor(x0 + 6, top, x1 - 6, bottom);
		int y = top + 4 - (int) scroll;
		int i = 0;
		for (Greenhouses.Snapshot s : plots) {
			if (y + CARD_H >= top && y <= bottom) card(g, p, t, s, x0 + 8, y, x1 - 12, now, i, y >= top && y + CARD_H <= bottom);
			y += CARD_H + 4;
			i++;
		}
		g.endScissor();
		p.scrollbar(x1 - 9, top, bottom, scroll, max);

		// What the colours mean, and the way out
		g.fill(x0 + 6, bottom + 3, x1 - 6, bottom + 4, Painter.alpha(t.chipBorder, 0x80));
		PlotLook.legend(g, t, x0 + 10, bottom + 10);
		g.text("Away plots are counted forward from when you last saw them", x0 + 10, y1 - 18, t.textFaint, false);
		int doneW = Math.max(50, g.width(t.chipLabel("Done")) + 12);
		p.button(x1 - 10 - doneW, y1 - 22, doneW, "Done", t.accentPrimary, true, true, this::onClose, null);
		var tip = hits.tooltipAt(mx, my);
		if (tip != null) g.tooltip(tip, mx, my);
	}

	private void card(Gfx g, Painter p, Theme t, Greenhouses.Snapshot s, int x0, int y, int x1, long now, int index, boolean clickable) {
		boolean hover = clickable && p.hover(x0, y, x1 - x0, CARD_H);
		p.row(x0, y, x1, CARD_H, index, false, hover);
		if (clickable) hits.add(x0, y, x1 - x0, CARD_H, () -> Platform.setScreen(new PlotDetailScreen(this, s)), null);
		// Map: 10x10 cells, coloured by state (see the legend)
		int mx = x0 + 6, my = y + 6;
		g.fill(mx - 1, my - 1, mx + 10 * CELL + 1, my + 10 * CELL + 1, Painter.alpha(t.chipBorder, 0xA0));
		g.fill(mx, my, mx + 10 * CELL, my + 10 * CELL, 0xFF141414);
		int growing = 0, grown = 0, water = 0, decaying = 0;
		for (Greenhouses.PlantSnap pl : s.plants) {
			PlotLook.State st = PlotLook.state(s, pl, now);
			if (st == PlotLook.State.GROWING || st == PlotLook.State.CHORUS || st == PlotLook.State.NEEDS_WATER) growing++;
			if (st == PlotLook.State.READY) grown++;
			if (st == PlotLook.State.NEEDS_WATER) water++;
			if (st == PlotLook.State.DECAYING) decaying++;
			int cx = mx + pl.x * CELL, cy = my + pl.z * CELL;
			g.fill(cx, cy, cx + Math.min(10 - pl.x, pl.w) * CELL - 1, cy + Math.min(10 - pl.z, pl.h) * CELL - 1, st.colour);
		}
		// Text
		int tx = mx + 10 * CELL + 10, tw = x1 - tx - 6;
		String name = s.number > 0 ? "Plot " + s.number : "Plot";
		g.text(name, tx, y + 6, t.heading, t.textShadow);
		String seen = now - s.savedAt < 60_000 ? "here now" : "seen " + Fmt.duration(now - s.savedAt) + " ago";
		g.text(seen, x1 - 6 - g.width(seen), y + 6, t.textFaint, false);
		String summary = growing + " growing · " + grown + " ready" + (water > 0 ? " · " + water + " need water" : "") + (decaying > 0 ? " · " + decaying + " decay soon" : "");
		g.text(g.clip(summary, tw), tx, y + 17, decaying > 0 ? t.eventDecay : water > 0 ? t.eventWater : t.textSecondary, false);
		int ly = y + 28;
		String chorus = PlotLook.chorus(s);
		if (chorus != null) {
			g.text(g.clip(chorus, tw), tx, ly, PlotLook.chorusColour(t, s), false);
			ly += 10;
		}
		List<PlantEvents.Event> next = PlotLook.events(s, now);
		if (next.isEmpty()) g.text("Nothing coming up", tx, ly, t.textFaint, false);
		int whenW = g.width("00h 00m") + 6;
		for (int k = 0; k < Math.min(chorus != null ? 2 : 3, next.size()); k++) {
			PlantEvents.Event e = next.get(k);
			String when = e.at() <= now ? "now" : Fmt.duration(e.at() - now);
			int colour = PlotLook.eventColour(t, e.kind());
			g.text(when, tx, ly, e.at() <= now ? colour : t.textSecondary, false);
			PlotLook.event(g, e.text(), tx + whenW, ly, tw - whenW, colour, false);
			ly += 10;
		}
		if (hover) g.text("Open ▸", x1 - 6 - g.width("Open ▸"), y + CARD_H - 13, t.accentPrimary, false);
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
