package at.tpollheimer.greenhousetool.ui;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import at.tpollheimer.greenhousetool.compat.BaseScreen;
import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.mouse.AimoButtons;
import at.tpollheimer.greenhousetool.mouse.AimoDevice;
import at.tpollheimer.greenhousetool.mouse.AimoSettings;
import at.tpollheimer.greenhousetool.mouse.HidKeys;
import at.tpollheimer.greenhousetool.mouse.KoneAimo;
import at.tpollheimer.greenhousetool.mouse.MouseService;
import at.tpollheimer.greenhousetool.theme.Theme;

/**
 * {@code /ght mouse}: the ROCCAT Kone Aimo's settings, like ROCCAT Swarm, in game (Linux). Changes are made here and
 * only written to the mouse with "Save to mouse"; the mouse keeps them (all apps, no mod needed afterwards).
 */
public class MouseScreen extends BaseScreen {
	/** The command that lets your user open the mouse (a udev rule), shown when permission is missing. */
	public static final String UDEV_COMMAND = "echo 'KERNEL==\"hidraw*\", SUBSYSTEM==\"hidraw\", ATTRS{idVendor}==\"1e7d\", ATTRS{idProduct}==\"2e2c\", TAG+=\"uaccess\"'"
			+ " | sudo tee /etc/udev/rules.d/70-roccat-kone-aimo.rules && sudo udevadm control --reload && sudo udevadm trigger";
	private static final int[] PALETTE = {0xFF0000, 0xFF7F00, 0xFFFF00, 0x7FFF00, 0x00FF00, 0x00FFCC, 0x00AAFF, 0x0000FF, 0x7F00FF, 0xFF00FF,
			0xFF66B2, 0xFFFFFF, 0x000000};

	private enum Tab {
		PERFORMANCE("Performance"), LIGHTING("Lighting"), BUTTONS("Buttons");

		final String label;

		Tab(String label) {
			this.label = label;
		}
	}

	private final Screen parent;
	private final Hits hits = new Hits();
	private Tab tab = Tab.PERFORMANCE;
	private int editing = -1;
	private boolean shiftLayer;
	private MouseService.Profile loadedFrom;
	private AimoSettings settings;
	private AimoButtons buttons;
	/** Slot whose action is being picked, -1 none; capturing: waiting for a key for a shortcut. */
	private int picking = -1;
	private boolean capturing;
	private String captureNote;
	/** "Click again" confirmations: what, and until when. */
	private String confirming;
	private long confirmUntil;
	private boolean copied;

	public MouseScreen(Screen parent) {
		super(Component.literal("Mouse"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		super.init();
		if (MouseService.state() == MouseService.State.IDLE || MouseService.state() == MouseService.State.PROBLEM) MouseService.connect();
	}

	@Override
	protected void draw(Gfx g, int mx, int my, float delta) {
		hits.begin();
		Painter p = new Painter(g, hits, mx, my);
		Theme t = p.t;
		p.backdrop(width, height);
		int w = Math.min(520, width - 24);
		int x0 = (width - w) / 2, x1 = x0 + w, y0 = 14, y1 = height - 14;
		if (t.hasFrame) p.frame(x0 - 8, y0 - 8, x1 + 8, y1 + 8);
		p.panel(t.panel, x0, y0, x1, y1);
		p.title("MOUSE", x0 + 10, y0 + 8);
		p.rightText("ROCCAT Kone Aimo", x1 - 10, y0 + 8, t.textFaint);
		int top = y0 + 26;
		g.fill(x0 + 6, top - 3, x1 - 6, top - 2, Painter.alpha(t.chipBorder, 0x80));
		if (System.currentTimeMillis() > confirmUntil) confirming = null;

		if (MouseService.state() == MouseService.State.PROBLEM || MouseService.activeProfile() < 0) {
			settings = null;
			buttons = null;
			loadedFrom = null;
			editing = -1;
		}
		syncFromService();
		if (settings == null) {
			drawNotReady(p, g, t, x0, top, x1, y1);
		} else {
			int y = top + 4;
			y = drawProfiles(p, t, x0 + 10, y, x1 - 10);
			int tx = x0 + 10;
			for (Tab tb : Tab.values()) tx += p.chip(tx, y, tb.label, tab == tb, t.accentPlots, () -> {
				tab = tb;
				picking = -1;
			}) + 4;
			y += 18;
			switch (tab) {
				case PERFORMANCE -> drawPerformance(p, g, t, x0 + 10, y, x1 - 10);
				case LIGHTING -> drawLighting(p, g, t, x0 + 10, y, x1 - 10);
				case BUTTONS -> drawButtons(p, g, t, x0 + 10, y, x1 - 10);
			}
			drawBottom(p, g, t, x0, y1, x1);
			if (picking >= 0) drawPicker(p, g, t, x0, top, x1, y1);
		}
		if (settings == null) {
			int doneW = Math.max(50, g.width(t.chipLabel("Done")) + 12);
			p.button(x1 - 10 - doneW, y1 - 22, doneW, "Done", t.accentPrimary, true, true, this::onClose, null);
		}
	}

	@Override
	protected void drawOverlay(Gfx g, int mx, int my, float delta) {
		var tip = hits.tooltipAt(mx, my);
		if (tip != null) g.tooltip(tip, mx, my);
	}

	// ---- Not connected ---------------------------------------------------------------------------------------------

	private void drawNotReady(Painter p, Gfx g, Theme t, int x0, int top, int x1, int y1) {
		int x = x0 + 14, y = top + 10, textW = x1 - x0 - 28;
		MouseService.State st = MouseService.state();
		if (st != MouseService.State.PROBLEM) {
			g.text(MouseService.message().isEmpty() ? "Reading the mouse…" : MouseService.message(), x, y, t.textSecondary, false);
			return;
		}
		KoneAimo.Problem.Kind kind = MouseService.problem();
		String head, body;
		switch (kind == null ? KoneAimo.Problem.Kind.FAILED : kind) {
			case NOT_LINUX -> {
				head = "Linux only";
				body = "The mod changes the mouse through Linux's hidraw. On Windows, use ROCCAT Swarm.";
			}
			case NOT_FOUND -> {
				head = "No Kone Aimo found";
				body = "Plug in the ROCCAT Kone Aimo (Remastered / 16K, USB 1e7d:2e2c) and press Try again. Other ROCCAT mice aren't supported yet.";
			}
			case NOT_SUPPORTED -> {
				var f = MouseService.unsupported().isEmpty() ? null : MouseService.unsupported().getFirst();
				head = "Found " + (f == null ? "a ROCCAT / Turtle Beach mouse" : f.name() + " (USB " + f.usbId() + ")") + ": not supported yet";
				body = "Every model stores its settings its own way, and this one's hasn't been published yet, so the mod won't write to it. "
						+ "The details below are read-only (nothing was sent to the mouse); they show which protocol it uses. Copy them and send them over to look into supporting it.";
				if (f != null && f.name().toLowerCase(java.util.Locale.ROOT).contains("kone ii")) {
					body += " Meanwhile, without any app: hold the left, middle and right buttons and the DPI button (DPI+ on the wired Kone II) for 3 seconds to change DPI, polling rate and lighting on the mouse itself (Turtle Beach's driverless setup).";
				}
			}
			case NO_PERMISSION -> {
				head = "Linux needs to let you open the mouse (once)";
				body = "Run this in a terminal one time (it asks for your password; that's sudo, not the game), then unplug the mouse, plug it back in and press Try again:";
			}
			default -> {
				head = "That didn't work";
				body = MouseService.message();
			}
		}
		g.text(head, x, y, t.heading, t.textShadow);
		y += 14;
		for (FormattedCharSequence line : g.wrap(body, textW)) {
			g.text(line, x, y, t.text, false);
			y += 10;
		}
		if (kind == KoneAimo.Problem.Kind.NO_PERMISSION) {
			y += 4;
			g.fill(x - 2, y - 2, x1 - 14, y + 34, Painter.alpha(0x000000, 0x80));
			for (FormattedCharSequence line : g.wrap(UDEV_COMMAND, textW - 4)) {
				g.text(line, x, y, t.good, false);
				y += 10;
			}
			y += 8;
			p.button(x, y, 0, copied ? "Copied ✔" : "Copy the command", t.accentPlots, false, true, () -> {
				Platform.copy(UDEV_COMMAND);
				copied = true;
			}, "It adds a udev rule that lets the logged-in user (you) open this mouse, nothing else");
			y += 22;
		}
		if (kind == KoneAimo.Problem.Kind.NOT_SUPPORTED && !MouseService.unsupported().isEmpty()) {
			var f = MouseService.unsupported().getFirst();
			y += 4;
			for (var i : f.interfaces()) {
				g.text("Interface " + i.number() + " (" + i.node() + ")", x, y, t.textSecondary, false);
				y += 10;
				for (String line : i.descriptorSummary().split("\n")) {
					if (y > y1 - 70) break;
					g.text(g.clip(line, textW - 10), x + 8, y, t.textFaint, false);
					y += 10;
				}
			}
			y += 6;
			p.button(x, y, 0, copied ? "Copied ✔" : "Copy details", t.accentPlots, false, true, () -> {
				StringBuilder all = new StringBuilder();
				for (var m : MouseService.unsupported()) all.append(m.details()).append('\n');
				Platform.copy(all.toString());
				copied = true;
			}, "Name, USB ids and what the mouse says about its data reports (read from Linux, not from the mouse)");
			y += 22;
		}
		if (kind != KoneAimo.Problem.Kind.NOT_LINUX) p.button(x, y + 6, 0, "Try again", t.accentPrimary, false, true, MouseService::connect, null);
	}

	// ---- Profiles and tabs ---------------------------------------------------------------------------------------------

	private int drawProfiles(Painter p, Theme t, int x, int y, int right) {
		p.label("Profile", x, y + 2);
		int cx = x + 52;
		int active = MouseService.activeProfile();
		for (int i = 0; i < AimoDevice.PROFILES; i++) {
			int idx = i;
			cx += p.chip(cx, y, (i + 1) + (i == active ? " · in use" : ""), editing == i, t.accentBoard, () -> pickProfile(idx)) + 4;
		}
		if (editing != active && active >= 0) {
			p.button(cx + 4, y - 2, 0, "Use this one", t.accentPlots, false, ready(), () -> MouseService.setActive(editing),
					"Make the mouse use profile " + (editing + 1) + " now (its profile buttons switch too)");
		}
		return y + 20;
	}

	private void pickProfile(int i) {
		if (i == editing) return;
		if (dirty() && !confirm("switch")) return;
		editing = i;
		loadedFrom = null;
		picking = -1;
	}

	/** Takes the profile from the service when it (re)loaded, unless there are unsaved changes. */
	private void syncFromService() {
		if (editing < 0) {
			int active = MouseService.activeProfile();
			if (active < 0) return;
			editing = active;
		}
		MouseService.Profile now = MouseService.profile(editing);
		if (now == null) return;
		// A fresh read: take it, unless that would throw away changes (after saving, the read matches them)
		boolean matches = settings != null && Arrays.equals(settings.finish(), now.settings().finish()) && Arrays.equals(buttons.raw(), now.buttons().raw());
		if (loadedFrom != now && (settings == null || loadedFrom == null || !dirty() || matches)) {
			loadedFrom = now;
			settings = new AimoSettings(now.settings().raw());
			buttons = new AimoButtons(now.buttons().raw());
		}
	}

	private boolean dirty() {
		return loadedFrom != null && settings != null
				&& (!Arrays.equals(settings.finish(), loadedFrom.settings().finish()) || !Arrays.equals(buttons.raw(), loadedFrom.buttons().raw()));
	}

	private boolean ready() {
		return MouseService.state() == MouseService.State.READY;
	}

	// ---- Performance -------------------------------------------------------------------------------------------------

	private void drawPerformance(Painter p, Gfx g, Theme t, int x, int y, int right) {
		p.label("DPI stages", x, y);
		g.text("The DPI buttons switch between these. Click a stage to start on it.", x + 70, y, t.textFaint, false);
		y += 14;
		int[] dpi = settings.dpi(true);
		for (int i = 0; i < 5; i++) {
			int idx = i;
			boolean on = settings.activeStage() == i;
			p.row(x, y, right, 16, i, on, p.hover(x, y, right - x, 16));
			p.chip(x + 4, y + 2, "Stage " + (i + 1), on, t.accentBoard, () -> settings.setActiveStage(idx));
			int vx = x + 80;
			vx += p.button(vx, y, 18, "−", t.text, false, dpi[i] > 100, () -> changeDpi(idx, -100), "−100 DPI") + 6;
			String v = dpi[i] + " DPI";
			g.text(v, vx + (60 - g.width(v)) / 2, y + 4, t.text, false);
			vx += 66;
			vx += p.button(vx, y, 18, "+", t.text, false, dpi[i] < 16000, () -> changeDpi(idx, 100), "+100 DPI") + 8;
			for (int preset : new int[] {400, 800, 1600, 3200}) vx += p.chip(vx, y + 2, String.valueOf(preset), dpi[i] == preset, t.accentPlots, () -> setDpi(idx, preset)) + 3;
			y += 18;
		}
		y += 8;
		p.label("Polling rate", x, y + 2);
		int cx = x + 80;
		for (int hz : AimoSettings.POLLING_HZ) cx += p.chip(cx, y, hz + " Hz", settings.pollingHz() == hz, t.accentBoard, () -> settings.setPollingHz(hz)) + 4;
		y += 18;
		g.text("X and Y sensitivity are set together.", x, y + 4, t.textFaint, false);
	}

	private void changeDpi(int stage, int by) {
		setDpi(stage, settings.dpi(true)[stage] + by);
	}

	private void setDpi(int stage, int value) {
		int[] dpi = settings.dpi(true);
		int[] dpiY = settings.dpi(false);
		dpi[stage] = value;
		dpiY[stage] = value;
		settings.setDpi(dpi, true, false);
		settings.setDpi(dpiY, false, true);
	}

	// ---- Lighting ----------------------------------------------------------------------------------------------------

	private void drawLighting(Painter p, Gfx g, Theme t, int x, int y, int right) {
		p.label("Effect", x, y + 2);
		int cx = x + 70;
		for (Map.Entry<Integer, String> e : AimoSettings.EFFECTS.entrySet()) {
			int code = e.getKey();
			cx += p.chip(cx, y, e.getValue(), settings.effect() == code, t.accentBoard, () -> settings.setEffect(code)) + 4;
		}
		y += 18;
		p.label("Speed", x, y + 2);
		int vx = x + 70;
		vx += p.button(vx, y - 1, 18, "−", t.text, false, settings.effectSpeed() > 1, () -> settings.setEffectSpeed(settings.effectSpeed() - 1), null) + 6;
		g.text(settings.effectSpeed() + " / 11", vx, y + 3, t.text, false);
		vx += 40;
		p.button(vx, y - 1, 18, "+", t.text, false, settings.effectSpeed() < 11, () -> settings.setEffectSpeed(settings.effectSpeed() + 1), null);
		y += 18;
		p.label("Brightness", x, y + 2);
		vx = x + 70;
		int pct = Math.round(settings.brightness() * 100f / 255f);
		vx += p.button(vx, y - 1, 18, "−", t.text, false, settings.brightness() > 0, () -> settings.setBrightness(Math.max(0, settings.brightness() - 26)), null) + 6;
		g.text(pct + " %", vx, y + 3, t.text, false);
		vx += 40;
		p.button(vx, y - 1, 18, "+", t.text, false, settings.brightness() < 255, () -> settings.setBrightness(Math.min(255, settings.brightness() + 26)), null);
		y += 24;
		for (String zone : AimoSettings.ZONES.keySet()) {
			p.label(zone, x, y + 3);
			int rgb = settings.color(zone);
			g.fill(x + 70, y + 1, x + 90, y + 13, 0xFF000000 | rgb);
			p.border(x + 70, y + 1, x + 90, y + 13, t.chipBorder);
			int sx = x + 98;
			for (int c : PALETTE) {
				int colour = c;
				boolean on = rgb == c;
				g.fill(sx, y + 2, sx + 12, y + 12, 0xFF000000 | c);
				p.border(sx - (on ? 1 : 0), y + 2 - (on ? 1 : 0), sx + 12 + (on ? 1 : 0), y + 12 + (on ? 1 : 0), on ? t.accentPrimary | 0xFF000000 : t.chipBorder);
				hits.add(sx, y + 2, 12, 10, () -> settings.setColor(zone, colour), List.of(Component.literal(c == 0 ? "Off" : String.format("#%06X", c))));
				sx += 15;
			}
			y += 18;
		}
	}

	// ---- Buttons -----------------------------------------------------------------------------------------------------

	private void drawButtons(Painter p, Gfx g, Theme t, int x, int y, int right) {
		int cx = x;
		cx += p.chip(cx, y, "Normal", !shiftLayer, t.accentBoard, () -> shiftLayer = false) + 4;
		p.chip(cx, y, "While holding Easy-Shift", shiftLayer, t.accentBoard, () -> shiftLayer = true);
		y += 18;
		for (int i = 0; i < AimoButtons.SLOTS; i++) {
			int slot = i + (shiftLayer ? AimoButtons.SLOTS : 0);
			boolean hover = p.hover(x, y, right - x, 15);
			p.row(x, y, right, 15, i, picking == slot, hover);
			g.text(AimoButtons.SLOT_NAMES[i], x + 6, y + 4, t.text, false);
			String what = buttons.describe(slot);
			int color = buttons.action(slot) == 0 ? t.textFaint : t.good;
			p.rightText(what + "  ▸", right - 6, y + 4, color);
			hits.add(x, y, right - x, 15, () -> {
				picking = slot;
				capturing = false;
				captureNote = null;
			}, null);
			y += 16;
		}
		if (!buttons.hasLeftClick()) g.text("⚠ No button does a left click on this profile", x, y + 4, t.warn, false);
		g.text("One action per button, no macros: nothing here plays itself.", x, y + 16, t.textFaint, false);
	}

	/** The list of actions for one slot, over everything (a click outside closes it). */
	private void drawPicker(Painter p, Gfx g, Theme t, int x0, int top, int x1, int y1) {
		hits.add(0, 0, width, height, () -> {
			picking = -1;
			capturing = false;
		}, null);
		int w = Math.min(380, x1 - x0 - 20), h = capturing ? 72 : 168;
		int px = (x0 + x1 - w) / 2, py = Math.max(top, (top + y1 - h) / 2);
		g.fill(px - 2, py - 2, px + w + 2, py + h + 2, Painter.alpha(0x000000, 0xC0));
		p.panel(t.panel, px, py, px + w, py + h);
		hits.add(px, py, w, h, () -> {
		}, null);
		int slot = picking;
		g.text(AimoButtons.SLOT_NAMES[slot % AimoButtons.SLOTS] + (slot >= AimoButtons.SLOTS ? " (Easy-Shift)" : ""), px + 8, py + 6, t.heading, t.textShadow);
		if (capturing) {
			g.text("Press the key for this button, with Ctrl / Shift / Alt if you like.", px + 8, py + 26, t.text, false);
			g.text("Esc: cancel", px + 8, py + 40, t.textFaint, false);
			if (captureNote != null) g.text(captureNote, px + 8, py + 56, t.warn, false);
			return;
		}
		int cols = 3, colW = (w - 16) / cols, i = 0;
		for (Map.Entry<Integer, String> e : AimoButtons.ACTIONS.entrySet()) {
			int code = e.getKey();
			if (code == 0 && AimoButtons.isWheel(slot % AimoButtons.SLOTS)) continue; // the wheel needs its slots
			int cx = px + 8 + (i % cols) * colW, cy = py + 22 + (i / cols) * 15;
			boolean on = buttons.action(slot) == code;
			String label = code == AimoButtons.SHORTCUT ? "Keyboard key…" : e.getValue();
			p.chip(cx, cy, label, on, t.accentBoard, () -> {
				if (code == AimoButtons.SHORTCUT) {
					capturing = true;
					captureNote = null;
				} else {
					buttons.setAction(slot, code, 0, 0);
					picking = -1;
				}
			});
			i++;
		}
	}

	@Override
	protected boolean keyNamed(String name, int hidModifiers) {
		if (picking < 0) return false;
		if (name.equals("key.keyboard.escape")) {
			if (capturing) capturing = false;
			else picking = -1;
			return true;
		}
		if (!capturing) return false;
		if (HidKeys.modifier(name) != 0) return true; // wait for the key itself
		int usage = HidKeys.usage(name);
		if (usage < 0) {
			captureNote = "The mouse can't send that key: pick another";
			return true;
		}
		buttons.setAction(picking, AimoButtons.SHORTCUT, hidModifiers, usage);
		capturing = false;
		picking = -1;
		return true;
	}

	// ---- Save, backup, done ------------------------------------------------------------------------------------------

	private void drawBottom(Painter p, Gfx g, Theme t, int x0, int y1, int x1) {
		int y = y1 - 22;
		boolean dirty = dirty();
		String msg = MouseService.message();
		int msgColor = MouseService.state() == MouseService.State.WORKING ? t.textSecondary : msg.contains("✔") ? t.good : t.textFaint;
		g.text(g.clip(dirty && MouseService.state() != MouseService.State.WORKING ? "Unsaved changes" : msg, x1 - x0 - 20), x0 + 10, y - 14,
				dirty ? t.warn : msgColor, false);
		int bx = x0 + 10;
		bx += p.button(bx, y, 0, "Back up now", t.text, false, ready(), MouseService::backupNow,
				"Saves all 5 profiles (settings and buttons) to config/greenhouse-tool/mouse-backups") + 4;
		p.button(bx, y, 0, "restore".equals(confirming) ? "Click again to restore" : "Restore last backup", t.accentDanger, false, ready(), () -> {
			if (confirm("restore")) MouseService.restoreLatest();
		}, "Writes the newest backup back into all 5 profiles");
		int doneW = Math.max(50, g.width(t.chipLabel("Done")) + 12);
		int dx = x1 - 10 - doneW;
		p.button(dx, y, doneW, "leave".equals(confirming) ? "Discard?" : "Done", t.accentPrimary, !dirty, true, () -> {
			if (!dirty() || confirm("leave")) onClose();
		}, dirty ? "There are unsaved changes" : null);
		String saveLabel = "save".equals(confirming) ? "No left click! Save anyway" : "Save to mouse";
		int saveW = Math.max(90, g.width(t.chipLabel(saveLabel)) + 12);
		p.button(dx - 4 - saveW, y, saveW, saveLabel, t.accentPrimary, true, dirty && ready(), () -> {
			if (!buttons.hasLeftClick() && !confirm("save")) return;
			MouseService.save(editing, settings, buttons);
		}, "Writes this profile to the mouse and reads it back to check");
		int undoW = g.width(t.chipLabel("Undo changes")) + 12;
		if (dirty) p.button(dx - 8 - saveW - undoW, y, undoW, "Undo changes", t.text, false, true, () -> loadedFrom = null, null);
	}

	/** First click arms, a second within 4 s does it. */
	private boolean confirm(String what) {
		if (what.equals(confirming)) {
			confirming = null;
			return true;
		}
		confirming = what;
		confirmUntil = System.currentTimeMillis() + 4000;
		return false;
	}

	/** For the in-game test: tab 0–2, the Easy-Shift layer, a slot's picker open (-1 none), waiting for a key. */
	public void showForTest(int tabIndex, boolean shift, int pick, boolean capture) {
		tab = Tab.values()[tabIndex];
		shiftLayer = shift;
		picking = pick;
		capturing = capture;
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
