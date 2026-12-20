package at.tpollheimer.greenhousetool.ui;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** Drawing helpers and click areas for the screen's hand-drawn widgets. */
final class Ui {
	static final int PANEL = 0xE00E1116;
	static final int PANEL_BORDER = 0xFF2A313A;
	static final int ROW_ALT = 0x30FFFFFF;
	static final int ROW_HOVER = 0x40FFFFFF;
	static final int GREEN = 0xFF3FB950;
	static final int GREEN_TEXT = 0xFF55FF55;
	static final int GOLD = 0xFFFFAA00;
	static final int BLUE = 0xFF5599FF;
	static final int TEXT = 0xFFE6E6E6;
	static final int DIM = 0xFF9AA4AE;
	static final int FAINT = 0xFF5F6872;
	static final int RED = 0xFFFF5555;

	/** A clickable rectangle registered while drawing; checked on the next click. */
	record Hit(int x, int y, int w, int h, Runnable action, List<Component> tooltip) {
		boolean contains(double mx, double my) {
			return mx >= x && my >= y && mx < x + w && my < y + h;
		}
	}

	private Ui() {
	}

	static void panel(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1) {
		g.fill(x0, y0, x1, y1, PANEL);
		border(g, x0, y0, x1, y1, PANEL_BORDER);
	}

	static void border(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
		g.fill(x0, y0, x1, y0 + 1, color);
		g.fill(x0, y1 - 1, x1, y1, color);
		g.fill(x0, y0, x0 + 1, y1, color);
		g.fill(x1 - 1, y0, x1, y1, color);
	}

	/** A chip/button. Returns its width. */
	static int chip(GuiGraphicsExtractor g, Font font, List<Hit> hits, int x, int y, String label, boolean active, int activeColor, int mouseX, int mouseY, Runnable action) {
		int w = font.width(label) + 8;
		int h = 12;
		boolean hover = mouseX >= x && mouseY >= y && mouseX < x + w && mouseY < y + h;
		g.fill(x, y, x + w, y + h, active ? (activeColor & 0x00FFFFFF) | 0x30000000 : hover ? 0x40FFFFFF : 0x60000000);
		border(g, x, y, x + w, y + h, active ? activeColor : hover ? 0xFF8A949E : 0xFF4A525C);
		g.text(font, label, x + 4, y + 2, active ? activeColor | 0xFF000000 : TEXT, false);
		if (action != null) hits.add(new Hit(x, y, w, h, action, null));
		return w;
	}

	/** A wider action button (bottom of the detail panel). */
	static int button(GuiGraphicsExtractor g, Font font, List<Hit> hits, int x, int y, int minWidth, String label, int color, boolean enabled, int mouseX, int mouseY, Runnable action, String tooltip) {
		int w = Math.max(minWidth, font.width(label) + 10);
		int h = 14;
		boolean hover = enabled && mouseX >= x && mouseY >= y && mouseX < x + w && mouseY < y + h;
		g.fill(x, y, x + w, y + h, hover ? (color & 0x00FFFFFF) | 0x40000000 : 0x70000000);
		border(g, x, y, x + w, y + h, enabled ? color : 0xFF3A4048);
		g.text(font, label, x + (w - font.width(label)) / 2, y + 3, enabled ? color | 0xFF000000 : FAINT, false);
		hits.add(new Hit(x, y, w, h, enabled ? action : null, tooltip == null ? null : List.of(Component.literal(tooltip))));
		return w;
	}

	/** Draws an item scaled to {@code size} pixels. */
	static void item(GuiGraphicsExtractor g, ItemStack stack, int x, int y, int size) {
		if (size == 16) {
			g.item(stack, x, y);
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(size / 16f, size / 16f);
		g.item(stack, 0, 0);
		g.pose().popMatrix();
	}

	static String clip(Font font, String s, int width) {
		if (width <= 0) return "";
		if (font.width(s) <= width) return s;
		return font.plainSubstrByWidth(s, Math.max(0, width - font.width("…"))) + "…";
	}

	static List<FormattedCharSequence> wrap(Font font, String text, int width) {
		List<FormattedCharSequence> out = new ArrayList<>();
		for (String para : text.split("\n", -1)) {
			if (para.isBlank()) {
				out.add(FormattedCharSequence.EMPTY);
				continue;
			}
			out.addAll(font.split(Component.literal(para), Math.max(20, width)));
		}
		return out;
	}

	static void rightText(GuiGraphicsExtractor g, Font font, String s, int rightX, int y, int color) {
		g.text(font, s, rightX - font.width(s), y, color, false);
	}
}
