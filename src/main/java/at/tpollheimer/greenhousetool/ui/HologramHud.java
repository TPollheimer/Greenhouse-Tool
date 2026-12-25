package at.tpollheimer.greenhousetool.ui;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;

import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.integration.GroundPreview;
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
		int[] place = HudPlaces.of(g, "hologram", cfg.holoX, cfg.holoY);
		draw(g, HITS, place[0], place[1], mx, my, chat);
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
		int ly = by + 18;
		var missing = GroundPreview.missing();
		if (!missing.isEmpty()) {
			// Which ground blocks still need placing, in the colours the preview draws them in
			int lx = x + PAD;
			g.text("Place:", lx, ly, t.textSecondary, t.textShadow);
			lx += g.width("Place:") + 4;
			for (var e : missing.entrySet()) {
				GroundPreview.Ground gr = GroundPreview.GROUNDS.get(e.getKey());
				if (gr == null) continue;
				String label = e.getValue() + " " + gr.label();
				if (lx + 7 + g.width(label) > x + w - PAD) break;
				g.fill(lx, ly + 1, lx + 5, ly + 6, gr.argb());
				lx += 7;
				g.text(label, lx, ly, t.text, t.textShadow);
				lx += g.width(label) + 6;
			}
			ly += 10;
		}
		// Step-by-step switch to the pasted layout (same grids as Skyblocker's red frames, so they always agree)
		for (Object[] line : switchLines()) {
			g.text(g.clip((String) line[0], w - 2 * PAD), x + PAD, ly, (Integer) line[1] == 1 ? t.good : (Integer) line[1] == 2 ? t.text : t.textSecondary, t.textShadow);
			ly += 10;
		}
		// Following the flow on this plot: the step, how well the plot fits it, and its way out
		for (Object[] line : flowLines()) {
			int kind = (Integer) line[1];
			int colour = switch (kind) {
				case 1 -> t.good;
				case 2 -> t.text;
				case 3 -> t.warn;
				case 4 -> t.textFaint;
				default -> t.textSecondary;
			};
			// Long exits wrap onto a second line instead of being cut off
			for (var part : g.wrap((String) line[0], w - 2 * PAD)) {
				g.text(part, x + PAD, ly, colour, t.textShadow);
				ly += 10;
			}
		}
		if (!clickable) g.text(g.clip("Open chat (T) to click", w - 2 * PAD), x + PAD, ly, t.textFaint, false);
		return size;
	}

	/** {text, 0 = plain / 1 = done / 2 = next step} lines of the layout switch, or none. */
	private static List<Object[]> switchLines() {
		var plan = at.tpollheimer.greenhousetool.integration.LayoutSwitch.plan();
		if (plan == null) return List.of();
		if (plan.done()) return List.<Object[]>of(new Object[] {"✔ Plot matches the layout", 1});
		List<Object[]> out = new ArrayList<>();
		int plants = 0;
		for (int n : plan.plants().values()) plants += n;
		StringBuilder todo = new StringBuilder("Switch:");
		if (!plan.removes().isEmpty()) todo.append(" take out ").append(plan.removes().size()).append(" ·");
		// (ground blocks: the "Place:" line above already counts them)
		if (plants > 0) todo.append(" plant ").append(plants).append(" ·");
		if (todo.length() > "Switch:".length()) out.add(new Object[] {todo.substring(0, todo.length() - 2), 0});
		String next;
		if (plan.next() != null) {
			var s = plan.next();
			next = "Next: " + (s.remove() ? "take out " : "plant ") + s.crop() + " (" + s.where() + ")";
		} else if (plan.soilNext()) {
			next = "Next: fix the coloured ground blocks";
		} else {
			next = null;
		}
		if (next != null) out.add(new Object[] {next, 2});
		return out;
	}

	/** {text, 0 = plain / 1 = good / 2 = heading / 3 = to do / 4 = faint} lines about the followed flow, or none. */
	static List<Object[]> flowLines() {
		var st = at.tpollheimer.greenhousetool.flow.FlowFollow.status();
		if (st == null) return List.of();
		List<Object[]> out = new ArrayList<>();
		if (st.problem() != null) {
			out.add(new Object[] {"Flow: " + st.problem(), 4});
			return out;
		}
		out.add(new Object[] {"Flow: " + (st.plotCount() > 1 ? "plot " + st.plotId() + " · " : "") + "step " + (st.step() + 1) + "/" + st.stepCount() + " · " + st.stepTitle(), 2});
		var m = st.match();
		if (m != null) {
			String targets = m.targets() > 0 ? " · " + m.filled() + "/" + m.targets() + " spots filled" : "";
			if (m.matches()) {
				out.add(new Object[] {"✔ Plot fits this step" + targets, 1});
			} else {
				StringBuilder b = new StringBuilder("Fits " + Math.round(m.score() * 100) + " %:");
				if (!m.missing().isEmpty()) {
					b.append(" plant");
					for (var e : m.missing().entrySet()) b.append(' ').append(e.getValue()).append(' ').append(at.tpollheimer.greenhousetool.data.GameData.name(e.getKey())).append(',');
					b.setLength(b.length() - 1);
				}
				if (!m.inTheWay().isEmpty()) b.append(m.missing().isEmpty() ? "" : " ·").append(" take out ").append(m.inTheWay().size());
				out.add(new Object[] {b.toString(), 3});
			}
		}
		boolean unknown = false;
		int shown = 0;
		for (var e : st.exits()) {
			if (shown++ == 3) break;
			String mark = switch (e.state()) {
				case TRUE -> "✔ ";
				case FALSE -> "· ";
				case UNKNOWN -> "? ";
			};
			if (e.state() == at.tpollheimer.greenhousetool.flow.FlowConditions.Tri.UNKNOWN) unknown = true;
			String text = e.text().startsWith("When ") ? e.text().substring(5) : e.text();
			out.add(new Object[] {mark + text + (e.progress().isEmpty() ? "" : " (" + e.progress() + ")"),
					e.state() == at.tpollheimer.greenhousetool.flow.FlowConditions.Tri.TRUE ? 1 : e.state() == at.tpollheimer.greenhousetool.flow.FlowConditions.Tri.UNKNOWN ? 3 : 0});
		}
		if (unknown) out.add(new Object[] {"? = the mod can't see it: check, then ▶", 4});
		if (st.note() != null && !st.note().isBlank()) out.add(new Object[] {"Note: " + st.note(), 4});
		return out;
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
		var missing = GroundPreview.missing();
		if (!missing.isEmpty()) {
			int lw = g.width("Place:") + 4;
			for (var e : missing.entrySet()) {
				GroundPreview.Ground gr = GroundPreview.GROUNDS.get(e.getKey());
				if (gr != null) lw += 7 + g.width(e.getValue() + " " + gr.label()) + 6;
			}
			w = Math.max(w, Math.min(260, lw));
		}
		List<Object[]> steps = switchLines();
		for (Object[] line : steps) w = Math.max(w, Math.min(260, g.width((String) line[0])));
		List<Object[]> following = flowLines();
		for (Object[] line : following) w = Math.max(w, Math.min(260, g.width((String) line[0])));
		int flowRows = 0;
		for (Object[] line : following) flowRows += Math.max(1, g.wrap((String) line[0], w).size());
		return new int[] {w + 2 * PAD, 27 + 15 + 4 + (hint ? 10 : 0) + (missing.isEmpty() ? 0 : 10) + steps.size() * 10 + flowRows * 10};
	}

	private static int buttonWidth(Gfx g, Theme t, String label, int min) {
		return Math.max(min, g.width(t.chipLabel(label)) + 12);
	}
}
