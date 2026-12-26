package at.tpollheimer.greenhousetool.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import at.tpollheimer.greenhousetool.compat.BaseScreen;
import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;
import at.tpollheimer.greenhousetool.plants.Greenhouses;
import at.tpollheimer.greenhousetool.plants.PlantEvents;
import at.tpollheimer.greenhousetool.plants.WaterModel;
import at.tpollheimer.greenhousetool.theme.Theme;
import at.tpollheimer.greenhousetool.util.Fmt;

/**
 * One greenhouse from above: every plant as its icon on the 10x10 grid (north up), with its stage, a water bar and a
 * coloured frame (same colours as the overview). Hover a plant for its name, stage, water and what's next for it.
 * On the right: chorus chance and everything coming up on this plot.
 */
public class PlotDetailScreen extends BaseScreen {
	private final Screen parent;
	private final Greenhouses.Snapshot plot;
	private long copiedAt;
	private final Hits hits = new Hits();

	public PlotDetailScreen(Screen parent, Greenhouses.Snapshot plot) {
		super(Component.literal(plot.number > 0 ? "Plot " + plot.number : "Plot"));
		this.parent = parent;
		this.plot = plot;
	}

	@Override
	protected void draw(Gfx g, int mx, int my, float delta) {
		hits.begin();
		Painter p = new Painter(g, hits, mx, my);
		Theme t = p.t;
		long now = System.currentTimeMillis();
		Greenhouses.Snapshot s = current();
		p.backdrop(width, height);
		int w = Math.min(620, width - 24);
		int x0 = (width - w) / 2, x1 = x0 + w, y0 = 14, y1 = height - 14;
		if (t.hasFrame) p.frame(x0 - 8, y0 - 8, x1 + 8, y1 + 8);
		p.panel(t.panel, x0, y0, x1, y1);
		p.title((s.number > 0 ? "PLOT " + s.number : "PLOT") + " FROM ABOVE", x0 + 10, y0 + 8);
		String seen = now - s.savedAt < 60_000 ? "here now" : "seen " + Fmt.duration(now - s.savedAt) + " ago · estimated";
		p.rightText(seen, x1 - 10, y0 + 8, t.textFaint);
		int top = y0 + 26;
		g.fill(x0 + 6, top - 3, x1 - 6, top - 2, Painter.alpha(t.chipBorder, 0x80));

		// Grid: as big as fits, square cells
		int gridMax = Math.min(y1 - 30 - top - 12, (int) (w * 0.6));
		int cell = Math.max(12, gridMax / 10);
		int gx = x0 + 12, gy = top + 10;
		g.text("N ↑", gx, top + 1, t.textFaint, false);
		g.fill(gx - 1, gy - 1, gx + 10 * cell + 1, gy + 10 * cell + 1, Painter.alpha(t.chipBorder, 0xA0));
		g.fill(gx, gy, gx + 10 * cell, gy + 10 * cell, 0xFF101010);
		for (int i = 1; i < 10; i++) {
			g.fill(gx + i * cell, gy, gx + i * cell + 1, gy + 10 * cell, 0xFF1C1C1C);
			g.fill(gx, gy + i * cell, gx + 10 * cell, gy + i * cell + 1, 0xFF1C1C1C);
		}
		for (Greenhouses.PlantSnap pl : s.plants) plant(g, t, s, pl, gx, gy, cell, now, mx, my);

		// Right side: summary, chorus, what's coming up, legend
		int rx = gx + 10 * cell + 14, rw = x1 - 10 - rx, ry = gy;
		int growing = 0, ready = 0, water = 0, ingredients = 0, decaying = 0, sure = 0;
		for (Greenhouses.PlantSnap pl : s.plants) {
			switch (PlotLook.state(s, pl, now)) {
				case GROWING, CHORUS -> growing++;
				case NEEDS_WATER -> {
					growing++;
					water++;
				}
				case READY -> ready++;
				case INGREDIENT -> ingredients++;
				case DECAYING -> {
					decaying++;
					if (Greenhouses.willDecay(pl)) sure++;
				}
				default -> {
				}
			}
		}
		g.text(t.label("This plot"), rx, ry, t.hudAccent, false);
		ry += 12;
		ry = line(g, t, rx, ry, rw, growing + " growing · " + ingredients + (ingredients == 1 ? " ingredient" : " ingredients"), t.textSecondary);
		if (ready > 0) ry = line(g, t, rx, ry, rw, ready + " ready to harvest", t.eventGrown);
		if (water > 0) ry = line(g, t, rx, ry, rw, water + " need water", t.eventWater);
		if (decaying > 0) ry = line(g, t, rx, ry, rw, at.tpollheimer.greenhousetool.plants.LoginSummary.decayText(decaying, sure) + " within a day", t.eventDecay);
		String chorus = PlotLook.chorus(s);
		ry = line(g, t, rx, ry, rw, chorus == null ? "No chorus growing" : chorus, chorus == null ? t.textFaint : PlotLook.chorusColour(t, s));
		String flowStep = at.tpollheimer.greenhousetool.flow.FlowFollow.stepFor(s.cornerX, s.cornerZ);
		if (flowStep != null) ry = line(g, t, rx, ry, rw, flowStep, t.good);
		ry += 6;
		g.text(t.label("Coming up"), rx, ry, t.hudAccent, false);
		ry += 12;
		List<PlantEvents.Event> events = PlotLook.events(s, now);
		if (events.isEmpty()) ry = line(g, t, rx, ry, rw, "Nothing coming up", t.textFaint);
		int whenW = g.width("00h 00m") + 6;
		int legendY = y1 - 30 - 10 * ((PlotLook.State.values().length + 1) / 2) - 14;
		for (PlantEvents.Event e : events) {
			if (ry > legendY - 12) break;
			String when = e.at() <= now ? "now" : Fmt.duration(e.at() - now);
			int colour = PlotLook.eventColour(t, e.kind());
			g.text(when, rx, ry, e.at() <= now ? colour : t.textSecondary, false);
			for (var l : g.wrap(e.text(), rw - whenW)) {
				g.text(l, rx + whenW, ry, colour, false);
				ry += 10;
			}
		}
		// Legend in two columns
		g.text(t.label("Colours"), rx, legendY, t.hudAccent, false);
		int ly = legendY + 12, col = 0;
		for (PlotLook.State st : PlotLook.State.values()) {
			int lx = rx + col * (rw / 2);
			g.fill(lx, ly + 1, lx + 6, ly + 7, st.colour);
			g.text(st.label, lx + 9, ly, t.textSecondary, false);
			if (++col == 2) {
				col = 0;
				ly += 10;
			}
		}

		g.text("Hover a plant for details", x0 + 12, y1 - 18, t.textFaint, false);
		int doneW = Math.max(50, g.width(t.chipLabel("Back")) + 12);
		p.button(x1 - 10 - doneW, y1 - 22, doneW, "Back", t.accentPrimary, true, true, this::onClose, null);
		String copyLabel = now - copiedAt < 2_500 ? "✔ Copied" : "Copy as layout";
		int copyW = Math.max(80, g.width(t.chipLabel("Copy as layout")) + 12);
		p.button(x1 - 10 - doneW - 4 - copyW, y1 - 22, copyW, copyLabel, t.text, false, !s.plants.isEmpty(), () -> {
			at.tpollheimer.greenhousetool.plants.PlotCopy.copy(s);
			copiedAt = System.currentTimeMillis();
		}, "Copies this plot as a SkyShards Designer link: growing mutations become targets, the rest is what you plant");
		var tip = hits.tooltipAt(mx, my);
		if (tip != null) g.tooltip(tip, mx, my);
	}

	/** The newest snapshot of this plot (it updates while you're on it). */
	private Greenhouses.Snapshot current() {
		for (Greenhouses.Snapshot s : Greenhouses.all()) if (s.cornerX == plot.cornerX && s.cornerZ == plot.cornerZ) return s;
		return plot;
	}

	private static int line(Gfx g, Theme t, int x, int y, int w, String text, int colour) {
		for (var l : g.wrap(text, w)) {
			g.text(l, x, y, colour, false);
			y += 10;
		}
		return y;
	}

	private void plant(Gfx g, Theme t, Greenhouses.Snapshot s, Greenhouses.PlantSnap pl, int gx, int gy, int cell, long now, int mx, int my) {
		int pw = Math.min(10 - pl.x, pl.w), ph = Math.min(10 - pl.z, pl.h);
		if (pw <= 0 || ph <= 0) return;
		int x = gx + pl.x * cell, y = gy + pl.z * cell, w = pw * cell, h = ph * cell;
		PlotLook.State st = PlotLook.state(s, pl, now);
		g.fill(x + 1, y + 1, x + w, y + h, Painter.alpha(st.colour, 0x40));
		// Frame in the state's colour
		g.fill(x + 1, y + 1, x + w, y + 2, st.colour);
		g.fill(x + 1, y + h - 1, x + w, y + h, st.colour);
		g.fill(x + 1, y + 1, x + 2, y + h, st.colour);
		g.fill(x + w - 1, y + 1, x + w, y + h, st.colour);

		int stage = Greenhouses.stageNow(s, pl, now);
		Double water = Greenhouses.waterNow(s, pl, now);
		boolean growing = !pl.placed && stage < pl.max;
		String caption = caption(pl, st, stage, growing, now);
		// Icon, as big as the footprint allows (leaves room for the stage text)
		ItemStack icon = SkyblockerBridge.cropIcon(pl.crop);
		int size = Math.max(8, Math.min(Math.min(w, h) - (caption.isEmpty() ? 6 : 10), 48));
		if (!icon.isEmpty()) {
			g.item(icon, x + (w - size) / 2, y + (h - size) / 2 - (caption.isEmpty() ? 0 : 3), size);
		} else {
			String abbr = pl.crop.length() > 3 ? pl.crop.substring(0, 3) : pl.crop;
			g.text(abbr, x + (w - g.width(abbr)) / 2, y + (h - 8) / 2 - (caption.isEmpty() ? 0 : 3), t.text, true);
		}
		// Small, at the bottom: the stage while growing, then what counts for a grown one (ready, or when it may decay)
		if (!caption.isEmpty()) {
			String text = caption;
			float scale = 0.5f;
			g.push();
			g.translate(x + w / 2f - g.width(text) * scale / 2f, y + h - 9);
			g.scale(scale);
			g.text(text, 0, 0, 0xFFFFFFFF, true);
			g.pop();
		}
		// Water bar along the bottom edge (while it still drinks)
		if (water != null && growing) {
			double fill = Math.max(0, Math.min(1, (water + 100) / 200.0));
			g.fill(x + 2, y + h - 3, x + 2 + (int) ((w - 4) * fill), y + h - 2, 0xFF000000 | WaterModel.colour(water));
		}
		hits.add(x, y, w, h, null, tooltip(s, pl, stage, water, growing, now));
	}

	/** "37/120" while growing; "ready"; for the ones that stay: when it may decay, or how many it still has to help grow. */
	private static String caption(Greenhouses.PlantSnap pl, PlotLook.State st, int stage, boolean growing, long now) {
		if (st == PlotLook.State.READY) return "ready";
		if (growing) return stage + "/" + pl.max;
		if (pl.mutatesUnread) return "check";
		if (pl.mutatesKnown && !pl.canDecay && !Greenhouses.decaysSoon(pl, now)) return pl.mutates + " to go";
		if (!pl.canDecay && pl.decayExpected > now) return "~" + Fmt.duration(pl.decayExpected - now);
		if (pl.decayAt > 0) return pl.decayAt <= now ? "decays" : Fmt.duration(pl.decayAt - now);
		return "";
	}

	/** Chloronite 6 cells of Coalroot + 2 of Thornshade: "Grows from 6 Coalroot + 2 Thornshade", or null. */
	private static String recipe(String crop) {
		StringBuilder b = new StringBuilder();
		for (var n : at.tpollheimer.greenhousetool.plants.MutationRecipes.of(crop)) b.append(b.isEmpty() ? "Grows from " : " + ").append(n.count()).append(' ').append(n.crop());
		return b.isEmpty() ? null : b.toString();
	}

	private static List<Component> tooltip(Greenhouses.Snapshot s, Greenhouses.PlantSnap pl, int stage, Double water, boolean growing, long now) {
		List<Component> out = new ArrayList<>();
		out.add(Component.literal(pl.crop).withStyle(ChatFormatting.AQUA));
		boolean ready = Greenhouses.ready(s, pl, now), stays = pl.placed || pl.ingredient;
		if (growing) out.add(Component.literal("Stage " + stage + "/" + pl.max).withStyle(ChatFormatting.GRAY));
		if (ready) out.add(Component.literal("Ready to harvest").withStyle(ChatFormatting.GREEN));
		else if (!growing) out.add(Component.literal(stays ? "Ingredient: keep it standing" : "Fully grown").withStyle(ChatFormatting.GRAY));
		if (pl.grows != null && !pl.grows.isEmpty()) out.add(Component.literal("Helps grow " + String.join(", ", pl.grows)).withStyle(ChatFormatting.LIGHT_PURPLE));
		String recipe = recipe(pl.crop);
		if (recipe != null) out.add(Component.literal(recipe).withStyle(ChatFormatting.DARK_AQUA));
		if (growing && pl.waterUnread) out.add(Component.literal("Water unknown: hold a watering can near it").withStyle(ChatFormatting.GRAY));
		if (water != null && growing) out.add(Component.literal(String.format(Locale.ROOT, (pl.waterGuess ? "Water ~%.0f%% (not watered yet, at worst)" : "Water %.0f%%"), water) + (Greenhouses.enoughWater(s, pl, now) ? ", enough to grow fully" : ""))
				.withStyle(Greenhouses.needsWaterSoon(s, pl, now) ? ChatFormatting.BLUE : ChatFormatting.GRAY));
		if (pl.mutatesKnown && !pl.canDecay) {
			out.add(Component.literal("Decay: " + pl.mutates + " more mutation" + (pl.mutates == 1 ? "" : "s") + " first"
					+ " (all " + pl.crop + " here)").withStyle(ChatFormatting.GREEN));
			if (pl.decayExpected > 0) {
				out.add(Component.literal("  used up " + (pl.usedUpAt <= now ? "about now" : "in about " + Fmt.duration(pl.usedUpAt - now)) + " as new ones grow here").withStyle(ChatFormatting.GRAY));
				out.add(Component.literal("  may decay " + (pl.decayExpected <= now ? "now" : "in about " + Fmt.duration(pl.decayExpected - now)))
						.withStyle(Greenhouses.decaysSoon(pl, now) ? ChatFormatting.RED : ChatFormatting.GRAY));
			} else if (pl.decayAt > 0) {
				out.add(Component.literal("  nothing here uses them up right now").withStyle(ChatFormatting.DARK_GRAY));
			}
		} else if (pl.mutatesUnread && !growing) {
			out.add(Component.literal("Decay: use the Diagnostics Tool on one " + pl.crop + " to read how many mutations are left").withStyle(ChatFormatting.GRAY));
		} else if (pl.decayAt > 0) {
			out.add(Component.literal((Greenhouses.willDecay(pl) ? "No mutations left: will decay " : "may decay ") + (pl.decayAt <= now ? "now" : "in " + Fmt.duration(pl.decayAt - now)))
					.withStyle(ChatFormatting.RED));
		} else if (!growing && stays && !pl.mutatesKnown) {
			var crop = at.tpollheimer.greenhousetool.plants.StageTable.named(pl.crop);
			if (crop != null && crop.decayMs() >= 0) out.add(Component.literal("Decay unknown: use the Diagnostics Tool on one of them").withStyle(ChatFormatting.DARK_GRAY));
		}
		out.add(Component.literal("Row " + (pl.z + 1) + ", column " + (pl.x + 1)).withStyle(ChatFormatting.DARK_GRAY));
		for (PlantEvents.Event e : s.events) {
			if (!e.key().equals(pl.key)) continue;
			if ((e.kind() == PlantEvents.Kind.GROWN || e.kind() == PlantEvents.Kind.GLASSCORN) && e.at() < now) continue;
			String when = e.at() <= now ? "now" : "in " + Fmt.duration(e.at() - now);
			if (e.kind() == PlantEvents.Kind.DECAY) continue; // said above
			out.add(Component.literal(e.text().substring(Math.min(e.text().length(), pl.crop.length())).trim() + " " + when)
					.withStyle(e.kind() == PlantEvents.Kind.DRY ? ChatFormatting.BLUE : e.kind() == PlantEvents.Kind.GROWN ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
		}
		return out;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		return button == 0 && hits.click(x, y);
	}

	@Override
	public void onClose() {
		Platform.setScreen(parent);
	}
}
