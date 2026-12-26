package at.tpollheimer.greenhousetool.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.plants.Greenhouses;
import at.tpollheimer.greenhousetool.plants.PlantEvents;
import at.tpollheimer.greenhousetool.plants.PlotInfo;
import at.tpollheimer.greenhousetool.plants.Usage;
import at.tpollheimer.greenhousetool.theme.Theme;

/** How the overview and the top-down view colour a plant, the legend, and the plot's chorus line. Shared so they agree. */
final class PlotLook {
	enum State {
		READY("Ready", 0xFF4CD964), GROWING("Growing", 0xFFE8C547), NEEDS_WATER("Needs water", 0xFF4A9EFF), CHORUS("Chorus", 0xFFB27BE8),
		INGREDIENT("Ingredient", 0xFF9A9A9A), DECAYING("Decays soon", 0xFFE04848), OTHER("Other", 0xFF4E5F6E);

		final String label;
		final int colour;

		State(String label, int colour) {
			this.label = label;
			this.colour = colour;
		}
	}

	private PlotLook() {
	}

	static State state(Greenhouses.Snapshot s, Greenhouses.PlantSnap p, long now) {
		int stage = Greenhouses.stageNow(s, p, now);
		if (p.placed || stage >= p.max) {
			// Grown: is it dying, is it yours to take, or does it stay to grow others?
			if (Greenhouses.decaysSoon(p, now)) return State.DECAYING;
			if (Greenhouses.ready(s, p, now)) return State.READY;
			return p.placed || p.ingredient ? State.INGREDIENT : State.OTHER;
		}
		if (Greenhouses.ready(s, p, now)) return State.READY; // Glasscorn at 7
		if (Greenhouses.needsWaterSoon(s, p, now)) return State.NEEDS_WATER;
		if (PlotInfo.CHORUS.equals(p.crop)) return State.CHORUS;
		return Usage.notHarvested(p.crop) ? State.OTHER : State.GROWING;
	}

	/** Fully grown green, needs water blue, decay red (the extras: red when they cost you something). */
	static int eventColour(Theme t, PlantEvents.Kind k) {
		return switch (k) {
			case GROWN, HARVEST, JELLY, CHARGE -> t.eventGrown;
			case DRY -> t.eventWater;
			case DECAY, ALOE, HUNGER, CHORUS -> t.eventDecay;
			default -> t.textSecondary;
		};
	}

	/** An event in its colour; if it's too long, the plants are cut short, never what happens to them. */
	static void event(Gfx g, String text, int x, int y, int w, int colour, boolean shadow) {
		String[] p = PlantEvents.split(text);
		int whatW = g.width(p[1]);
		String who = g.clip(p[0], Math.max(0, w - whatW));
		g.text(who, x, y, colour, shadow);
		g.text(p[1], x + g.width(who), y, colour, shadow);
	}

	/** Coloured squares with names, in one row; returns the width used. */
	static int legend(Gfx g, Theme t, int x, int y) {
		int x0 = x;
		for (State st : State.values()) {
			g.fill(x, y + 1, x + 6, y + 7, st.colour);
			g.text(st.label, x + 9, y, t.textSecondary, false);
			x += 9 + g.width(st.label) + 10;
		}
		return x - x0;
	}

	/** "Chorus 2.3% next tick" / "Chorus 0% · 14 growing, 31 free cells", or null with no chorus growing. */
	static String chorus(Greenhouses.Snapshot s) {
		if (s.chorusYoung <= 0) return null;
		String pct = String.format(Locale.ROOT, "%.1f%%", s.chorusChance * 100);
		if (s.chorusChance >= 0.99995) return "Chorus will land on a plant next tick";
		return s.chorusChance > 0 ? "Chorus " + pct + " chance to land on a plant next tick" : "Chorus " + pct + " · " + s.chorusYoung + " growing, " + s.chorusFree + " free cells";
	}

	static int chorusColour(Theme t, Greenhouses.Snapshot s) {
		return s.chorusChance * 100 > ModConfig.get().chorusTolerance ? t.bad : s.chorusChance > 0 ? t.warn : t.good;
	}

	/** The plot's events the list would show (decay, fully grown, needs water; extras if on), one line per group. */
	static List<PlantEvents.Event> events(Greenhouses.Snapshot s, long now) {
		List<PlantEvents.Event> out = new ArrayList<>();
		boolean extras = ModConfig.get().comingUpExtras;
		for (PlantEvents.Event e : s.events) {
			if (!extras && !PlantEvents.essential(e.kind())) continue;
			if ((e.kind() == PlantEvents.Kind.GROWN || e.kind() == PlantEvents.Kind.GLASSCORN) && e.at() < now - 30 * 60_000L) continue;
			out.add(e);
		}
		out = PlantEvents.grouped(out);
		out.sort(java.util.Comparator.comparingLong(PlantEvents.Event::at));
		return out;
	}
}
