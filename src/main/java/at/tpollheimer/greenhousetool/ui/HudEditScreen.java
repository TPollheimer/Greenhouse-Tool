package at.tpollheimer.greenhousetool.ui;

import net.minecraft.network.chat.Component;

import at.tpollheimer.greenhousetool.compat.BaseScreen;
import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.theme.Theme;
import at.tpollheimer.greenhousetool.tracker.TrackerHud;

/** {@code /ght hud}: drag the HUD where you want it. Arrow keys nudge it (Shift: 10 pixels), R puts it back. */
public class HudEditScreen extends BaseScreen {
	private static final int DEFAULT_X = 4, DEFAULT_Y = 40, SNAP = 6;

	private final Hits hits = new Hits();
	private boolean dragging;
	private int grabX, grabY, hudW = 120, hudH = 60;

	public HudEditScreen() {
		super(Component.literal("Move the Greenhouse HUD"));
	}

	@Override
	protected void draw(Gfx g, int mx, int my, float delta) {
		hits.begin();
		Painter p = new Painter(g, hits, mx, my);
		Theme t = p.t;
		ModConfig cfg = ModConfig.get();
		long now = System.currentTimeMillis();
		int[] size = TrackerHud.size(g, now);
		hudW = size[0];
		hudH = size[1];

		boolean snappedX = false, snappedY = false;
		if (dragging) {
			int x = mx - grabX, y = my - grabY;
			// Snap to the screen's edges and centre lines
			int cx = (width - hudW) / 2, cy = (height - hudH) / 2;
			if (Math.abs(x - cx) <= SNAP) { x = cx; snappedX = true; }
			if (Math.abs(y - cy) <= SNAP) { y = cy; snappedY = true; }
			if (x <= SNAP) x = 0;
			if (y <= SNAP) y = 0;
			if (x + hudW >= width - SNAP) x = width - hudW;
			if (y + hudH >= height - SNAP) y = height - hudH;
			cfg.hudX = x;
			cfg.hudY = y;
		}
		clamp();

		int guide = Painter.alpha(t.accentPrimary, 0x90);
		if (snappedX) g.fill(width / 2, 0, width / 2 + 1, height, guide);
		if (snappedY) g.fill(0, height / 2, width, height / 2 + 1, guide);

		TrackerHud.draw(g, cfg.hudX, cfg.hudY, now);
		boolean over = p.hover(cfg.hudX, cfg.hudY, hudW, hudH);
		int outline = dragging || over ? t.accentPrimary : Painter.alpha(t.text, 0x80);
		p.border(cfg.hudX - 2, cfg.hudY - 2, cfg.hudX + hudW + 2, cfg.hudY + hudH + 2, outline);

		// Help box, sized to what's in it: centre of the screen, or out of the HUD's way
		String line1 = "Drag it with the mouse. Arrow keys nudge it";
		String line2 = "(hold Shift for 10). R resets, Esc or Enter saves.";
		String[] chips = {"HUD " + (cfg.hudEnabled ? "on" : "off"), "Garden only", "Hologram", "Reset"};
		int chipsW = 0;
		for (String c : chips) chipsW += g.width(t.chipLabel(c)) + 8 + 3;
		int doneW = Math.max(40, g.width(t.chipLabel("Done")) + 12);
		int pw = Math.max(Math.max(g.width(line1), g.width(line2)), chipsW + 6 + doneW) + 16, ph = 62;
		int px = (width - pw) / 2;
		int py = (height - ph) / 2;
		boolean overlaps = cfg.hudX < px + pw && cfg.hudX + hudW > px && cfg.hudY < py + ph && cfg.hudY + hudH > py;
		if (overlaps) py = cfg.hudY + hudH / 2 < height / 2 ? height - ph - 24 : 24;
		p.panel(t.panel, px, py, px + pw, py + ph);
		p.title("MOVE HUD", px + 8, py + 6);
		p.rightText(cfg.hudX + ", " + cfg.hudY, px + pw - 8, py + 6, t.textFaint);
		g.text(line1, px + 8, py + 20, t.textSecondary, false);
		g.text(line2, px + 8, py + 30, t.textSecondary, false);
		int bx = px + 8, by = py + ph - 16;
		bx += p.chip(bx, by, chips[0], cfg.hudEnabled, t.accentBoard, () -> cfg.hudEnabled = !cfg.hudEnabled) + 3;
		bx += p.chip(bx, by, chips[1], cfg.hudOnlyInGarden, t.accentBoard, () -> cfg.hudOnlyInGarden = !cfg.hudOnlyInGarden) + 3;
		bx += p.chip(bx, by, chips[2], cfg.hudHologram, t.accentBoard, () -> cfg.hudHologram = !cfg.hudHologram) + 3;
		p.chip(bx, by, chips[3], false, t.accentDanger, this::resetPosition);
		p.button(px + pw - 8 - doneW, by - 2, doneW, "Done", t.accentPrimary, true, true, this::onClose, null);
	}

	private void clamp() {
		ModConfig cfg = ModConfig.get();
		cfg.hudX = Math.max(0, Math.min(cfg.hudX, width - hudW));
		cfg.hudY = Math.max(0, Math.min(cfg.hudY, height - hudH));
	}

	private void resetPosition() {
		ModConfig.get().hudX = DEFAULT_X;
		ModConfig.get().hudY = DEFAULT_Y;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		if (button != 0) return false;
		if (hits.click(x, y)) return true;
		ModConfig cfg = ModConfig.get();
		if (x >= cfg.hudX && x < cfg.hudX + hudW && y >= cfg.hudY && y < cfg.hudY + hudH) {
			dragging = true;
			grabX = (int) x - cfg.hudX;
			grabY = (int) y - cfg.hudY;
			return true;
		}
		return false;
	}

	@Override
	protected boolean release(double x, double y, int button) {
		if (button == 0 && dragging) {
			dragging = false;
			return true;
		}
		return false;
	}

	@Override
	protected boolean key(int keyCode, boolean shift) {
		ModConfig cfg = ModConfig.get();
		int step = shift ? 10 : 1;
		if (keyCode == KEY_LEFT) cfg.hudX -= step;
		else if (keyCode == KEY_RIGHT) cfg.hudX += step;
		else if (keyCode == KEY_UP) cfg.hudY -= step;
		else if (keyCode == KEY_DOWN) cfg.hudY += step;
		else if (keyCode == KEY_R) resetPosition();
		else if (keyCode == KEY_ENTER) onClose();
		else return false;
		clamp();
		return true;
	}

	@Override
	public void removed() {
		ModConfig.save();
		super.removed();
	}
}
