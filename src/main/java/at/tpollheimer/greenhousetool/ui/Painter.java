package at.tpollheimer.greenhousetool.ui;

import java.util.List;
import java.util.function.IntConsumer;

import net.minecraft.network.chat.Component;

import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.theme.Theme;
import at.tpollheimer.greenhousetool.theme.Themes;

/**
 * Draws the mod's widgets in the current {@link Theme}. Everything is flat fills and text, so any theme file can
 * restyle it without code. Click areas are collected into {@link Hits} while drawing.
 */
public final class Painter {
	public final Gfx g;
	public final Theme t;
	public final Hits hits;
	public final int mx, my;

	public Painter(Gfx g, Hits hits, int mouseX, int mouseY) {
		this.g = g;
		this.t = Themes.current();
		this.hits = hits;
		this.mx = mouseX;
		this.my = mouseY;
	}

	public boolean hover(int x, int y, int w, int h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}

	public static int alpha(int color, int alpha) {
		return (color & 0x00FFFFFF) | (alpha << 24);
	}

	/** Lighter version of a color for text on a tinted fill. */
	public static int lighten(int color, float amount) {
		int a = color >>> 24, r = (color >> 16) & 255, gr = (color >> 8) & 255, b = color & 255;
		r += (int) ((255 - r) * amount);
		gr += (int) ((255 - gr) * amount);
		b += (int) ((255 - b) * amount);
		return (a << 24) | (r << 16) | (gr << 8) | b;
	}

	public static int darken(int color, float amount) {
		int a = color >>> 24, r = (color >> 16) & 255, gr = (color >> 8) & 255, b = color & 255;
		r = (int) (r * (1 - amount));
		gr = (int) (gr * (1 - amount));
		b = (int) (b * (1 - amount));
		return (a << 24) | (r << 16) | (gr << 8) | b;
	}

	/** Black or near-white, whichever reads better on {@code bg}. */
	public static int onColor(int bg) {
		int r = (bg >> 16) & 255, gr = (bg >> 8) & 255, b = bg & 255;
		double lum = 0.2126 * r + 0.7152 * gr + 0.0722 * b;
		return lum > 150 ? 0xFF10140C : 0xFFF8F4E8;
	}

	public void text(String s, int x, int y, int color) {
		g.text(s, x, y, color, t.textShadow);
	}

	public void rightText(String s, int right, int y, int color) {
		g.text(s, right - g.width(s), y, color, t.textShadow);
	}

	public void label(String s, int x, int y) {
		g.text(t.label(s), x, y, t.label, false);
	}

	// ---- Surfaces ----------------------------------------------------------------------------------------------

	public void backdrop(int w, int h) {
		g.gradient(0, 0, w, h, t.backdropTop, t.backdropBottom);
		if ((t.scanlines >>> 24) != 0) for (int y = 0; y < h; y += 3) g.fill(0, y, w, y + 1, t.scanlines);
	}

	/** The outer frame some themes put around both panels (the ledger's leather cover). */
	public void frame(int x0, int y0, int x1, int y1) {
		if (!t.hasFrame) return;
		g.fill(x0 + 3, y0 + 5, x1 + 3, y1 + 5, 0x66000000);
		g.fill(x0, y0, x1, y1, t.frameFill);
		border(x0, y0, x1, y1, t.frameBorder);
		int i = 4;
		for (int x = x0 + i; x < x1 - i; x += 7) {
			g.fill(x, y0 + i, Math.min(x + 4, x1 - i), y0 + i + 1, t.frameStitch);
			g.fill(x, y1 - i - 1, Math.min(x + 4, x1 - i), y1 - i, t.frameStitch);
		}
		for (int y = y0 + i; y < y1 - i; y += 7) {
			g.fill(x0 + i, y, x0 + i + 1, Math.min(y + 4, y1 - i), t.frameStitch);
			g.fill(x1 - i - 1, y, x1 - i, Math.min(y + 4, y1 - i), t.frameStitch);
		}
	}

	public void border(int x0, int y0, int x1, int y1, int c) {
		g.fill(x0, y0, x1, y0 + 1, c);
		g.fill(x0, y1 - 1, x1, y1, c);
		g.fill(x0, y0 + 1, x0 + 1, y1 - 1, c);
		g.fill(x1 - 1, y0 + 1, x1, y1 - 1, c);
	}

	public void panel(Theme.Panel p, int x0, int y0, int x1, int y1) {
		if (p.corners == Theme.Corners.NOTCH) {
			notchedPanel(p, x0, y0, x1, y1);
			return;
		}
		if ((p.shadow >>> 24) != 0) g.fill(x0 + 2, y0 + 4, x1 + 2, y1 + 4, p.shadow);
		g.fill(x0, y0, x1, y1, p.fill);
		border(x0, y0, x1, y1, p.border);
		if ((p.highlight >>> 24) != 0) g.fill(x0 + 1, y0 + 1, x1 - 1, y0 + 2, p.highlight);
		if (p.spine == Theme.Spine.RIGHT) for (int i = 0; i < 10; i++) g.fill(x1 - 1 - (10 - i), y0 + 1, x1 - (10 - i), y1 - 1, alpha(0x3C230F, 6 + i * 6));
		if (p.spine == Theme.Spine.LEFT) for (int i = 0; i < 10; i++) g.fill(x0 + (10 - i), y0 + 1, x0 + 1 + (10 - i), y1 - 1, alpha(0x3C230F, 6 + i * 6));
		if (p.corners == Theme.Corners.BRACKETS) {
			int c = p.cornerColor, l = 10;
			g.fill(x0 - 1, y0 - 1, x0 + l, y0 + 1, c);
			g.fill(x0 - 1, y0 - 1, x0 + 1, y0 + l, c);
			g.fill(x1 - l, y1 - 1, x1 + 1, y1 + 1, c);
			g.fill(x1 - 1, y1 - l, x1 + 1, y1 + 1, c);
		}
	}

	/** A panel with two opposite corners cut at 45 degrees. */
	private void notchedPanel(Theme.Panel p, int x0, int y0, int x1, int y1) {
		int n = 8;
		for (int i = 0; i < n; i++) {
			int cut = n - i;
			// top rows: cut on the notch side; bottom rows: cut on the other side
			if (p.notchLeft) {
				g.fill(x0 + cut, y0 + i, x1, y0 + i + 1, p.fill);
				g.fill(x0, y1 - 1 - i, x1 - cut, y1 - i, p.fill);
				g.fill(x0 + cut - 1, y0 + i, x0 + cut, y0 + i + 1, p.border);
				g.fill(x1 - cut, y1 - 1 - i, x1 - cut + 1, y1 - i, p.border);
			} else {
				g.fill(x0, y0 + i, x1 - cut, y0 + i + 1, p.fill);
				g.fill(x0 + cut, y1 - 1 - i, x1, y1 - i, p.fill);
				g.fill(x1 - cut, y0 + i, x1 - cut + 1, y0 + i + 1, p.border);
				g.fill(x0 + cut - 1, y1 - 1 - i, x0 + cut, y1 - i, p.border);
			}
		}
		g.fill(x0, y0 + n, x1, y1 - n, p.fill);
		if (p.notchLeft) {
			g.fill(x0 + n, y0, x1, y0 + 1, p.border);
			g.fill(x0, y1 - 1, x1 - n, y1, p.border);
			g.fill(x0, y0 + n, x0 + 1, y1, p.border);
			g.fill(x1 - 1, y0, x1, y1 - n, p.border);
		} else {
			g.fill(x0, y0, x1 - n, y0 + 1, p.border);
			g.fill(x0 + n, y1 - 1, x1, y1, p.border);
			g.fill(x0, y0, x0 + 1, y1 - n, p.border);
			g.fill(x1 - 1, y0 + n, x1, y1, p.border);
		}
	}

	public void title(String s, int x, int y) {
		int tx = x;
		if (t.icon == Theme.Icon.LEAF) {
			int c = t.iconColor;
			g.fill(x + 4, y + 1, x + 5, y + 9, c);
			g.fill(x + 5, y + 1, x + 9, y + 2, c);
			g.fill(x + 7, y, x + 10, y + 1, c);
			g.fill(x + 8, y + 2, x + 9, y + 4, c);
			g.fill(x, y + 3, x + 4, y + 4, c);
			g.fill(x, y + 4, x + 1, y + 6, c);
			g.fill(x + 1, y + 6, x + 4, y + 7, c);
			tx += 13;
		} else if (t.icon == Theme.Icon.DOT) {
			g.fill(x - 1, y, x + 7, y + 8, alpha(t.iconColor, 0x40));
			g.fill(x, y + 1, x + 6, y + 7, t.iconColor);
			tx += 11;
		}
		if ((t.headingGlow >>> 24) != 0) {
			g.text(s, tx - 1, y, t.headingGlow, false);
			g.text(s, tx + 1, y, t.headingGlow, false);
			g.text(s, tx, y - 1, t.headingGlow, false);
			g.text(s, tx, y + 1, t.headingGlow, false);
		}
		g.text(s, tx, y, t.heading, t.textShadow);
		if ((t.headingRule >>> 24) != 0) g.fill(x, y + 11, x + g.width(s) + (tx - x), y + 12, t.headingRule);
	}

	// ---- Controls ----------------------------------------------------------------------------------------------

	/** Filter chip. Returns its width. {@code action} null = not clickable. */
	public int chip(int x, int y, String label, boolean active, int activeColor, Runnable action) {
		String text = t.chipLabel(label);
		int w = g.width(text) + 8, h = 12;
		boolean hover = action != null && hover(x, y, w, h);
		int fill, border, color;
		if (active && t.chipStyle == Theme.ChipStyle.FILLED) {
			fill = activeColor;
			border = darken(activeColor, 0.3f);
			color = onColor(activeColor);
		} else if (active) {
			fill = alpha(activeColor, 0x30);
			border = activeColor;
			color = lighten(activeColor, 0.35f);
		} else {
			fill = hover ? t.chipHoverFill : t.chipFill;
			border = hover ? t.chipHoverBorder : t.chipBorder;
			color = t.chipText;
		}
		g.fill(x, y, x + w, y + h, fill);
		border(x, y, x + w, y + h, border);
		g.text(text, x + 4, y + 2, color, false);
		if (action != null) hits.add(x, y, w, h, action, null);
		return w;
	}

	/**
	 * Action button. {@code primary} buttons use the theme's accent style (glow / shadow / filled); the rest are
	 * outlined. Returns its width.
	 */
	public int button(int x, int y, int minWidth, String label, int color, boolean primary, boolean enabled, Runnable action, String tooltip) {
		String text = t.chipLabel(label);
		int w = Math.max(minWidth, g.width(text) + 12), h = 15;
		boolean hover = enabled && hover(x, y, w, h);
		int textColor;
		if (!enabled) {
			border(x, y, x + w, y + h, alpha(t.chipBorder, 0x80));
			textColor = alpha(t.textFaint, 0xA0);
		} else if (primary && t.buttonStyle == Theme.ButtonStyle.SHADOW) {
			int off = hover ? 1 : 2;
			g.fill(x + off, y + off, x + w + off, y + h + off, t.buttonShadow);
			g.fill(x, y, x + w, y + h, color);
			border(x, y, x + w, y + h, darken(color, 0.3f));
			textColor = onColor(color);
		} else if (primary && t.buttonStyle == Theme.ButtonStyle.FILLED) {
			if (hover) g.fill(x - 1, y - 1, x + w + 1, y + h + 1, alpha(color, 0x50));
			g.fill(x, y, x + w, y + h, color);
			textColor = onColor(color);
		} else if (primary) {
			g.fill(x - 1, y - 1, x + w + 1, y + h + 1, alpha(color, hover ? 0x50 : 0x28));
			g.fill(x, y, x + w, y + h, alpha(color, hover ? 0x48 : 0x30));
			border(x, y, x + w, y + h, color);
			textColor = lighten(color, 0.5f);
		} else {
			g.fill(x, y, x + w, y + h, hover ? t.chipHoverFill : t.chipFill);
			border(x, y, x + w, y + h, color == t.text ? (hover ? t.chipHoverBorder : t.chipBorder) : color);
			textColor = color == t.text ? t.text : color;
		}
		g.text(text, x + (w - g.width(text)) / 2, y + 4, textColor, false);
		hits.add(x, y, w, h, enabled ? action : null, tooltip == null ? null : List.of(Component.literal(tooltip)));
		return w;
	}

	// ---- Rows, markers, numbers --------------------------------------------------------------------------------

	public void row(int x0, int y, int x1, int h, int index, boolean selected, boolean hover) {
		if (selected) {
			if ((t.rowSelGlow >>> 24) != 0) border(x0 - 1, y - 1, x1 + 1, y + h, t.rowSelGlow);
			g.fill(x0, y, x1, y + h - 1, t.rowSelFill);
			border(x0, y, x1, y + h - 1, t.rowSelBorder);
			if ((t.rowSelBar >>> 24) != 0) g.fill(x0, y, x0 + 2, y + h - 1, t.rowSelBar);
		} else if (hover) {
			g.fill(x0, y, x1, y + h - 1, t.rowHover);
		} else if (index % 2 == 1) {
			g.fill(x0, y, x1, y + h - 1, t.rowAlt);
		}
		if (!selected && (t.rowDivider >>> 24) != 0) g.fill(x0, y + h - 1, x1, y + h, t.rowDivider);
	}

	/** Rarity marker: a small glowing gem (or nothing, depending on the theme). Returns the space it takes. */
	public int marker(int x, int y, int color) {
		if (t.rarityMarker == Theme.Marker.NONE) return 0;
		int[] widths = {1, 3, 5, 7, 5, 3, 1};
		for (int i = 0; i < widths.length; i++) {
			int w = widths[i];
			g.fill(x + 3 - w / 2 - 1, y + i, x + 3 - w / 2 + w + 1, y + i + 1, alpha(color, 0x30));
			g.fill(x + 3 - w / 2, y + i, x + 3 - w / 2 + w, y + i + 1, color);
		}
		return 11;
	}

	public int uptimeColor(double fraction) {
		return fraction >= 0.9 ? t.good : fraction >= 0.5 ? t.warn : t.bad;
	}

	/** Uptime as colored text, or as a small bar plus text. Right-aligned at {@code right}. */
	public void uptime(int right, int y, int width, double fraction) {
		String pct = Math.round(fraction * 100) + "%";
		int c = uptimeColor(fraction);
		if (t.uptimeStyle == Theme.UptimeStyle.BAR) {
			int tw = 24;
			g.text(pct, right - g.width(pct), y, t.textSecondary, false);
			int bx1 = right - tw - 3, bx0 = Math.max(right - width, bx1 - 40);
			g.fill(bx0, y + 3, bx1, y + 5, alpha(t.chipBorder, 0xC0));
			g.fill(bx0, y + 3, bx0 + (int) Math.round((bx1 - bx0) * Math.min(1, fraction)), y + 5, c);
		} else {
			g.text(pct, right - g.width(pct), y, c, t.textShadow);
		}
	}

	public void tile(int x0, int y0, int x1, int y1, String label, String value, int valueColor) {
		g.fill(x0, y0, x1, y1, t.tileFill);
		border(x0, y0, x1, y1, t.tileBorder);
		g.text(t.label(label), x0 + 4, y0 + 3, t.label, false);
		g.text(g.clip(value, x1 - x0 - 8), x0 + 4, y0 + 13, valueColor, t.textShadow);
	}

	/** The ledger's "VERIFIED" stamp, tilted. */
	public void stamp(int x, int y, String line1, String line2) {
		if (!t.stamp) return;
		int w = Math.max(g.width(line1), g.width(line2)) + 10;
		g.push();
		g.translate(x + w / 2f, y + 12);
		g.rotateDegrees(-8);
		g.translate(-w / 2f, -12);
		int c = t.stampColor;
		border(0, 0, w, 24, c);
		border(1, 1, w - 1, 23, c);
		g.text(line1, (w - g.width(line1)) / 2, 4, c, false);
		g.text(line2, (w - g.width(line2)) / 2, 14, c, false);
		g.pop();
	}

	// ---- Chart -------------------------------------------------------------------------------------------------

	public record Point(String label, double value, String valueText, boolean highlight) {
	}

	/**
	 * Coins per login frequency, as bars, hatched ink bars or a line, per theme. {@code onPick} gets the index of a
	 * clicked point.
	 */
	public void chart(int x, int y, int w, int h, List<Point> points, IntConsumer onPick) {
		if (points.isEmpty()) return;
		double max = 0;
		for (Point p : points) max = Math.max(max, p.value());
		if (max <= 0) max = 1;
		int n = points.size();
		int slot = w / n;
		int top = y + 10, base = y + h - 10;
		g.fill(x, base, x + w, base + 1, t.chartAxis);
		if (t.chartStyle == Theme.ChartStyle.LINE) {
			int[] px = new int[n], py = new int[n];
			double min = max;
			for (Point p : points) min = Math.min(min, p.value());
			double lo = Math.max(0, min - (max - min) * 0.6), span = Math.max(1e-9, max - lo);
			for (int i = 0; i < n; i++) {
				px[i] = x + slot * i + slot / 2;
				py[i] = base - 4 - (int) Math.round((points.get(i).value() - lo) / span * (base - top - 8));
			}
			for (int i = 0; i + 1 < n; i++) line(px[i], py[i], px[i + 1], py[i + 1], t.chartColor);
			for (int i = 0; i < n; i++) {
				Point p = points.get(i);
				int c = p.highlight() ? t.chartHighlight : t.chartColor;
				int r = p.highlight() ? 2 : 1;
				g.fill(px[i] - r - 1, py[i] - r - 1, px[i] + r + 2, py[i] + r + 2, alpha(c, 0x40));
				g.fill(px[i] - r, py[i] - r, px[i] + r + 1, py[i] + r + 1, c);
				g.text(p.valueText(), px[i] - g.width(p.valueText()) / 2, py[i] - 11, p.highlight() ? t.chartHighlight : t.chartValue, false);
			}
		} else {
			int bw = Math.max(4, slot - 6);
			for (int i = 0; i < n; i++) {
				Point p = points.get(i);
				int bx = x + slot * i + (slot - bw) / 2;
				int bh = Math.max(2, (int) Math.round(p.value() / max * (base - top - 10)));
				int by = base - bh;
				if (t.chartStyle == Theme.ChartStyle.HATCHED && !p.highlight()) {
					border(bx, by, bx + bw, base + 1, t.chartBorder);
					for (int yy = by + 1; yy < base; yy++) {
						for (int xx = bx + 1 + Math.floorMod(-(yy - by), 4); xx < bx + bw - 1; xx += 4) g.fill(xx, yy, xx + 1, yy + 1, t.chartColor);
					}
				} else {
					int c = p.highlight() ? t.chartHighlight : t.chartColor;
					g.fill(bx, by, bx + bw, base, c);
					if (!p.highlight()) border(bx, by, bx + bw, base, t.chartBorder);
					else if (t.chartStyle == Theme.ChartStyle.HATCHED) border(bx, by, bx + bw, base + 1, t.chartBorder);
					else g.fill(bx - 1, by - 1, bx + bw + 1, by, alpha(c, 0x60));
				}
				String v = p.valueText();
				g.text(v, bx + bw / 2 - g.width(v) / 2, by - 10, p.highlight() ? t.chartHighlight : t.chartValue, false);
			}
		}
		for (int i = 0; i < n; i++) {
			Point p = points.get(i);
			int cx = x + slot * i + slot / 2;
			g.text(p.label(), cx - g.width(p.label()) / 2, base + 2, p.highlight() ? t.chartHighlight : t.chartLabel, false);
			int idx = i;
			if (onPick != null) hits.add(x + slot * i, y, slot, h, () -> onPick.accept(idx), null);
		}
	}

	/** 1px line between two points (Bresenham with filled pixels). */
	public void line(int x0, int y0, int x1, int y1, int c) {
		int dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0), sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1, err = dx + dy;
		int guard = 0;
		while (guard++ < 4000) {
			g.fill(x0, y0, x0 + 1, y0 + 1, c);
			if (x0 == x1 && y0 == y1) break;
			int e2 = 2 * err;
			if (e2 >= dy) {
				err += dy;
				x0 += sx;
			}
			if (e2 <= dx) {
				err += dx;
				y0 += sy;
			}
		}
	}

	/** A crop/mutation icon, or a small colored square while icons aren't available. */
	public void icon(String itemId, int x, int y, int size) {
		var stack = at.tpollheimer.greenhousetool.integration.SkyblockerBridge.icon(itemId);
		if (stack != null) {
			g.item(stack, x, y, size);
			return;
		}
		if (itemId == null) return;
		int c = fallbackColor(itemId);
		int inset = Math.max(1, size / 6);
		g.fill(x + inset, y + inset, x + size - inset, y + size - inset, c);
		g.fill(x + inset, y + inset, x + size - inset, y + inset + 1, lighten(c, 0.35f));
	}

	private int fallbackColor(String itemId) {
		return switch (itemId) {
			case "wheat", "seeds", "sunflower" -> 0xFFE3C64A;
			case "potato" -> 0xFFC99A4B;
			case "carrot", "pumpkin" -> 0xFFE38A2B;
			case "melon", "cactus", "sugar_cane" -> 0xFF5DAE3A;
			case "cocoa_beans" -> 0xFF7A4A26;
			case "nether_wart", "red_mushroom", "wild_rose" -> 0xFFB8363F;
			case "brown_mushroom", "dead_plant" -> 0xFF8A6A48;
			case "moonflower" -> 0xFF6C8CE0;
			case "fire" -> 0xFFFF8A2A;
			case "fermento" -> 0xFFB07AD0;
			default -> {
				at.tpollheimer.greenhousetool.data.GameData.Rarity r = at.tpollheimer.greenhousetool.data.GameData.rarity(itemId);
				yield r == at.tpollheimer.greenhousetool.data.GameData.Rarity.NONE ? 0xFF9AA4AE : t.rarityColor(r.name());
			}
		};
	}

	public void scrollbar(int x, int y0, int y1, double scroll, double maxScroll) {
		if (maxScroll <= 0) return;
		int track = y1 - y0;
		int bar = Math.max(12, (int) (track * track / (track + maxScroll)));
		int by = y0 + (int) ((track - bar) * (scroll / maxScroll));
		g.fill(x, y0, x + 2, y1, alpha(t.chipBorder, 0x40));
		g.fill(x, by, x + 2, by + bar, alpha(t.text, 0x90));
	}

	// Small pixel icons for buttons: the game font has no clear glyphs for these
	public static final String[] ICON_ROTATE_RIGHT = {
			"..###..",
			".#...#.",
			"#...###",
			"#....#.",
			"#......",
			".#...#.",
			"..###.."};
	public static final String[] ICON_ROTATE_LEFT = flip(ICON_ROTATE_RIGHT);
	public static final String[] ICON_MIRROR = {
			"....#....",
			"..#...#..",
			".##.#.##.",
			"###...###",
			".##.#.##.",
			"..#...#..",
			"....#...."};

	private static String[] flip(String[] icon) {
		String[] out = new String[icon.length];
		for (int i = 0; i < icon.length; i++) out[i] = new StringBuilder(icon[i]).reverse().toString();
		return out;
	}

	/** A 16-wide button with a pixel icon instead of a label. */
	public int iconButton(int x, int y, String[] icon, boolean enabled, Runnable action, String tooltip) {
		int w = button(x, y, 16, "", t.text, false, enabled, action, tooltip);
		int iw = icon[0].length(), ih = icon.length;
		int ix = x + (w - iw) / 2, iy = y + (15 - ih) / 2;
		int c = enabled ? t.text : alpha(t.textFaint, 0xA0);
		for (int r = 0; r < ih; r++) {
			for (int col = 0; col < iw; col++) {
				if (icon[r].charAt(col) == '#') g.fill(ix + col, iy + r, ix + col + 1, iy + r + 1, c);
			}
		}
		return w;
	}
}
