package at.tpollheimer.greenhousetool.ui;

import java.util.List;
import java.util.function.Supplier;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import at.tpollheimer.greenhousetool.compat.BaseScreen;
import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.plants.WaterModel;
import at.tpollheimer.greenhousetool.theme.Theme;

/**
 * {@code /ght tour}: a short walk through the mod, one feature per page, each with a small example drawn the way
 * it looks in game (made-up numbers). Offered to new players once; Back / Next or the arrow keys, Esc to leave.
 */
public class TourScreen extends BaseScreen {
	/** One page: title, what it does, how to use it, an example drawing, and maybe a button to try it. */
	private record Page(String title, String text, String how, Drawing example, String tryLabel, Supplier<Screen> tryIt) {
	}

	@FunctionalInterface
	private interface Drawing {
		void draw(Gfx g, Theme t, int x, int y, int w, int h);
	}

	private final Screen parent;
	private final Hits hits = new Hits();
	private final List<Page> pages;
	private int page;

	public TourScreen(Screen parent) {
		super(Component.literal("Tour"));
		this.parent = parent;
		this.pages = List.of(
				new Page("Welcome to Greenhouse Tool",
						"It helps you run SkyBlock's Greenhouse: which layout to grow, what stage every plant is at, when plants need water, are fully grown or may decay, and what your harvests earn.",
						"Press J (or /ght) to open it. It only reads and shows things: it never clicks, breaks or plants for you. Skyblocker is needed for most of it.",
						TourScreen::drawGreenhouse, null, null),
				new Page("Flows and guides",
						"The best SkyShards flows for each mutation, ranked by profit per day, with a step-by-step guide for each.",
						"Press J, pick a mutation, open a flow. \"Show\" puts its layout on your plot through Skyblocker; the hologram panel steps through the plots.",
						TourScreen::drawFlows, "Open flows", () -> new GreenhouseScreen()),
				new Page("Stages over your plants",
						"Every growing mutation gets a small stage label, read from how it looks: no clicking needed. A Magic Jellybean is read from its shape, All-in Aloe from its own hologram.",
						"Check a plant once with the Diagnostics Tool and its stage is exact from then on. Plants ready to harvest get a green outline instead. A Jellybean at 108/120 sets off an alert.",
						TourScreen::drawPlant, null, null),
				new Page("Water",
						"Plants that need more water to grow fully get their water level and a coloured soil: green is plenty, yellow is 0 %, red is drying out, black has stopped growing. No colour: it has enough.",
						"Use a watering can and the levels are read from the bars. \"Needs water in 3h\" shows when it drops below 0 %, where growth starts skipping stages.",
						TourScreen::drawWater, null, null),
				new Page("Harvest tracker",
						"The next growth stage and harvest, what you earned today and per day, against what SkyShards expects from your flow.",
						"Just harvest: items from the crops you broke are counted (sacks too) and valued at Bazaar or NPC prices. /ght tracker for the chart and every item.",
						TourScreen::drawTracker, "Open tracker", () -> new GreenhouseScreen(GreenhouseScreen.Tab.TRACKER)),
				new Page("Coming up",
						"A small list of what's next over all your greenhouses: fully grown (green), needs water (blue), may decay (red).",
						"It sits beside the scoreboard. When something comes due you get one chat line. When you join SkyBlock, one message sums up every greenhouse.",
						TourScreen::drawComingUp, null, null),
				new Page("All greenhouses",
						"Every greenhouse you've visited on one page, counted forward while you're away. Click one to see it from above, every plant with its stage and water.",
						"/ght plots. Green is ready to harvest, grey is an ingredient that stays to grow others, red decays soon, blue needs water, yellow is growing, purple is chorus.",
						TourScreen::drawPlots, "Open /ght plots", () -> new PlotsScreen(null)),
				new Page("Chorus and break protection",
						"How likely a teleporting Chorus Fruit lands on one of your plants next tick, and which ones to break first so it can't.",
						"Breaking is blocked while it would be a mistake, like during the pest debuff. Hold Left Alt to break anyway.",
						TourScreen::drawChorus, null, null),
				new Page("Switching layouts",
						"Pasted a new layout with Skyblocker? The hologram panel lists what's left: what to take out, which ground to fix, what to plant.",
						"A small \"next\" floats over the one cell to do next. With a flow tracked, the panel also shows the plot's step and what it takes to finish it.",
						TourScreen::drawSwitch, null, null),
				new Page("Gear check",
						"A small box checks your pet, armor and equipment, and names the best hoe for what you're looking at.",
						"It shows in the Garden. Turn it on or off under Settings, Gear check.",
						TourScreen::drawGear, null, null),
				new Page("Make it yours",
						"Three themes, every HUD movable, and a lot of switches. And if you like it loud: the meme montage for big drops.",
						"/ght settings for everything, /ght hud to move the HUDs (R puts one back), /ght whatsnew after an update, /ght tour for this tour again.",
						TourScreen::drawSettings, "Open settings", () -> new SettingsScreen(null)));
	}

	@Override
	protected void draw(Gfx g, int mx, int my, float delta) {
		hits.begin();
		Painter p = new Painter(g, hits, mx, my);
		Theme t = p.t;
		p.backdrop(width, height);
		int w = Math.min(520, width - 24), h = Math.min(300, height - 24);
		int x0 = (width - w) / 2, x1 = x0 + w, y0 = (height - h) / 2, y1 = y0 + h;
		if (t.hasFrame) p.frame(x0 - 8, y0 - 8, x1 + 8, y1 + 8);
		p.panel(t.panel, x0, y0, x1, y1);
		Page pg = pages.get(page);
		p.title("TOUR", x0 + 10, y0 + 8);
		p.rightText((page + 1) + " / " + pages.size(), x1 - 10, y0 + 8, t.textFaint);
		g.fill(x0 + 6, y0 + 23, x1 - 6, y0 + 24, Painter.alpha(t.chipBorder, 0x80));

		// The example on the left, the words on the right
		int ex = x0 + 12, ey = y0 + 34, ew = Math.min(220, w / 2 - 10), eh = y1 - 40 - ey;
		g.fill(ex, ey, ex + ew, ey + eh, 0xFF0E1116);
		g.fill(ex, ey, ex + ew, ey + 1, Painter.alpha(t.chipBorder, 0xA0));
		g.fill(ex, ey + eh - 1, ex + ew, ey + eh, Painter.alpha(t.chipBorder, 0xA0));
		g.scissor(ex, ey, ex + ew, ey + eh);
		pg.example().draw(g, t, ex, ey, ew, eh);
		g.endScissor();
		g.text("example", ex + ew - g.width("example") - 4, ey + eh - 10, 0xFF5A6270, false);

		int tx = ex + ew + 14, tw = x1 - 12 - tx, ty = ey;
		for (FormattedCharSequence l : g.wrap(pg.title(), tw)) {
			g.text(l, tx, ty, t.heading, t.textShadow);
			ty += 11;
		}
		ty += 5;
		for (FormattedCharSequence l : g.wrap(pg.text(), tw)) {
			g.text(l, tx, ty, t.text, false);
			ty += 10;
		}
		ty += 6;
		g.text(t.label("How"), tx, ty, t.hudAccent, false);
		ty += 11;
		for (FormattedCharSequence l : g.wrap(pg.how(), tw)) {
			g.text(l, tx, ty, t.textSecondary, false);
			ty += 10;
		}
		if (pg.tryLabel() != null) {
			ty += 6;
			p.button(tx, ty, 0, pg.tryLabel(), t.accentBoard, false, true, () -> Platform.setScreen(pg.tryIt().get()), null);
		}

		// Dots, then Back / Next / Close
		int dots = pages.size() * 8, dx = (x0 + x1 - dots) / 2, dy = y1 - 16;
		for (int i = 0; i < pages.size(); i++) {
			int c = i == page ? (t.accentPrimary | 0xFF000000) : 0xFF3A414C;
			g.fill(dx + i * 8, dy, dx + i * 8 + 5, dy + 5, c);
			final int to = i;
			hits.add(dx + i * 8 - 1, dy - 2, 7, 9, () -> page = to, null);
		}
		p.button(x0 + 10, y1 - 22, 50, "Back", t.accentPlots, false, page > 0, () -> page--, null);
		boolean last = page == pages.size() - 1;
		int nw = Math.max(50, g.width(t.chipLabel(last ? "Done" : "Next")) + 12);
		p.button(x1 - 10 - nw, y1 - 22, nw, last ? "Done" : "Next", t.accentPrimary, true, true, () -> {
			if (last) onClose();
			else page++;
		}, null);
		if (!last) {
			int sw = g.width(t.chipLabel("Skip")) + 12;
			p.button(x1 - 16 - nw - sw, y1 - 22, sw, "Skip", t.accentPlots, false, true, this::onClose, null);
		}
	}

	/** The next page (also for the screenshot test). */
	public void next() {
		if (page < pages.size() - 1) page++;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		return button == 0 && hits.click(x, y);
	}

	@Override
	protected boolean key(int keyCode) {
		if (keyCode == 262 && page < pages.size() - 1) page++; // right arrow
		else if (keyCode == 263 && page > 0) page--; // left arrow
		else return false;
		return true;
	}

	@Override
	public void onClose() {
		Platform.setScreen(parent);
	}

	// ---- Examples (made-up numbers, drawn like the real thing) ----------------------------------------------------

	private static final int GROW = 0xFFE8C547, GROWN = 0xFF4CD964, WATER = 0xFFE04848, CHORUS = 0xFFB27BE8, PLACED = 0xFF8C8C8C;

	/** A 10x10 plot from above. */
	private static void grid(Gfx g, int x, int y, int cell, String pattern) {
		for (int z = 0; z < 10; z++) {
			for (int c = 0; c < 10; c++) {
				char ch = pattern.charAt((z * 10 + c) % pattern.length());
				int col = switch (ch) {
					case 'g' -> GROW;
					case 'G' -> GROWN;
					case 'w' -> WATER;
					case 'c' -> CHORUS;
					case 'p' -> PLACED;
					default -> 0xFF1A1D22;
				};
				g.fill(x + c * cell, y + z * cell, x + (c + 1) * cell - 1, y + (z + 1) * cell - 1, col);
			}
		}
	}

	private static final String PATTERN = "gGpg.gGpg.cg.GgcgG.wpGg.gG.gGcg.Gg.pgGw.gGgc.gpG.Gg.gcGg.wgG.pGg.gcgG.gpGgw.Gg.gcGgp.gGg.c";

	/** A HUD box like the real ones: a title, then label / value lines. */
	private static int hud(Gfx g, Theme t, int x, int y, int w, String title, String[][] lines) {
		int h = 4 + 10 + lines.length * 10 + 3;
		g.fill(x, y, x + w, y + h, t.hudFill);
		g.fill(x, y, x + 2, y + h, t.hudAccent);
		g.text(t.label(title), x + 6, y + 4, t.hudAccent, false);
		int ly = y + 14;
		for (String[] l : lines) {
			g.text(l[0], x + 6, ly, t.textSecondary, false);
			int c = l.length > 2 ? Integer.parseUnsignedInt(l[2], 16) : t.text;
			g.text(l[1], x + w - 6 - g.width(l[1]), ly, c, false);
			ly += 10;
		}
		return h;
	}

	private static void small(Gfx g, String text, int cx, int y, int colour) {
		g.push();
		g.translate(cx - g.width(text) * 0.3f, y);
		g.scale(0.6f);
		g.text(text, 0, 0, colour, true);
		g.pop();
	}

	private static void drawGreenhouse(Gfx g, Theme t, int x, int y, int w, int h) {
		int cell = Math.min((w - 20) / 10, (h - 30) / 10);
		int gx = x + (w - cell * 10) / 2, gy = y + 10;
		grid(g, gx, gy, cell, PATTERN);
		small(g, "37/120", gx + cell * 3 + cell / 2, gy + cell * 2 + 2, 0xFFFFFF55);
		small(g, "Water 45%", gx + cell * 6 + cell / 2, gy + cell * 5 + 2, 0xFF8BE08B);
	}

	private static void drawFlows(Gfx g, Theme t, int x, int y, int w, int h) {
		String[][] rows = {{"1", "Ironman Chorus + Jellybean", "36.9M"}, {"2", "Glasscorn Rush", "28.4M"}, {"3", "Duskbloom Loop", "21.0M"},
				{"4", "Chloronite Starter", "12.7M"}, {"5", "Lonelily Easy", "8.2M"}};
		int ry = y + 10;
		for (int i = 0; i < rows.length; i++) {
			g.fill(x + 8, ry, x + w - 8, ry + 18, i == 0 ? Painter.alpha(t.accentPrimary, 0x40) : (i % 2 == 0 ? 0xFF161A20 : 0xFF12151A));
			g.text(rows[i][0], x + 12, ry + 5, t.textFaint, false);
			g.text(g.clip(rows[i][1], w - 80), x + 24, ry + 5, t.text, false);
			g.text(rows[i][2] + "/d", x + w - 12 - g.width(rows[i][2] + "/d"), ry + 5, t.coins, false);
			ry += 20;
		}
	}

	private static void drawPlant(Gfx g, Theme t, int x, int y, int w, int h) {
		int base = y + h - 30;
		// Soil row
		for (int i = 0; i < 5; i++) g.fill(x + 14 + i * 40, base, x + 14 + i * 40 + 36, base + 10, i == 2 ? 0xFFC9A66B : 0xFF7A5A3A);
		// A growing plant: stem and head
		int px = x + 14 + 40 + 12;
		g.fill(px + 4, base - 40, px + 8, base, 0xFF3E8E3A);
		g.fill(px - 2, base - 52, px + 14, base - 38, 0xFF5EBF4E);
		small(g, "37/120", px + 6, base - 64, 0xFFFFFF55);
		// A fully grown one with the green outline
		int qx = x + 14 + 120 + 6;
		g.fill(qx + 6, base - 46, qx + 10, base, 0xFF3E8E3A);
		g.fill(qx, base - 60, qx + 16, base - 44, 0xFFB04ED8);
		int ox0 = qx - 4, oy0 = base - 64, ox1 = qx + 20, oy1 = base;
		g.fill(ox0, oy0, ox1, oy0 + 1, GROWN);
		g.fill(ox0, oy1 - 1, ox1, oy1, GROWN);
		g.fill(ox0, oy0, ox0 + 1, oy1, GROWN);
		g.fill(ox1 - 1, oy0, ox1, oy1, GROWN);
		g.text("fully grown", qx - 18, base + 14, GROWN, false);
		g.text("growing", px - 10, base + 14, GROW, false);
	}

	private static void drawWater(Gfx g, Theme t, int x, int y, int w, int h) {
		int bx = x + 12, bw = w - 24, by = y + 20;
		for (int i = 0; i < bw; i++) {
			double level = -100 + 200.0 * i / (bw - 1);
			g.fill(bx + i, by, bx + i + 1, by + 14, 0xFF000000 | WaterModel.colour(level));
		}
		g.text("-100%", bx, by + 18, t.textFaint, false);
		g.text("0%", bx + bw / 2 - 6, by + 18, t.textFaint, false);
		g.text("100%", bx + bw - g.width("100%"), by + 18, t.textFaint, false);
		int py = by + 44;
		g.fill(x + 30, py + 30, x + 80, py + 36, 0xFF000000 | WaterModel.colour(45));
		g.fill(x + 50, py + 6, x + 56, py + 30, 0xFF3E8E3A);
		small(g, "Water 45% · needs water in 3h", x + 55, py - 6, 0xFF000000 | WaterModel.colour(45));
		g.fill(x + 120, py + 30, x + 170, py + 36, 0xFF000000 | WaterModel.colour(-70));
		g.fill(x + 140, py + 12, x + 146, py + 30, 0xFF3E8E3A);
		small(g, "Water -70%", x + 145, py + 2, 0xFF000000 | WaterModel.colour(-70));
	}

	private static void drawTracker(Gfx g, Theme t, int x, int y, int w, int h) {
		hud(g, t, x + 10, y + 12, w - 20, "Greenhouse · Chorus + Jellybean", new String[][] {{"Next stage", "19m 31s"}, {"Next harvest (every 6)", "READY", "FF4CD964"},
				{"Today", "10.3M"}, {"Per day (7d)", "14.6M"}, {"SkyShards expects", "36.9M/d"}});
	}

	private static void drawComingUp(Gfx g, Theme t, int x, int y, int w, int h) {
		hud(g, t, x + 10, y + 12, w - 20, "Coming up", new String[][] {{"now", "12× Lonelily fully grown", "FF4CD964"}, {"3h 12m", "2× Jellybean needs water", "FF5AB4FF"},
				{"1d 4h", "Chloronite may decay", "FFFF5C5C"}});
		int my = y + 70;
		g.text("[Greenhouse Tool] Your greenhouses:", x + 10, my, 0xFF3BA55C, false);
		g.text(" Plot 4: 12 ready to harvest · 3 need water", x + 10, my + 10, 0xFF55FFFF, false);
		g.text(" Plot 9: 31 ready to harvest", x + 10, my + 20, 0xFF55FFFF, false);
	}

	private static void drawPlots(Gfx g, Theme t, int x, int y, int w, int h) {
		int cell = 6;
		for (int i = 0; i < 2; i++) {
			int cy = y + 10 + i * 72;
			g.fill(x + 8, cy - 3, x + w - 8, cy + 64, i == 0 ? 0xFF161A20 : 0xFF12151A);
			grid(g, x + 12, cy, cell, i == 0 ? PATTERN : PATTERN.substring(17) + PATTERN.substring(0, 17));
			g.text(i == 0 ? "Plot 4" : "Plot 12", x + 80, cy + 2, t.heading, false);
			g.text(i == 0 ? "38 growing · 31 ready" : "12 growing · 55 ready", x + 80, cy + 14, t.textSecondary, false);
			g.text(i == 0 ? "Chorus 0.0% · 19 growing" : "2d 12h  Sunflower may decay", x + 80, cy + 26, i == 0 ? GROWN : t.text, false);
		}
	}

	private static void drawChorus(Gfx g, Theme t, int x, int y, int w, int h) {
		hud(g, t, x + 10, y + 12, w - 20, "Greenhouse", new String[][] {{"Chorus risk", "0.0% · 15 grow, 38 free", "FF4CD964"}, {"Chorus risk", "4.2% · take 2", "FFE04848"}});
		int my = y + 62;
		for (FormattedCharSequence l : g.wrap("[Greenhouse Tool] Not breaking this: pest debuff (hold Left Alt to break anyway)", w - 20)) {
			g.text(l, x + 10, my, 0xFFFF5555, false);
			my += 10;
		}
	}

	private static void drawSwitch(Gfx g, Theme t, int x, int y, int w, int h) {
		hud(g, t, x + 10, y + 12, w - 20, "Hologram · new layout", new String[][] {{"Place:", "3 sand, 2 dirt"}, {"Switch:", "take out 4 · plant 12"},
				{"Next:", "take out Wheat (row 2, col 4)", "FFFFFFFF"}});
		small(g, "next: take out Wheat", x + w / 2, y + 80, 0xFFFFFFFF);
		g.fill(x + w / 2 - 8, y + 90, x + w / 2 + 8, y + 106, 0xFFC9B04A);
	}

	private static void drawGear(Gfx g, Theme t, int x, int y, int w, int h) {
		hud(g, t, x + 10, y + 12, w - 20, "Gear check", new String[][] {{"Pet", "Rose Dragon"}, {"Armor", "Helianthus 4/4", "FF4CD964"},
				{"Equipment", "Rooted 3/3", "FF4CD964"}, {"Hoe", "use Glasscorn hoe", "FFE8C547"}});
	}

	private static void drawSettings(Gfx g, Theme t, int x, int y, int w, int h) {
		String[] topics = {"General", "HUDs", "Harvest tracker", "Plant timers", "Chorus & protection", "Gear check", "Memes"};
		int ty = y + 10;
		for (int i = 0; i < topics.length; i++) {
			g.fill(x + 10, ty, x + w / 2, ty + 14, i == 1 ? Painter.alpha(t.accentPrimary, 0x40) : 0xFF14171C);
			g.text(topics[i], x + 14, ty + 3, i == 1 ? t.heading : t.textSecondary, false);
			ty += 16;
		}
		g.text("ON", x + w - 30, y + 14, GROWN, false);
		g.text("OFF", x + w - 32, y + 30, t.textFaint, false);
	}
}
