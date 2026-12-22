package at.tpollheimer.greenhousetool.ui;

import java.util.List;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import at.tpollheimer.greenhousetool.compat.BaseScreen;
import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.theme.Theme;
import at.tpollheimer.greenhousetool.tracker.TrackerHud;

/**
 * {@code /ght hud}: drag the tracker HUD and the hologram panel where you want them. Arrow keys nudge the last one
 * touched (Shift: 10 pixels), R puts both back.
 */
public class HudEditScreen extends BaseScreen {
	private static final int SNAP = 6;

	/** One movable box. */
	private abstract static class Box {
		final String name;
		int w = 100, h = 40;

		Box(String name) {
			this.name = name;
		}

		abstract boolean enabled();

		abstract void toggle();

		abstract int x();

		abstract int y();

		abstract void move(int x, int y);

		abstract void reset();

		abstract int[] draw(Gfx g, long now);
	}

	private final Screen parent;
	private final Hits hits = new Hits();
	private final List<Box> boxes;
	private Box dragging, active;
	private int grabX, grabY;

	public HudEditScreen() {
		this(null);
	}

	public HudEditScreen(Screen parent) {
		super(Component.literal("Move the Greenhouse HUDs"));
		this.parent = parent;
		Box tracker = new Box("Tracker HUD") {
			boolean enabled() { return ModConfig.get().hudEnabled; }
			void toggle() { ModConfig.get().hudEnabled = !ModConfig.get().hudEnabled; }
			int x() { return ModConfig.get().hudX; }
			int y() { return ModConfig.get().hudY; }
			void move(int x, int y) { ModConfig.get().hudX = x; ModConfig.get().hudY = y; }
			void reset() { move(4, 40); }
			int[] draw(Gfx g, long now) {
				int[] size = TrackerHud.size(g, now);
				TrackerHud.draw(g, x(), y(), now);
				return size;
			}
		};
		Box hologram = new Box("Hologram panel") {
			boolean enabled() { return ModConfig.get().holoPanel; }
			void toggle() { ModConfig.get().holoPanel = !ModConfig.get().holoPanel; }
			int x() { return ModConfig.get().holoX; }
			int y() { return ModConfig.get().holoY; }
			void move(int x, int y) { ModConfig.get().holoX = x; ModConfig.get().holoY = y; }
			void reset() { move(4, 112); }
			int[] draw(Gfx g, long now) {
				// Its buttons don't react here: this screen is for moving it
				return HologramHud.draw(g, new Hits(), x(), y(), -1000, -1000, false);
			}
		};
		Box gear = new Box("Gear check") {
			boolean enabled() { return ModConfig.get().gearCheck && ModConfig.get().gearHud; }
			void toggle() { ModConfig.get().gearHud = !ModConfig.get().gearHud; }
			int x() { return ModConfig.get().gearX; }
			int y() { return ModConfig.get().gearY; }
			void move(int x, int y) { ModConfig.get().gearX = x; ModConfig.get().gearY = y; }
			void reset() { move(4, 176); }
			int[] draw(Gfx g, long now) { return GearHud.draw(g, x(), y()); }
		};
		Box coming = new Box("Coming up") {
			boolean enabled() { return ModConfig.get().comingUp; }
			void toggle() { ModConfig.get().comingUp = !ModConfig.get().comingUp; }
			int x() { return ModConfig.get().comingX >= 0 ? ModConfig.get().comingX : ComingUpHud.lastAt[0] >= 0 ? ComingUpHud.lastAt[0] : width - 160; }
			int y() { return ModConfig.get().comingY >= 0 ? ModConfig.get().comingY : ComingUpHud.lastAt[1]; }
			void move(int x, int y) { ModConfig.get().comingX = x; ModConfig.get().comingY = y; }
			void reset() { move(-1, -1); } // back beside the scoreboard
			int[] draw(Gfx g, long now) {
				int[] size = ComingUpHud.size(g);
				int[] at = ComingUpHud.position(g, size);
				ComingUpHud.draw(g, at[0], at[1], now);
				return size;
			}
		};
		boxes = List.of(tracker, hologram, gear, coming);
		active = tracker;
	}

	@Override
	protected void draw(Gfx g, int mx, int my, float delta) {
		hits.begin();
		Painter p = new Painter(g, hits, mx, my);
		Theme t = p.t;
		long now = System.currentTimeMillis();

		boolean snappedX = false, snappedY = false;
		if (dragging != null) {
			int x = mx - grabX, y = my - grabY;
			int cx = (width - dragging.w) / 2, cy = (height - dragging.h) / 2;
			if (Math.abs(x - cx) <= SNAP) { x = cx; snappedX = true; }
			if (Math.abs(y - cy) <= SNAP) { y = cy; snappedY = true; }
			if (x <= SNAP) x = 0;
			if (y <= SNAP) y = 0;
			if (x + dragging.w >= width - SNAP) x = width - dragging.w;
			if (y + dragging.h >= height - SNAP) y = height - dragging.h;
			// Line up with the other box: same left edge, or stacked just above/below it
			for (Box o : boxes) {
				if (o == dragging || !o.enabled()) continue;
				if (Math.abs(x - o.x()) <= SNAP) x = o.x();
				if (Math.abs(y - (o.y() + o.h + 4)) <= SNAP) y = o.y() + o.h + 4;
				if (Math.abs(y + dragging.h + 4 - o.y()) <= SNAP) y = o.y() - dragging.h - 4;
			}
			dragging.move(x, y);
		}
		int guide = Painter.alpha(t.accentPrimary, 0x90);
		if (snappedX) g.fill(width / 2, 0, width / 2 + 1, height, guide);
		if (snappedY) g.fill(0, height / 2, width, height / 2 + 1, guide);

		for (Box b : boxes) {
			if (!b.enabled()) continue;
			int[] size = b.draw(g, now);
			b.w = size[0];
			b.h = size[1];
			clamp(b);
			boolean over = dragging == null && p.hover(b.x(), b.y(), b.w, b.h);
			int outline = dragging == b || over ? t.accentPrimary : b == active ? Painter.alpha(t.accentPrimary, 0xA0) : Painter.alpha(t.text, 0x70);
			p.border(b.x() - 2, b.y() - 2, b.x() + b.w + 2, b.y() + b.h + 2, outline);
		}

		helpBox(g, p, t);
	}

	private void helpBox(Gfx g, Painter p, Theme t) {
		String line1 = "Drag the boxes with the mouse. Arrow keys nudge";
		String line2 = "the last one (Shift: 10). R resets, Esc saves.";
		int chipsW = 0;
		for (Box b : boxes) chipsW += g.width(t.chipLabel(b.name)) + 8 + 3;
		chipsW += g.width(t.chipLabel("Reset")) + 8;
		int doneW = Math.max(40, g.width(t.chipLabel("Done")) + 12);
		int pw = Math.max(Math.max(g.width(line1), g.width(line2)), chipsW + 6 + doneW) + 16, ph = 62;
		int px = (width - pw) / 2, py = (height - ph) / 2;
		for (Box b : boxes) {
			if (b.enabled() && b.x() < px + pw && b.x() + b.w > px && b.y() < py + ph && b.y() + b.h > py) {
				py = b.y() + b.h / 2 < height / 2 ? height - ph - 24 : 24;
			}
		}
		p.panel(t.panel, px, py, px + pw, py + ph);
		p.title("MOVE HUDS", px + 8, py + 6);
		p.rightText(active.name + "  " + active.x() + ", " + active.y(), px + pw - 8, py + 6, t.textFaint);
		g.text(line1, px + 8, py + 20, t.textSecondary, false);
		g.text(line2, px + 8, py + 30, t.textSecondary, false);
		int bx = px + 8, by = py + ph - 16;
		for (Box b : boxes) bx += p.chip(bx, by, b.name, b.enabled(), t.accentBoard, b::toggle) + 3;
		p.chip(bx, by, "Reset", false, t.accentDanger, () -> boxes.forEach(Box::reset));
		p.button(px + pw - 8 - doneW, by - 2, doneW, "Done", t.accentPrimary, true, true, this::onClose, null);
	}

	private void clamp(Box b) {
		int x = Math.max(0, Math.min(b.x(), width - b.w)), y = Math.max(0, Math.min(b.y(), height - b.h));
		if (x != b.x() || y != b.y()) b.move(x, y); // only when it's really off screen (keeps "beside the scoreboard" until moved)
	}

	@Override
	protected boolean click(double x, double y, int button) {
		if (button != 0) return false;
		if (hits.click(x, y)) return true;
		for (int i = boxes.size() - 1; i >= 0; i--) {
			Box b = boxes.get(i);
			if (b.enabled() && x >= b.x() && x < b.x() + b.w && y >= b.y() && y < b.y() + b.h) {
				dragging = active = b;
				grabX = (int) x - b.x();
				grabY = (int) y - b.y();
				return true;
			}
		}
		return false;
	}

	@Override
	protected boolean release(double x, double y, int button) {
		if (button == 0 && dragging != null) {
			dragging = null;
			return true;
		}
		return false;
	}

	@Override
	protected boolean key(int keyCode, boolean shift) {
		int step = shift ? 10 : 1;
		Box b = active;
		if (keyCode == KEY_LEFT) b.move(b.x() - step, b.y());
		else if (keyCode == KEY_RIGHT) b.move(b.x() + step, b.y());
		else if (keyCode == KEY_UP) b.move(b.x(), b.y() - step);
		else if (keyCode == KEY_DOWN) b.move(b.x(), b.y() + step);
		else if (keyCode == KEY_R) boxes.forEach(Box::reset);
		else if (keyCode == KEY_ENTER) onClose();
		else return false;
		clamp(b);
		return true;
	}

	@Override
	public void onClose() {
		Platform.setScreen(parent);
	}

	@Override
	public void removed() {
		ModConfig.save();
		super.removed();
	}
}
