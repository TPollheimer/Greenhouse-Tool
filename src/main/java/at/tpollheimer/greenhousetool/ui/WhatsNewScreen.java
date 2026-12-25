package at.tpollheimer.greenhousetool.ui;

import java.util.List;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.compat.BaseScreen;
import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.onboarding.Changelog;
import at.tpollheimer.greenhousetool.theme.Theme;

/** {@code /ght whatsnew}: what changed since the version you had before (or every version, one click away). */
public class WhatsNewScreen extends BaseScreen {
	private final Screen parent;
	private final Hits hits = new Hits();
	private boolean all;
	private double scroll;

	public WhatsNewScreen(Screen parent) {
		super(Component.literal("What's new"));
		this.parent = parent;
	}

	@Override
	protected void draw(Gfx g, int mx, int my, float delta) {
		hits.begin();
		Painter p = new Painter(g, hits, mx, my);
		Theme t = p.t;
		p.backdrop(width, height);
		int w = Math.min(460, width - 24);
		int x0 = (width - w) / 2, x1 = x0 + w, y0 = 14, y1 = height - 14;
		if (t.hasFrame) p.frame(x0 - 8, y0 - 8, x1 + 8, y1 + 8);
		p.panel(t.panel, x0, y0, x1, y1);
		p.title("WHAT'S NEW", x0 + 10, y0 + 8);
		String current = Changelog.plain(GreenhouseTool.version());
		String since = ModConfig.get().whatsNewSince;
		List<Changelog.Entry> list = all ? Changelog.between(null, current.equals("dev") ? "999.0.0" : current)
				: Changelog.between(since, current.equals("dev") ? "999.0.0" : current);
		if (list.isEmpty()) list = Changelog.between(null, current.equals("dev") ? "999.0.0" : current).stream().limit(1).toList();
		String sub = all ? "Every version" : since == null || since.isEmpty() || since.equals(current) ? "This version" : "Since " + since;
		p.rightText(sub, x1 - 10, y0 + 8, t.textFaint);
		int top = y0 + 26, bottom = y1 - 30;
		g.fill(x0 + 6, top - 3, x1 - 6, top - 2, Painter.alpha(t.chipBorder, 0x80));

		// Content height first, for scrolling
		int textW = x1 - x0 - 40;
		int h = 0;
		for (Changelog.Entry e : list) {
			h += 16;
			for (String item : e.items()) h += g.wrap(item, textW).size() * 10 + 3;
			h += 6;
		}
		double max = Math.max(0, h - (bottom - top - 8));
		scroll = Math.max(0, Math.min(scroll, max));
		g.scissor(x0 + 6, top, x1 - 6, bottom);
		int y = top + 6 - (int) scroll;
		for (Changelog.Entry e : list) {
			g.text(e.version(), x0 + 14, y, t.heading, t.textShadow);
			g.text(e.date(), x0 + 14 + g.width(e.version()) + 8, y, t.textFaint, false);
			y += 16;
			for (String item : e.items()) {
				g.fill(x0 + 18, y + 3, x0 + 21, y + 6, t.accentPrimary | 0xFF000000);
				for (FormattedCharSequence line : g.wrap(item, textW)) {
					g.text(line, x0 + 28, y, t.text, false);
					y += 10;
				}
				y += 3;
			}
			y += 6;
		}
		g.endScissor();
		p.scrollbar(x1 - 9, top, bottom, scroll, max);

		int bx = x0 + 10;
		bx += p.button(bx, y1 - 22, 0, all ? "Since last version" : "All versions", t.accentPlots, false, true, () -> {
			all = !all;
			scroll = 0;
		}, null) + 6;
		bx += p.button(bx, y1 - 22, 0, "Take the tour", t.accentBoard, false, true, () -> Platform.setScreen(new TourScreen(this)), null) + 6;
		// Where the mouse settings, accounts, zoom … went
		if (!GreenhouseTool.hasUniversalTool()) p.button(bx, y1 - 22, 0, "Get Universal Tool", t.accentPlots, false, true, () -> Platform.openUri(GreenhouseTool.UNIVERSAL_TOOL_URL), null);
		int doneW = Math.max(50, g.width(t.chipLabel("Done")) + 12);
		p.button(x1 - 10 - doneW, y1 - 22, doneW, "Done", t.accentPrimary, true, true, this::onClose, null);
	}

	@Override
	protected boolean click(double x, double y, int button) {
		return button == 0 && hits.click(x, y);
	}

	@Override
	protected boolean scroll(double x, double y, double amount) {
		scroll -= amount * 20;
		return true;
	}

	@Override
	public void onClose() {
		Platform.setScreen(parent);
	}
}
