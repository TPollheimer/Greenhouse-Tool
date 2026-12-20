package at.tpollheimer.greenhousetool.ui;

import net.minecraft.client.Minecraft;

import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.integration.Hologram;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;
import at.tpollheimer.greenhousetool.theme.Theme;
import at.tpollheimer.greenhousetool.theme.Themes;

/**
 * On-screen hologram controls: which layout is on the plot, plus rotate / mirror / previous / next / show-hide
 * buttons. While playing the mouse belongs to the game, so the buttons are clicked with chat open (T).
 */
public final class HologramHud {
	private static final Hits HITS = new Hits();
	private static final int PAD = 6, BTN_GAP = 2, GROUP_GAP = 6;

	private HologramHud() {
	}

	/** Whether the panel is on screen right now (outside the HUD editor). */
	public static boolean visible() {
		ModConfig cfg = ModConfig.get();
		if (!cfg.holoPanel || Minecraft.getInstance().player == null) return false;
		if (cfg.holoOnlyInGarden && !SkyblockerBridge.isInGarden()) return false;
		if (Platform.screen() instanceof HudEditScreen) return false;
		return Hologram.hasFlow() || cfg.activeFlowId != null;
	}

	public static void render(Gfx g) {
		HITS.begin();
		if (!visible()) return;
		boolean chat = Platform.chatOpen();
		int mx = -1000, my = -1000;
		if (chat) {
			double[] m = Platform.mouseGui();
			mx = (int) m[0];
			my = (int) m[1];
		}
		ModConfig cfg = ModConfig.get();
		draw(g, HITS, cfg.holoX, cfg.holoY, mx, my, chat);
	}

	/** A left click with chat open; true if it hit one of the panel's buttons. */
	public static boolean click(double x, double y) {
		return visible() && HITS.click(x, y);
	}

	/** Width and height the panel has right now. */
	public static int[] size(Gfx g) {
		return layout(g, Themes.current());
	}

	/** Draws the panel at x/y; buttons go into {@code hits}. Returns {width, height}. */
	public static int[] draw(Gfx g, Hits hits, int x, int y, int mx, int my, boolean clickable) {
		Theme t = Themes.current();
		int[] size = layout(g, t);
		int w = size[0], h = size[1];
		g.fill(x, y, x + w, y + h, t.hudFill);
		g.fill(x, y, x + w, y + 1, t.hudBorder);
		g.fill(x, y + h - 1, x + w, y + h, t.hudBorder);
		g.fill(x + w - 1, y, x + w, y + h, t.hudBorder);
		g.fill(x, y, x + 2, y + h, t.hudAccent);

		ModConfig cfg = ModConfig.get();
		String title = t.label("Hologram");
		g.text(title, x + PAD, y + 4, t.hudAccent, t.textShadow);
		String flow = Hologram.hasFlow() ? Hologram.flowTitle() : cfg.activeFlowTitle == null ? "" : cfg.activeFlowTitle;
		if (!flow.isEmpty()) {
			int fx = x + PAD + g.width(title) + 6;
			g.text(g.clip(flow, x + w - PAD - fx), fx, y + 4, t.textSecondary, t.textShadow);
		}
		String state = !Hologram.hasFlow() ? "Not on the plot yet" : (Hologram.shown() ? "" : "Hidden · ") + Hologram.describe();
		g.text(g.clip(state, w - 2 * PAD), x + PAD, y + 15, Hologram.shown() ? t.good : t.textFaint, t.textShadow);

		Painter p = new Painter(g, hits, mx, my);
		boolean on = Hologram.shown();
		int bx = x + PAD, by = y + 27;
		bx += p.iconButton(bx, by, Painter.ICON_ROTATE_LEFT, on, () -> Hologram.rotate(true), null) + BTN_GAP;
		bx += p.iconButton(bx, by, Painter.ICON_ROTATE_RIGHT, on, () -> Hologram.rotate(false), null) + BTN_GAP;
		bx += p.iconButton(bx, by, Painter.ICON_MIRROR, on, Hologram::mirror, null) + GROUP_GAP;
		bx += p.button(bx, by, 16, "◀", t.text, false, true, () -> Hologram.cycle(-1), null) + BTN_GAP;
		bx += p.button(bx, by, 16, "▶", t.text, false, true, () -> Hologram.cycle(1), null) + GROUP_GAP;
		p.button(bx, by, 36, on ? "Hide" : "Show", t.accentPrimary, !on, true, Hologram::toggle, null);
		if (!clickable) g.text(g.clip("Open chat (T) to click", w - 2 * PAD), x + PAD, by + 18, t.textFaint, false);
		return size;
	}

	private static int[] layout(Gfx g, Theme t) {
		ModConfig cfg = ModConfig.get();
		int buttons = 0;
		buttons += 3 * 16;
		for (String b : new String[] {"◀", "▶"}) buttons += buttonWidth(g, t, b, 16);
		buttons += 3 * BTN_GAP + 2 * GROUP_GAP + Math.max(buttonWidth(g, t, "Hide", 36), buttonWidth(g, t, "Show", 36));
		int w = buttons;
		String flow = Hologram.hasFlow() ? Hologram.flowTitle() : cfg.activeFlowTitle == null ? "" : cfg.activeFlowTitle;
		w = Math.max(w, Math.min(220, g.width(t.label("Hologram")) + 6 + g.width(flow)));
		w = Math.max(w, Math.min(220, g.width((Hologram.shown() ? "" : "Hidden · ") + Hologram.describe())));
		boolean hint = !Platform.chatOpen() || Platform.screen() instanceof HudEditScreen;
		return new int[] {w + 2 * PAD, 27 + 15 + 4 + (hint ? 10 : 0)};
	}

	private static int buttonWidth(Gfx g, Theme t, String label, int min) {
		return Math.max(min, g.width(t.chipLabel(label)) + 12);
	}
}
