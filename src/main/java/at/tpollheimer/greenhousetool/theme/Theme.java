package at.tpollheimer.greenhousetool.theme;

import java.util.Locale;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * A look for every screen, read from a JSON file (assets/greenhouse-tool/themes/*.json in the jar, or
 * config/greenhouse-tool/themes/*.json for your own). Colors are "#AARRGGBB" or "#RRGGBB". Anything a theme leaves
 * out falls back to the Glass theme's value, so a custom theme can be a few lines.
 * <p>No Minecraft classes here: themes are plain data and are unit tested.
 */
public final class Theme {
	public enum Corners { NONE, BRACKETS, NOTCH }
	public enum ChipStyle { OUTLINE, FILLED }
	public enum ButtonStyle { GLOW, SHADOW, FILLED }
	public enum UptimeStyle { TEXT, BAR }
	public enum ChartStyle { BARS, HATCHED, LINE }
	public enum TargetStyle { GLOW, INSET, OUTLINE }
	public enum Marker { GEM, NONE }
	public enum Icon { LEAF, DOT, NONE }
	public enum Spine { NONE, LEFT, RIGHT }

	public static final class Panel {
		public int fill, border, highlight, shadow, cornerColor;
		public Corners corners = Corners.NONE;
		/** For NOTCH: which corner is cut ("top-left" or "top-right"); the opposite bottom corner is cut too. */
		public boolean notchLeft = true;
		public Spine spine = Spine.NONE;
	}

	public String id = "custom";
	public String name = "Custom";
	public int backdropTop, backdropBottom, scanlines;
	public boolean hasFrame;
	public int frameFill, frameBorder, frameStitch;
	public final Panel panel = new Panel();
	public final Panel panel2 = new Panel();
	public int text, textSecondary, textFaint, heading, label, headingRule, headingGlow;
	public boolean textShadow, uppercaseLabels, uppercaseChips;
	public String title = "GREENHOUSE", titleTracker = "GREENHOUSE · TRACKER", subtitle = "";
	public Icon icon = Icon.LEAF;
	public int iconColor;
	public int common, uncommon, rare, epic, legendary;
	public Marker rarityMarker = Marker.GEM;
	public String rankFormat = "#%d";
	public int rankColor, rankFirst, rankSecond, rankThird;
	public int rowAlt, rowHover, rowSelFill, rowSelBorder, rowSelGlow, rowSelBar, rowDivider;
	public ChipStyle chipStyle = ChipStyle.OUTLINE;
	public int chipFill, chipBorder, chipText, chipHoverFill, chipHoverBorder;
	public int accentBoard, accentSort, accentPlots, accentPrimary, accentGold, accentDanger;
	public ButtonStyle buttonStyle = ButtonStyle.GLOW;
	public int buttonShadow;
	public int coins, good, warn, bad;
	public UptimeStyle uptimeStyle = UptimeStyle.TEXT;
	public int tileFill, tileBorder;
	public int gridFrame, gridCellA, gridCellB, gridRuled;
	public TargetStyle gridTarget = TargetStyle.GLOW;
	public ChartStyle chartStyle = ChartStyle.BARS;
	public int chartColor, chartBorder, chartHighlight, chartAxis, chartLabel, chartValue;
	public boolean stamp;
	public int stampColor;
	public int hudFill, hudBorder, hudAccent;
	/** What an event is about: fully grown, needs water, may decay. */
	public int eventGrown = 0xFF6BE675, eventWater = 0xFF7DBBFF, eventDecay = 0xFFFF7B7B;

	/** Reads a theme; missing values come from {@code base} (null = built-in defaults). */
	public static Theme parse(JsonObject o, Theme base) {
		Theme t = base == null ? new Theme() : base.copy();
		t.id = str(o, "id", t.id);
		t.name = str(o, "name", t.name);
		if (o.has("backdrop") && o.get("backdrop").isJsonArray() && o.getAsJsonArray("backdrop").size() == 2) {
			t.backdropTop = color(o.getAsJsonArray("backdrop").get(0).getAsString());
			t.backdropBottom = color(o.getAsJsonArray("backdrop").get(1).getAsString());
		}
		t.scanlines = col(o, "scanlines", t.scanlines);
		JsonObject frame = obj(o, "frame");
		if (frame != null) {
			t.hasFrame = true;
			t.frameFill = col(frame, "fill", t.frameFill);
			t.frameBorder = col(frame, "border", t.frameBorder);
			t.frameStitch = col(frame, "stitch", t.frameStitch);
		}
		panel(obj(o, "panel"), t.panel);
		panel(obj(o, "panel2"), t.panel2);
		JsonObject text = obj(o, "text");
		if (text != null) {
			t.text = col(text, "primary", t.text);
			t.textSecondary = col(text, "secondary", t.textSecondary);
			t.textFaint = col(text, "faint", t.textFaint);
			t.heading = col(text, "heading", t.heading);
			t.label = col(text, "label", t.label);
		}
		t.textShadow = bool(o, "textShadow", t.textShadow);
		t.uppercaseLabels = bool(o, "uppercaseLabels", t.uppercaseLabels);
		t.uppercaseChips = bool(o, "uppercaseChips", t.uppercaseChips);
		t.title = str(o, "title", t.title);
		t.titleTracker = str(o, "titleTracker", t.titleTracker);
		t.subtitle = str(o, "subtitle", t.subtitle);
		t.icon = en(Icon.class, str(o, "icon", null), t.icon);
		t.iconColor = col(o, "iconColor", t.iconColor);
		t.headingRule = col(o, "headingRule", t.headingRule);
		t.headingGlow = col(o, "headingGlow", t.headingGlow);
		JsonObject rarity = obj(o, "rarity");
		if (rarity != null) {
			t.common = col(rarity, "common", t.common);
			t.uncommon = col(rarity, "uncommon", t.uncommon);
			t.rare = col(rarity, "rare", t.rare);
			t.epic = col(rarity, "epic", t.epic);
			t.legendary = col(rarity, "legendary", t.legendary);
		}
		t.rarityMarker = en(Marker.class, str(o, "rarityMarker", null), t.rarityMarker);
		JsonObject rank = obj(o, "rank");
		if (rank != null) {
			t.rankFormat = str(rank, "format", t.rankFormat);
			t.rankColor = col(rank, "color", t.rankColor);
			t.rankFirst = col(rank, "first", t.rankFirst);
			t.rankSecond = col(rank, "second", t.rankSecond);
			t.rankThird = col(rank, "third", t.rankThird);
		}
		JsonObject rows = obj(o, "rows");
		if (rows != null) {
			t.rowAlt = col(rows, "alt", t.rowAlt);
			t.rowHover = col(rows, "hover", t.rowHover);
			t.rowSelFill = col(rows, "selFill", t.rowSelFill);
			t.rowSelBorder = col(rows, "selBorder", t.rowSelBorder);
			t.rowSelGlow = col(rows, "selGlow", t.rowSelGlow);
			t.rowSelBar = col(rows, "selBar", t.rowSelBar);
			t.rowDivider = col(rows, "divider", t.rowDivider);
		}
		JsonObject chip = obj(o, "chip");
		if (chip != null) {
			t.chipStyle = en(ChipStyle.class, str(chip, "style", null), t.chipStyle);
			t.chipFill = col(chip, "fill", t.chipFill);
			t.chipBorder = col(chip, "border", t.chipBorder);
			t.chipText = col(chip, "text", t.chipText);
			t.chipHoverFill = col(chip, "hoverFill", t.chipHoverFill);
			t.chipHoverBorder = col(chip, "hoverBorder", t.chipHoverBorder);
		}
		JsonObject accent = obj(o, "accent");
		if (accent != null) {
			t.accentBoard = col(accent, "board", t.accentBoard);
			t.accentSort = col(accent, "sort", t.accentSort);
			t.accentPlots = col(accent, "plots", t.accentPlots);
			t.accentPrimary = col(accent, "primary", t.accentPrimary);
			t.accentGold = col(accent, "gold", t.accentGold);
			t.accentDanger = col(accent, "danger", t.accentDanger);
		}
		JsonObject button = obj(o, "button");
		if (button != null) {
			t.buttonStyle = en(ButtonStyle.class, str(button, "style", null), t.buttonStyle);
			t.buttonShadow = col(button, "shadowColor", t.buttonShadow);
		}
		t.coins = col(o, "coins", t.coins);
		JsonObject status = obj(o, "status");
		if (status != null) {
			t.good = col(status, "good", t.good);
			t.warn = col(status, "warn", t.warn);
			t.bad = col(status, "bad", t.bad);
		}
		t.uptimeStyle = en(UptimeStyle.class, str(o, "uptime", null), t.uptimeStyle);
		JsonObject tile = obj(o, "tile");
		if (tile != null) {
			t.tileFill = col(tile, "fill", t.tileFill);
			t.tileBorder = col(tile, "border", t.tileBorder);
		}
		JsonObject grid = obj(o, "grid");
		if (grid != null) {
			t.gridFrame = col(grid, "frame", t.gridFrame);
			t.gridCellA = col(grid, "cellA", t.gridCellA);
			t.gridCellB = col(grid, "cellB", t.gridCellB);
			t.gridRuled = col(grid, "ruled", t.gridRuled);
			t.gridTarget = en(TargetStyle.class, str(grid, "target", null), t.gridTarget);
		}
		JsonObject chart = obj(o, "chart");
		if (chart != null) {
			t.chartStyle = en(ChartStyle.class, str(chart, "style", null), t.chartStyle);
			t.chartColor = col(chart, "color", t.chartColor);
			t.chartBorder = col(chart, "border", t.chartBorder);
			t.chartHighlight = col(chart, "highlight", t.chartHighlight);
			t.chartAxis = col(chart, "axis", t.chartAxis);
			t.chartLabel = col(chart, "label", t.chartLabel);
			t.chartValue = col(chart, "value", t.chartValue);
		}
		t.stamp = bool(o, "stamp", t.stamp);
		t.stampColor = col(o, "stampColor", t.stampColor);
		JsonObject hud = obj(o, "hud");
		if (hud != null) {
			t.hudFill = col(hud, "fill", t.hudFill);
			t.hudBorder = col(hud, "border", t.hudBorder);
			t.hudAccent = col(hud, "accent", t.hudAccent);
			t.eventGrown = col(hud, "grown", t.eventGrown);
			t.eventWater = col(hud, "water", t.eventWater);
			t.eventDecay = col(hud, "decay", t.eventDecay);
		}
		return t;
	}

	private static void panel(JsonObject o, Panel p) {
		if (o == null) return;
		p.fill = col(o, "fill", p.fill);
		p.border = col(o, "border", p.border);
		p.highlight = col(o, "highlight", p.highlight);
		p.shadow = col(o, "shadow", p.shadow);
		p.cornerColor = col(o, "cornerColor", p.cornerColor);
		p.corners = en(Corners.class, str(o, "corners", null), p.corners);
		String notch = str(o, "notch", null);
		if (notch != null) p.notchLeft = !notch.toLowerCase(Locale.ROOT).contains("right");
		p.spine = en(Spine.class, str(o, "spine", null), p.spine);
	}

	public int rarityColor(String rarity) {
		if (rarity == null) return text;
		return switch (rarity.toLowerCase(Locale.ROOT)) {
			case "common" -> common;
			case "uncommon" -> uncommon;
			case "rare" -> rare;
			case "epic" -> epic;
			case "legendary" -> legendary;
			default -> text;
		};
	}

	public String rank(int rank) {
		try {
			return String.format(Locale.ROOT, rankFormat, rank);
		} catch (Exception e) {
			return "#" + rank;
		}
	}

	public int rankColorFor(int rank) {
		return rank == 1 ? rankFirst : rank == 2 ? rankSecond : rank == 3 ? rankThird : rankColor;
	}

	public String label(String s) {
		return uppercaseLabels ? s.toUpperCase(Locale.ROOT) : s;
	}

	public String chipLabel(String s) {
		return uppercaseChips ? s.toUpperCase(Locale.ROOT) : s;
	}

	public Theme copy() {
		Theme t = new Theme();
		// field-by-field copy through reflection keeps this short and always complete
		try {
			for (var f : Theme.class.getDeclaredFields()) {
				if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
				if (f.getType() == Panel.class) {
					Panel src = (Panel) f.get(this), dst = (Panel) f.get(t);
					for (var pf : Panel.class.getDeclaredFields()) pf.set(dst, pf.get(src));
				} else if (!java.lang.reflect.Modifier.isFinal(f.getModifiers())) {
					f.set(t, f.get(this));
				}
			}
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
		return t;
	}

	// ---- JSON helpers ------------------------------------------------------------------------------------------

	/** "#AARRGGBB", "#RRGGBB" (opaque) or "#RGB". */
	public static int color(String s) {
		String h = s.trim();
		if (h.startsWith("#")) h = h.substring(1);
		if (h.length() == 3) h = "" + h.charAt(0) + h.charAt(0) + h.charAt(1) + h.charAt(1) + h.charAt(2) + h.charAt(2);
		if (h.length() == 6) h = "FF" + h;
		if (h.length() != 8) throw new IllegalArgumentException("Not a color: " + s);
		return (int) Long.parseLong(h, 16);
	}

	private static JsonObject obj(JsonObject o, String k) {
		return o != null && o.has(k) && o.get(k).isJsonObject() ? o.getAsJsonObject(k) : null;
	}

	private static String str(JsonObject o, String k, String def) {
		JsonElement e = o == null ? null : o.get(k);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : def;
	}

	private static boolean bool(JsonObject o, String k, boolean def) {
		JsonElement e = o == null ? null : o.get(k);
		return e != null && e.isJsonPrimitive() ? e.getAsBoolean() : def;
	}

	private static int col(JsonObject o, String k, int def) {
		String s = str(o, k, null);
		return s == null ? def : color(s);
	}

	private static <E extends Enum<E>> E en(Class<E> type, String s, E def) {
		if (s == null) return def;
		try {
			return Enum.valueOf(type, s.toUpperCase(Locale.ROOT).replace('-', '_'));
		} catch (IllegalArgumentException e) {
			return def;
		}
	}
}
