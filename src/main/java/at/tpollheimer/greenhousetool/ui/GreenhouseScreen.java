package at.tpollheimer.greenhousetool.ui;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import at.tpollheimer.greenhousetool.api.FlowDetail;
import at.tpollheimer.greenhousetool.api.FlowEntry;
import at.tpollheimer.greenhousetool.api.SkyShardsApi;
import at.tpollheimer.greenhousetool.compat.BaseScreen;
import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.data.GameData;
import at.tpollheimer.greenhousetool.data.Prices;
import at.tpollheimer.greenhousetool.data.Layout;
import at.tpollheimer.greenhousetool.integration.Hologram;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;
import at.tpollheimer.greenhousetool.theme.Theme;
import at.tpollheimer.greenhousetool.theme.Themes;
import at.tpollheimer.greenhousetool.tracker.HarvestTracker;
import at.tpollheimer.greenhousetool.tracker.TrackerData;
import at.tpollheimer.greenhousetool.util.Fmt;

/**
 * The in-game Greenhouse window: SkyShards flow rankings on the left, the selected flow's guide on the right
 * (stats, plot picture, steps, Skyblocker preview), and a Tracker tab for your harvests. Drawn in the current theme.
 */
public class GreenhouseScreen extends BaseScreen {
	public enum Tab { FLOWS, TRACKER }

	private static final int ROW_H = 14;
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM. HH:mm");

	private Tab tab;
	private List<FlowEntry> entries = new ArrayList<>();
	private List<FlowEntry> visible = new ArrayList<>();
	private String status = "Loading the rankings…";
	private int requestToken;
	private FlowEntry selected;
	private FlowDetail detail;
	private String detailStatus;
	private int selectedPlot, selectedStep;
	private double listScroll, detailScroll, trackerScroll;
	private int selectedSession = -1;
	private String search = "";
	private String toast;
	private long toastUntil, resetArmedUntil;

	private int lx0, ly0, lx1, ly1, rx0, rx1, listTop, detailBottom;
	private EditBox searchBox;
	private final Hits hits = new Hits();

	/** Where the window was when it was last closed this game session (the flow and tab also survive restarts via the config). */
	private static String memFlowId, memSearch = "";
	private static int memPlot, memStep;
	private static double memListScroll = -1, memDetailScroll, memTrackerScroll;
	/** Set while reopening: the guide that loads next gets the remembered plot, step and scroll. */
	private String restoreFlowId;
	private boolean scrollToSelected;

	/** Opens on the tab and flow that were showing when the window was last closed. */
	public GreenhouseScreen() {
		this(lastTab());
	}

	public GreenhouseScreen(Tab tab) {
		super(Component.literal("Greenhouse Tool"));
		this.tab = tab;
		this.search = memSearch;
		this.trackerScroll = memTrackerScroll;
		ModConfig.get().lastTab = tab.name();
		reload(false);
	}

	private static Tab lastTab() {
		try {
			return Tab.valueOf(ModConfig.get().lastTab);
		} catch (RuntimeException e) {
			return Tab.FLOWS;
		}
	}

	@Override
	public void removed() {
		memSearch = search;
		memListScroll = listScroll;
		memTrackerScroll = trackerScroll;
		if (selected != null && detail != null) {
			memFlowId = selected.id;
			memPlot = selectedPlot;
			memStep = selectedStep;
			memDetailScroll = detailScroll;
		}
		ModConfig.save();
		super.removed();
	}

	/** For tests: true once the rankings and the selected flow's guide have loaded (or failed). */
	public boolean settled() {
		return status == null && (selected == null || detail != null || detailStatus != null && !detailStatus.startsWith("Loading"));
	}

	public boolean hasRows() {
		return !visible.isEmpty();
	}

	@Override
	protected void init() {
		int m = Themes.current().hasFrame ? 14 : 8;
		lx0 = m;
		ly0 = m;
		ly1 = height - m;
		lx1 = Math.max(280, (int) (width * 0.55));
		rx0 = lx1 + (Themes.current().hasFrame ? 3 : 6);
		rx1 = width - m;
		listTop = ly0 + 70;
		detailBottom = ly1 - 40;

		searchBox = new EditBox(font, lx1 - 112, ly0 + 40, 104, 12, Component.literal("Search"));
		searchBox.setHint(Component.literal("Search flows, crops…"));
		searchBox.setMaxLength(64);
		searchBox.setValue(search);
		searchBox.setResponder(text -> {
			search = text;
			listScroll = 0;
			applyFilter();
		});
		searchBox.visible = tab == Tab.FLOWS;
		addRenderableWidget(searchBox);
	}

	// ---- Data --------------------------------------------------------------------------------------------------

	private void reload(boolean force) {
		ModConfig cfg = ModConfig.get();
		int token = ++requestToken;
		status = "Loading the rankings…";
		SkyShardsApi.list(cfg.board, cfg.kit, cfg.every, cfg.plotsFilter, force).whenComplete((list, err) -> Minecraft.getInstance().execute(() -> {
			if (token != requestToken) return;
			if (err != null) {
				status = "Couldn't reach api.skyshards.com: " + rootMessage(err);
				entries = new ArrayList<>();
			} else {
				entries = new ArrayList<>(list);
				status = null;
			}
			applyFilter();
			if (selected != null) {
				for (FlowEntry e : entries) if (e.id.equals(selected.id)) selected = e;
			}
			if (selected == null && !visible.isEmpty()) reopenLast();
		}));
	}

	/** First load after opening: go back to the flow that was showing last time, or the top one. */
	private void reopenLast() {
		String id = ModConfig.get().lastFlowId;
		FlowEntry last = null;
		for (FlowEntry e : visible) if (e.id.equals(id)) last = e;
		if (last == null) {
			select(visible.getFirst());
			return;
		}
		if (last.id.equals(memFlowId)) restoreFlowId = last.id;
		if (memListScroll >= 0) listScroll = memListScroll;
		else scrollToSelected = true;
		select(last);
	}

	private static String rootMessage(Throwable t) {
		while (t.getCause() != null) t = t.getCause();
		return t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
	}

	private void applyFilter() {
		List<FlowEntry> out = new ArrayList<>();
		for (FlowEntry e : entries) if (e.matches(search)) out.add(e);
		Comparator<FlowEntry> cmp = switch (ModConfig.get().sort) {
			case "uptime" -> Comparator.comparingDouble((FlowEntry e) -> -e.uptime);
			case "effort" -> Comparator.comparingDouble((FlowEntry e) -> e.verified() ? e.effortAvg : Double.MAX_VALUE);
			case "likes" -> Comparator.comparingInt((FlowEntry e) -> -e.likes);
			default -> Comparator.comparingDouble((FlowEntry e) -> -e.coinsPerDay);
		};
		out.sort(Comparator.comparing((FlowEntry e) -> !e.verified()).thenComparing(cmp));
		visible = out;
	}

	private void select(FlowEntry e) {
		if (e == null) return;
		if (selected != null && selected.id.equals(e.id) && detail != null) {
			selected = e;
			return;
		}
		selected = e;
		ModConfig.get().lastFlowId = e.id;
		detail = null;
		detailScroll = 0;
		selectedPlot = 0;
		selectedStep = 0;
		detailStatus = "Loading the guide…";
		String id = e.id;
		SkyShardsApi.detail(id).whenComplete((d, err) -> Minecraft.getInstance().execute(() -> {
			if (selected == null || !selected.id.equals(id)) return;
			if (err != null) {
				detailStatus = "Couldn't load the guide: " + rootMessage(err);
				return;
			}
			detail = d;
			detailStatus = null;
			if (!d.plots.isEmpty()) selectedStep = Math.max(0, Math.min(d.plots.getFirst().startIndex, d.plots.getFirst().steps.size() - 1));
			if (id.equals(restoreFlowId)) {
				restoreFlowId = null;
				if (memPlot < d.plots.size()) {
					selectedPlot = memPlot;
					if (memStep < d.plots.get(memPlot).steps.size()) selectedStep = memStep;
				}
				detailScroll = memDetailScroll;
			}
		}));
	}

	private void setEvery(int every) {
		ModConfig.get().every = every;
		ModConfig.save();
		reload(false);
	}

	private void stepEvery(int dir) {
		int[] values = ModConfig.EVERY_VALUES;
		int idx = 0;
		for (int i = 0; i < values.length; i++) if (values[i] == ModConfig.get().every) idx = i;
		setEvery(values[Math.max(0, Math.min(values.length - 1, idx + dir))]);
	}

	private void showToast(String text) {
		toast = text;
		toastUntil = System.currentTimeMillis() + 2500;
	}

	private void cycleTheme() {
		Theme next = Themes.next();
		Themes.select(next.id);
		ModConfig.get().theme = next.id;
		ModConfig.save();
		rebuildWidgets();
		showToast("Theme: " + next.name);
	}

	// ---- Drawing -----------------------------------------------------------------------------------------------

	@Override
	protected void draw(Gfx g, int mx, int my, float delta) {
		hits.begin();
		Painter p = new Painter(g, hits, mx, my);
		Theme t = p.t;
		p.backdrop(width, height);
		if (t.hasFrame) p.frame(lx0 - 8, ly0 - 8, rx1 + 8, ly1 + 8);
		p.panel(t.panel, lx0, ly0, lx1, ly1);
		p.panel(t.panel2, rx0, ly0, rx1, ly1);
		header(p);
		if (tab == Tab.FLOWS) {
			filters(p);
			list(p);
			detail(p);
		} else {
			sessions(p);
			trackerSummary(p);
		}
		searchBox.visible = tab == Tab.FLOWS;
		searchBox.setTextColor(t.text);
	}

	@Override
	protected void drawOverlay(Gfx g, int mx, int my, float delta) {
		Theme t = Themes.current();
		if (toast != null && System.currentTimeMillis() < toastUntil) {
			int w = g.width(toast) + 12, x = (width - w) / 2, y = height - 24;
			g.fill(x, y, x + w, y + 14, Painter.alpha(t.hudFill, 0xF0));
			new Painter(g, new Hits(), mx, my).border(x, y, x + w, y + 14, t.accentPrimary);
			g.text(toast, x + 6, y + 3, t.hudAccent, false);
		}
		List<Component> tip = hits.tooltipAt(mx, my);
		if (tip != null) g.tooltip(tip, mx, my);
	}

	private void header(Painter p) {
		Theme t = p.t;
		p.title(tab == Tab.FLOWS ? t.title : t.titleTracker, lx0 + 8, ly0 + 7);
		String sub = tab == Tab.FLOWS ? t.subtitle : "your logged harvests";
		int titleW = p.g.width(tab == Tab.FLOWS ? t.title : t.titleTracker) + 16;
		int x = lx1 - 8;
		x -= p.g.width(t.chipLabel("◐ " + t.name)) + 8;
		p.chip(x, ly0 + 6, "◐ " + t.name, false, t.accentPrimary, this::cycleTheme);
		x -= p.g.width(t.chipLabel("Tracker")) + 8 + 3;
		p.chip(x, ly0 + 6, "Tracker", tab == Tab.TRACKER, t.accentBoard, () -> switchTab(Tab.TRACKER));
		x -= p.g.width(t.chipLabel("Flows")) + 8 + 3;
		p.chip(x, ly0 + 6, "Flows", tab == Tab.FLOWS, t.accentBoard, () -> switchTab(Tab.FLOWS));
		x -= p.g.width(t.chipLabel("⚙")) + 8 + 3;
		p.chip(x, ly0 + 6, "⚙", false, t.accentPrimary, () -> Platform.setScreen(new SettingsScreen(this)));
		p.g.text(p.g.clip(sub, x - lx0 - 16 - titleW), lx0 + 8 + titleW, ly0 + 8, t.textFaint, false);
	}

	private void switchTab(Tab tab) {
		this.tab = tab;
		ModConfig.get().lastTab = tab.name();
		searchBox.visible = tab == Tab.FLOWS;
		if (tab != Tab.FLOWS) searchBox.setFocused(false);
	}

	private void filters(Painter p) {
		ModConfig cfg = ModConfig.get();
		Theme t = p.t;
		int y = ly0 + 24, x = lx0 + 8;
		x += p.chip(x, y, "Ironman", "ironman".equals(cfg.board), t.accentBoard, () -> setBoard("ironman")) + 2;
		x += p.chip(x, y, "Normal", "normal".equals(cfg.board), t.accentBoard, () -> setBoard("normal")) + 6;
		for (String[] s : new String[][]{{"coins", "Coins"}, {"uptime", "Uptime"}, {"effort", "Effort"}, {"likes", "Likes"}}) {
			x += p.chip(x, y, s[1], s[0].equals(cfg.sort), t.accentSort, () -> setSort(s[0])) + 2;
		}
		x += 4;
		int right = lx1 - 8;
		int everyW = p.g.width("every " + cfg.every) + 40;
		for (int n = 0; n <= 3; n++) {
			int plots = n;
			String label = n == 0 ? "Any" : n + (n == 1 ? " plot" : " plots");
			if (x + p.g.width(t.chipLabel(label)) + 8 > right - everyW - 4) break;
			x += p.chip(x, y, label, cfg.plotsFilter == n, t.accentPlots, () -> {
				cfg.plotsFilter = plots;
				ModConfig.save();
				reload(false);
			}) + 2;
		}
		p.chip(right - 12, y, "+", false, t.text, () -> stepEvery(1));
		String every = "every " + cfg.every;
		int ex = right - 16 - p.g.width(every);
		p.g.text(every, ex, y + 2, t.text, false);
		p.chip(ex - 16, y, "-", false, t.text, () -> stepEvery(-1));
		hits.add(ex, y, p.g.width(every), 12, null, List.of(
				Component.literal("Growth cycles between your logins"),
				Component.literal("§7Every 1 = you harvest every cycle (~" + Math.round(cfg.cycleMinutes) + " min)."),
				Component.literal("§7Coins/day are SkyShards' simulation at this frequency.")));

		int y2 = ly0 + 40, x2 = lx0 + 8;
		if ("ironman".equals(cfg.board)) {
			x2 += p.chip(x2, y2, (cfg.kit ? "☑ " : "☐ ") + "Have starting items", cfg.kit, t.accentBoard, () -> {
				cfg.kit = !cfg.kit;
				ModConfig.save();
				reload(false);
			}) + 3;
		}
		x2 += p.chip(x2, y2, "⟳", false, t.text, () -> reload(true)) + 6;
		if (status == null) p.g.text(visible.size() + " flows", x2, y2 + 2, t.textFaint, false);
	}

	private void setBoard(String board) {
		ModConfig.get().board = board;
		ModConfig.save();
		reload(false);
	}

	private void setSort(String sort) {
		ModConfig.get().sort = sort;
		ModConfig.save();
		applyFilter();
	}

	private int coinsRight() {
		return lx1 - 8;
	}

	private void list(Painter p) {
		Theme t = p.t;
		Gfx g = p.g;
		int x0 = lx0 + 4, x1 = lx1 - 4, y0 = listTop, y1 = ly1 - 4;
		int perRight = coinsRight() - 44, upRight = perRight - 46;
		int upWidth = t.uptimeStyle == Theme.UptimeStyle.BAR ? 64 : 30;
		g.fill(x0, y0 - 2, x1, y0 - 1, Painter.alpha(t.chipBorder, 0x80));
		p.label("#", x0 + 4, y0 - 11);
		p.label("Flow", x0 + 40, y0 - 11);
		String upL = t.label("Uptime"), tgL = t.label("Target"), cL = t.label("Coins/d");
		g.text(upL, upRight - g.width(upL), y0 - 11, t.label, false);
		g.text(tgL, perRight - g.width(tgL), y0 - 11, t.label, false);
		g.text(cL, coinsRight() - g.width(cL), y0 - 11, t.label, false);
		if (status != null) {
			int yy = y0 + 6;
			for (FormattedCharSequence line : g.wrap(status, x1 - x0 - 12)) {
				g.text(line, x0 + 6, yy, t.textSecondary, false);
				yy += 10;
			}
			return;
		}
		if (visible.isEmpty()) {
			g.text("No flows match.", x0 + 6, y0 + 6, t.textSecondary, false);
			return;
		}
		double max = Math.max(0, visible.size() * ROW_H - (y1 - y0));
		if (scrollToSelected && selected != null) {
			// Reopened on a flow further down: put it in the middle of the list
			scrollToSelected = false;
			int idx = visible.indexOf(selected);
			if (idx >= 0) listScroll = idx * ROW_H - (y1 - y0) / 2.0 + ROW_H / 2.0;
		}
		listScroll = Math.max(0, Math.min(listScroll, max));
		g.scissor(x0 - 1, y0, x1 + 1, y1);
		int first = (int) (listScroll / ROW_H);
		boolean mouseIn = p.my >= y0 && p.my < y1;
		for (int i = first; i < visible.size(); i++) {
			int ry = y0 + i * ROW_H - (int) listScroll;
			if (ry > y1) break;
			FlowEntry e = visible.get(i);
			boolean sel = selected != null && selected.id.equals(e.id);
			boolean hover = mouseIn && p.hover(x0, ry, x1 - x0, ROW_H);
			p.row(x0, ry, x1, ROW_H, i, sel, hover);
			int rank = i + 1;
			g.text(t.rank(rank), x0 + 4, ry + 3, t.rankColorFor(rank), t.textShadow);
			int nx = x0 + 28;
			String rarity = rarityName(e.mainTarget);
			int color = t.rarityColor(rarity);
			nx += p.marker(nx, ry + 3, color);
			p.icon(e.mainTarget, nx, ry + 1, 11);
			nx += 14;
			g.text(g.clip(e.title, upRight - upWidth - 6 - nx), nx, ry + 3, color, t.textShadow);
			if (e.verified()) {
				p.uptime(upRight, ry + 3, upWidth, e.uptime);
				if (e.mainTarget != null) p.rightText(Fmt.amount(e.mainTargetPerDay) + "/d", perRight, ry + 3, t.textSecondary);
				p.rightText(Fmt.coins(e.coinsPerDay), coinsRight(), ry + 3, t.coins);
			} else p.rightText("—", coinsRight(), ry + 3, t.textFaint);
			List<Component> tip = null;
			if (hover) {
				tip = new ArrayList<>();
				tip.add(Component.literal(e.title));
				tip.add(Component.literal("§7by " + e.author + " · ♥ " + e.likes + " · " + e.plots + " plots"));
				if (e.verified()) tip.add(Component.literal("§6" + Fmt.coins(e.coinsPerDay) + " coins/day §7at every " + ModConfig.get().every));
				else tip.add(Component.literal("§cNot verified at this frequency yet"));
				if (!e.excerpt.isBlank()) {
					String ex = Fmt.plainMarkdown(e.excerpt).replace('\n', ' ');
					tip.add(Component.literal("§8" + (ex.length() > 160 ? ex.substring(0, 157) + "…" : ex)));
				}
			}
			int hy = Math.max(ry, y0), hh = Math.min(ry + ROW_H, y1) - hy;
			hits.add(x0, hy, x1 - x0, hh, () -> select(e), tip);
		}
		g.endScissor();
		p.scrollbar(x1 - 2, y0, y1, listScroll, max);
	}

	private static String rarityName(String itemId) {
		GameData.Rarity r = GameData.rarity(itemId);
		return r == GameData.Rarity.NONE ? null : r.name();
	}

	// ---- Detail ------------------------------------------------------------------------------------------------

	private void detail(Painter p) {
		Theme t = p.t;
		Gfx g = p.g;
		int x0 = rx0 + 8, x1 = rx1 - 8, top = ly0 + 6, bottom = detailBottom;
		if (selected == null) {
			g.text(status == null ? "Pick a flow on the left." : "", x0, top + 4, t.textSecondary, false);
			buttons(p);
			return;
		}
		FlowEntry e = selected;
		int w = x1 - x0;
		boolean inside = p.mx >= rx0 && p.mx < rx1 && p.my >= top && p.my < bottom;
		g.scissor(rx0 + 1, top, rx1 - 1, bottom);
		int y = top - (int) detailScroll, startY = y;
		ModConfig cfg = ModConfig.get();

		// header: marker, title, big coins
		String coins = e.verified() ? Fmt.coins(e.coinsPerDay) : "—";
		int coinsW = (int) (g.width(coins) * 1.5f);
		int color = t.rarityColor(rarityName(e.mainTarget));
		int tx = x0 + p.marker(x0, y + 4, color);
		p.icon(e.mainTarget, tx, y + 1, 14);
		tx += 17;
		int stampW = t.stamp && e.verified() ? g.width("VERIFIED") + 18 : 0;
		g.text(g.clip(e.title, x1 - coinsW - 8 - stampW - tx), tx, y + 4, color, t.textShadow);
		if (stampW > 0) p.stamp(x1 - coinsW - stampW, y - 2, "VERIFIED", "every " + cfg.every);
		g.push();
		g.translate(x1 - coinsW, y);
		g.scale(1.5f);
		g.text(coins, 0, 0, t.coins, t.textShadow);
		g.pop();
		y += 15;
		String by = "#" + (visible.indexOf(e) + 1) + " · by " + e.author + " · ♥ " + e.likes + " · " + e.plots + (e.plots == 1 ? " plot" : " plots");
		g.text(g.clip(by, w - 70), x0, y, t.textFaint, false);
		p.rightText("coins/day", x1, y, t.textFaint);
		y += 13;

		// stat tiles
		if (e.verified()) {
			int tw = (w - 8) / 3;
			String target = e.mainTarget == null ? "Target" : GameData.name(e.mainTarget);
			p.tile(x0, y, x0 + tw, y + 25, "Uptime", Fmt.percent(e.uptime), p.uptimeColor(e.uptime));
			p.tile(x0 + tw + 4, y, x0 + 2 * tw + 4, y + 25, target, Fmt.amount(e.mainTargetPerDay) + " / day", color);
			p.tile(x0 + 2 * tw + 8, y, x1, y + 25, "Effort", Fmt.amount(e.effortAvg) + " / login", t.text);
			y += 31;
		} else {
			g.text("Not verified at every " + cfg.every + " yet.", x0, y, t.bad, false);
			y += 12;
		}

		// guide: grid + steps
		y = guide(p, x0, x1, y, inside);

		// chart
		if (!e.curve.isEmpty()) {
			y += 4;
			p.label("Coins/day by login frequency", x0, y);
			y += 10;
			List<Painter.Point> points = new ArrayList<>();
			List<Integer> evs = new ArrayList<>();
			for (int every : ModConfig.EVERY_VALUES) {
				double c = e.coinsAtEvery(every);
				if (c < 0) continue;
				points.add(new Painter.Point(String.valueOf(every), c, Fmt.coins(c), every == cfg.every));
				evs.add(every);
			}
			p.chart(x0, y, w, 62, points, inside ? i -> setEvery(evs.get(i)) : null);
			y += 66;
		}

		// what it uses
		if (!e.inputs.isEmpty()) y = itemLine(p, "Uses", e.inputs.stream().map(GameData::name).toList(), x0, x1, y);
		if (!e.startingItems.isEmpty()) {
			List<String> kit = new ArrayList<>();
			e.startingItems.forEach((k, v) -> kit.add(Math.round(v) + " " + GameData.name(k)));
			y = itemLine(p, "Start with", kit, x0, x1, y);
		}
		if (detail != null) {
			String desc = Fmt.plainMarkdown(detail.description).strip();
			if (!desc.isEmpty()) {
				y += 4;
				p.label("Notes", x0, y);
				y += 10;
				for (FormattedCharSequence line : g.wrap(desc, w)) {
					g.text(line, x0, y, t.text, false);
					y += 10;
				}
			}
			y = scriptNotes(p, x0, x1, y);
		} else if (detailStatus != null) {
			g.text(detailStatus, x0, y + 2, t.textSecondary, false);
			y += 14;
		}

		int contentH = y - startY + 6;
		g.endScissor();
		double max = Math.max(0, contentH - (bottom - top));
		detailScroll = Math.max(0, Math.min(detailScroll, max));
		p.scrollbar(rx1 - 4, top, bottom, detailScroll, max);
		buttons(p);
	}

	private int itemLine(Painter p, String label, List<String> parts, int x0, int x1, int y) {
		String text = p.t.label(label) + "  " + String.join(", ", parts);
		for (FormattedCharSequence line : p.g.wrap(text, x1 - x0)) {
			p.g.text(line, x0, y, p.t.textSecondary, false);
			y += 10;
		}
		return y + 2;
	}

	private int guide(Painter p, int x0, int x1, int y, boolean inside) {
		Theme t = p.t;
		Gfx g = p.g;
		if (detail == null || detail.plots.isEmpty()) return y;
		if (selectedPlot >= detail.plots.size()) selectedPlot = 0;
		FlowDetail.PlotFlow plot = detail.plots.get(selectedPlot);
		if (plot.steps.isEmpty()) return y;
		if (selectedStep >= plot.steps.size()) selectedStep = 0;
		FlowDetail.Step step = plot.steps.get(selectedStep);

		int cell = Math.max(8, Math.min(13, (x1 - x0) / 24));
		int gw = cell * Layout.SIZE + 4;
		int infoX = x0 + gw + 8;
		boolean side = x1 - infoX >= 110;
		int gy = y;
		if (step.layout != null) drawLayout(p, step.layout, x0 + 2, gy + 2, cell, inside);
		else g.text("No picture", x0, gy + 4, t.textFaint, false);

		int iy = side ? y : y + gw + 4;
		int ix = side ? infoX : x0;
		int cx = ix;
		for (int i = 0; i < detail.plots.size(); i++) {
			int idx = i;
			cx += p.chip(cx, iy, "Plot " + detail.plots.get(i).id, selectedPlot == i, t.accentPlots, inside ? () -> {
				selectedPlot = idx;
				FlowDetail.PlotFlow pf = detail.plots.get(idx);
				selectedStep = pf.steps.isEmpty() ? 0 : Math.max(0, Math.min(pf.startIndex, pf.steps.size() - 1));
			} : null) + 2;
		}
		iy += 15;
		if (plotsIdentical()) {
			g.text(t.label("same on every plot"), ix, iy, t.textFaint, false);
			iy += 10;
		}
		for (int i = 0; i < plot.steps.size(); i++) {
			boolean sel = i == selectedStep;
			int rowY = iy;
			boolean hover = inside && p.hover(ix, rowY, x1 - ix, 11);
			if (sel) g.fill(ix, rowY - 1, x1, rowY + 10, Painter.alpha(t.accentPrimary, 0x30));
			else if (hover) g.fill(ix, rowY - 1, x1, rowY + 10, t.rowHover);
			String label = (i + 1) + ". " + plot.steps.get(i).title(i);
			g.text(g.clip(label, x1 - ix - 4), ix + 2, rowY, sel ? t.accentPrimary : t.text, false);
			int idx = i;
			if (inside) hits.add(ix, rowY - 1, x1 - ix, 11, () -> selectedStep = idx, null);
			iy += 11;
		}
		iy += 3;
		if (step.layout != null) {
			iy = counts(p, "Spawns", step.layout.counts(true), ix, x1, iy);
			iy = counts(p, "Place", step.layout.counts(false), ix, x1, iy);
		}
		y = Math.max(side ? gy + gw : iy, iy) + 4;
		if (!side) y = iy + 2;
		if (step.note != null && !step.note.isBlank()) {
			for (FormattedCharSequence line : g.wrap(step.note, x1 - x0)) {
				g.text(line, x0, y, t.warn, false);
				y += 10;
			}
		}
		for (String exit : step.exits) {
			for (FormattedCharSequence line : g.wrap("→ " + exit, x1 - x0)) {
				g.text(line, x0, y, t.textSecondary, false);
				y += 10;
			}
		}
		return y + 2;
	}

	private int counts(Painter p, String label, Map<String, Integer> counts, int x0, int x1, int y) {
		if (counts.isEmpty()) return y;
		p.label(label, x0, y);
		y += 10;
		for (Map.Entry<String, Integer> e : counts.entrySet()) {
			p.icon(e.getKey(), x0, y - 1, 9);
			String s = e.getValue() + "× " + GameData.name(e.getKey());
			p.g.text(p.g.clip(s, x1 - x0 - 12), x0 + 11, y, p.t.rarityColor(rarityName(e.getKey())), false);
			y += 10;
		}
		return y + 2;
	}

	private int scriptNotes(Painter p, int x0, int x1, int y) {
		if (detail.plots.isEmpty()) return y;
		FlowDetail.PlotFlow plot = detail.plots.get(Math.min(selectedPlot, detail.plots.size() - 1));
		List<String> notes = !plot.scriptNotes.isEmpty() ? plot.scriptNotes : detail.scriptNotes;
		if (notes.isEmpty()) return y;
		y += 4;
		p.label("Author's script notes", x0, y);
		y += 10;
		for (String note : notes) {
			if (note.isBlank()) {
				y += 4;
				continue;
			}
			for (FormattedCharSequence line : p.g.wrap(note, x1 - x0)) {
				p.g.text(line, x0, y, p.t.textFaint, false);
				y += 10;
			}
		}
		return y;
	}

	private boolean plotsIdentical() {
		if (detail == null || detail.plots.size() < 2) return false;
		List<String> first = codes(detail.plots.getFirst());
		for (FlowDetail.PlotFlow pf : detail.plots) if (!codes(pf).equals(first)) return false;
		return true;
	}

	private static List<String> codes(FlowDetail.PlotFlow pf) {
		List<String> out = new ArrayList<>();
		for (FlowDetail.Step s : pf.steps) out.add(s.code == null ? "" : s.code);
		return out;
	}

	private void drawLayout(Painter p, Layout layout, int gx, int gy, int cell, boolean inside) {
		Theme t = p.t;
		Gfx g = p.g;
		int size = cell * Layout.SIZE;
		g.fill(gx - 2, gy - 2, gx + size + 2, gy + size + 2, t.gridFrame);
		for (int r = 0; r < Layout.SIZE; r++) {
			for (int c = 0; c < Layout.SIZE; c++) {
				g.fill(gx + c * cell, gy + r * cell, gx + (c + 1) * cell - 1, gy + (r + 1) * cell - 1, (r + c) % 2 == 0 ? t.gridCellA : t.gridCellB);
			}
		}
		if ((t.gridRuled >>> 24) != 0) {
			for (int i = 0; i <= Layout.SIZE; i++) {
				g.fill(gx + i * cell - 1, gy - 1, gx + i * cell, gy + size, t.gridRuled);
				g.fill(gx - 1, gy + i * cell - 1, gx + size, gy + i * cell, t.gridRuled);
			}
		}
		for (Layout.Placement pl : layout.placements()) {
			int px = gx + pl.col() * cell, py = gy + pl.row() * cell;
			int span = Math.min(pl.size(), Layout.SIZE - Math.max(pl.row(), pl.col())) * cell - 1;
			int color = t.rarityColor(rarityName(pl.itemId()));
			if (pl.target()) {
				switch (t.gridTarget) {
					case GLOW -> {
						g.fill(px - 1, py - 1, px + span + 1, py + span + 1, Painter.alpha(color, 0x40));
						g.fill(px, py, px + span, py + span, Painter.alpha(color, 0x30));
						p.border(px, py, px + span, py + span, color);
					}
					case INSET -> {
						g.fill(px, py, px + span, py + span, color);
						p.border(px + 1, py + 1, px + span - 1, py + span - 1, t.gridCellA);
					}
					case OUTLINE -> {
						g.fill(px, py, px + span, py + span, Painter.alpha(color, 0x18));
						p.border(px, py, px + span, py + span, color);
						p.border(px - 1, py - 1, px + span + 1, py + span + 1, Painter.alpha(color, 0x50));
					}
				}
			} else {
				p.icon(pl.itemId(), px, py, Math.max(6, span));
			}
			if (inside && p.hover(px, py, span, span)) {
				g.fill(px, py, px + span, py + span, 0x40FFFFFF);
				hits.add(px, py, span, span, null, List.of(
						Component.literal(GameData.name(pl.itemId())),
						Component.literal(pl.target() ? "§7Leave empty: spawns here" : "§7Place here"),
						Component.literal("§8row " + (pl.row() + 1) + ", column " + (pl.col() + 1))));
			}
		}
	}

	private FlowDetail.Step currentStep() {
		if (detail == null || detail.plots.isEmpty()) return null;
		FlowDetail.PlotFlow plot = detail.plots.get(Math.min(selectedPlot, detail.plots.size() - 1));
		if (plot.steps.isEmpty()) return null;
		return plot.steps.get(Math.min(selectedStep, plot.steps.size() - 1));
	}

	private void buttons(Painter p) {
		Theme t = p.t;
		int x = rx0 + 8, y = detailBottom + 4;
		p.g.fill(rx0 + 2, detailBottom, rx1 - 2, detailBottom + 1, Painter.alpha(t.chipBorder, 0x80));
		FlowDetail.Step step = currentStep();
		boolean canPaste = step != null && step.code != null;
		FlowDetail shownDetail = detail;
		int shownPlot = selectedPlot, shownStep = selectedStep;
		x += p.button(x, y, 76, "Show on plot", t.accentPrimary, true, canPaste, () -> {
			onClose();
			Hologram.show(shownDetail, shownPlot, shownStep);
		}, "Stand on your greenhouse plot: Skyblocker draws this step's layout there. Then use the hologram keys (Controls → Greenhouse Tool) to rotate it or switch layouts.") + 3;
		x += p.iconButton(x, y, Painter.ICON_ROTATE_LEFT, true, () -> Hologram.rotate(true), "Rotate the preview left") + 2;
		x += p.iconButton(x, y, Painter.ICON_ROTATE_RIGHT, true, () -> Hologram.rotate(false), "Rotate the preview right") + 2;
		x += p.iconButton(x, y, Painter.ICON_MIRROR, true, Hologram::mirror, "Mirror the preview") + 2;
		p.button(x, y, 16, "✕", t.accentDanger, false, true, Hologram::clear, "Remove the preview");

		int y2 = y + 18, x2 = rx0 + 8;
		x2 += p.button(x2, y2, 54, "Copy link", t.text, false, selected != null, () -> {
			Platform.copy(selected.siteLink());
			showToast("Copied " + selected.siteLink());
		}, "The flow's page on greenhouse.skyshards.com") + 3;
		p.button(x2, y2, 54, "Copy layout", t.text, false, canPaste, () -> {
			Platform.copy(step.designerLink());
			showToast("Copied this step's Designer link");
		}, "This step's SkyShards Designer link");
		boolean tracking = selected != null && selected.id.equals(ModConfig.get().activeFlowId);
		String label = tracking ? "✔ Tracking" : "Track this flow";
		int tw = Math.max(70, p.g.width(t.chipLabel(label)) + 12);
		p.button(rx1 - 8 - tw, y2, tw, label, t.accentGold, true, selected != null, () -> {
			ModConfig cfg = ModConfig.get();
			cfg.activeFlowId = selected.id;
			cfg.activeFlowTitle = selected.title;
			cfg.activeFlowExpected = selected.coinsPerDay;
			ModConfig.save();
			showToast("Tracking " + selected.title + " at every " + cfg.every);
		}, "Shows this flow on the HUD and compares your harvests with it");
	}

	// ---- Tracker -----------------------------------------------------------------------------------------------

	private void sessions(Painter p) {
		Theme t = p.t;
		Gfx g = p.g;
		List<TrackerData.Session> sessions = TrackerData.get().sessions;
		int x0 = lx0 + 4, x1 = lx1 - 4, y0 = ly0 + 34, y1 = ly1 - 4;
		g.fill(x0, y0 - 4, x1, y0 - 3, Painter.alpha(t.chipBorder, 0x80));
		if (sessions.isEmpty()) {
			int yy = y0 + 6;
			for (FormattedCharSequence line : g.wrap("No harvests logged yet. Harvest your greenhouse and the tracker picks it up: it watches what you break on a greenhouse plot and the items and [Sacks] messages that follow.", x1 - x0 - 12)) {
				g.text(line, x0 + 6, yy, t.textSecondary, false);
				yy += 10;
			}
			return;
		}
		double max = Math.max(0, sessions.size() * ROW_H - (y1 - y0));
		trackerScroll = Math.max(0, Math.min(trackerScroll, max));
		g.scissor(x0 - 1, y0, x1 + 1, y1);
		LocalDate today = LocalDate.now();
		for (int n = 0; n < sessions.size(); n++) {
			int i = sessions.size() - 1 - n;
			TrackerData.Session s = sessions.get(i);
			int ry = y0 + n * ROW_H - (int) trackerScroll;
			if (ry + ROW_H < y0) continue;
			if (ry > y1) break;
			boolean hover = p.my >= y0 && p.my < y1 && p.hover(x0, ry, x1 - x0, ROW_H);
			p.row(x0, ry, x1, ROW_H, n, selectedSession == i, hover);
			var when = Instant.ofEpochMilli(s.start).atZone(ZoneId.systemDefault());
			g.text(when.toLocalDate().equals(today) ? "Today " + TIME.format(when) : DATE.format(when), x0 + 5, ry + 3, t.text, t.textShadow);
			String top = topItem(s);
			if (top != null) {
				p.icon(top, x0 + 86, ry + 1, 11);
				g.text(g.clip(GameData.name(top), x1 - x0 - 210), x0 + 100, ry + 3, t.textSecondary, false);
			}
			p.rightText(s.cells + " plants", x1 - 56, ry + 3, t.textFaint);
			p.rightText(Fmt.coins(s.value()), x1 - 5, ry + 3, t.coins);
			int idx = i;
			hits.add(x0, Math.max(ry, y0), x1 - x0, Math.min(ry + ROW_H, y1) - Math.max(ry, y0), () -> selectedSession = selectedSession == idx ? -1 : idx, null);
		}
		g.endScissor();
		p.scrollbar(x1 - 2, y0, y1, trackerScroll, max);
	}

	private static String topItem(TrackerData.Session s) {
		String best = null;
		double bestValue = -1;
		for (Map.Entry<String, Double> e : s.items.entrySet()) {
			double v = e.getValue() * Math.max(Prices.price(e.getKey()), GameData.isMutation(e.getKey()) ? 1e9 : 0);
			if (v > bestValue) {
				bestValue = v;
				best = e.getKey();
			}
		}
		return best;
	}

	private void trackerSummary(Painter p) {
		Theme t = p.t;
		Gfx g = p.g;
		ModConfig cfg = ModConfig.get();
		TrackerData data = TrackerData.get();
		long now = System.currentTimeMillis();
		int x0 = rx0 + 8, x1 = rx1 - 8, y = ly0 + 8, w = x1 - x0;

		long stage = HarvestTracker.nextStageAt(now);
		long harvest = HarvestTracker.nextHarvestAt();
		long dayStart = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
		Range range = Range.values()[Math.floorMod(trackerRange, Range.values().length)];
		double avg7 = data.perDay(7, now);
		double avgRange = data.perDay(range.days, now);
		int tw = (w - 4) / 2;
		p.tile(x0, y, x0 + tw, y + 25, "Next stage", stage < 0 ? "use Diagnostics Tool" : Fmt.duration(stage - now), stage < 0 ? t.textFaint : t.warn);
		p.tile(x0 + tw + 4, y, x1, y + 25, "Next harvest", harvest < 0 ? "after 1st harvest" : harvest <= now ? "READY" : Fmt.duration(harvest - now), harvest > 0 && harvest <= now ? t.good : t.warn);
		y += 29;
		p.tile(x0, y, x0 + tw, y + 25, "Today", Fmt.coins(data.valueSince(dayStart)) + " (" + data.countSince(dayStart) + ")", t.coins);
		p.tile(x0 + tw + 4, y, x1, y + 25, "Per day (" + range.shortLabel + ")", Fmt.coins(avgRange), t.coins);
		y += 31;

		g.text("Harvest every", x0, y + 2, t.textSecondary, false);
		p.chip(x1 - 12, y, "+", false, t.text, () -> stepEvery(1));
		String ev = cfg.every + (cfg.every == 1 ? " cycle" : " cycles") + " (" + Fmt.duration(cfg.every * cfg.cycleMillis()) + ")";
		p.rightText(ev, x1 - 16, y + 2, t.text);
		p.chip(x1 - 16 - g.width(ev) - 16, y, "-", false, t.text, () -> stepEvery(-1));
		y += 15;
		y = stat(p, x0, x1, y, "Growth cycle", Fmt.duration(cfg.cycleMillis()) + " (/ght cycle)", t.textFaint);
		y = stat(p, x0, x1, y, "Last 24h", Fmt.coins(data.valueSince(now - 86_400_000L)), t.coins);
		y = stat(p, x0, x1, y, "All time", Fmt.coins(data.totalValue()) + " (" + data.sessions.size() + " harvests)", t.coins);
		if (!data.sessions.isEmpty()) y = stat(p, x0, x1, y, "Per harvest", Fmt.coins(data.totalValue() / data.sessions.size()), t.coins);
		if (cfg.activeFlowTitle != null) {
			y = stat(p, x0, x1, y, "Running", cfg.activeFlowTitle, t.text);
			if (cfg.activeFlowExpected > 0) y = stat(p, x0, x1, y, "SkyShards expects", Fmt.coins(cfg.activeFlowExpected) + "/d" + (avg7 > 0 ? " (you: " + Math.round(100 * avg7 / cfg.activeFlowExpected) + "%)" : ""), t.textSecondary);
		}

		y += 4;
		p.label("Profit, " + range.label, x0, y);
		// Which period the chart and the item list show; click to switch
		String rangeChip = range.chip + "  ▸";
		p.chip(x1 - g.width(t.chipLabel(rangeChip)) - 8, y - 3, rangeChip, false, t.accentSort, () -> {
			trackerRange = (trackerRange + 1) % Range.values().length;
			chartCache = null;
		});
		y += 10;
		p.chart(x0, y, w, 58, chartPoints(data, range, now), null);
		y += 64;
		Map<String, Double> items;
		String header;
		if (selectedSession >= 0 && selectedSession < data.sessions.size()) {
			items = data.sessions.get(selectedSession).items;
			header = "Items from this harvest";
		} else {
			items = data.itemsSince(range.days >= 100_000 ? 0 : now - range.days * 86_400_000L);
			header = "Items, " + range.label;
		}
		p.label(header, x0, y);
		// What the coins are based on; click to switch
		String valueLabel = Prices.mode().label + "  ▸";
		int vw = g.width(t.chipLabel(valueLabel)) + 8;
		p.chip(x1 - vw, y - 3, valueLabel, false, t.accentSort, () -> {
			Prices.Mode next = Prices.mode().next();
			Prices.setMode(next);
			cfg.priceMode = next.name();
			ModConfig.save();
			showToast("Harvests valued at: " + next.label);
		});
		y += 13;
		List<Map.Entry<String, Double>> sorted = new ArrayList<>(items.entrySet());
		sorted.sort((a, b) -> Double.compare(b.getValue() * Prices.price(b.getKey()), a.getValue() * Prices.price(a.getKey())));
		int bottom = ly1 - 22;
		for (int i = 0; i < sorted.size(); i++) {
			Map.Entry<String, Double> e = sorted.get(i);
			if (y > bottom - 12) {
				g.text("+" + (sorted.size() - i) + " more", x0, y, t.textFaint, false);
				break;
			}
			p.icon(e.getKey(), x0, y - 1, 10);
			g.text(g.clip(Fmt.count(e.getValue()) + "× " + GameData.name(e.getKey()), w - 60), x0 + 13, y, t.rarityColor(rarityName(e.getKey())), false);
			boolean priced = Prices.isPriced(e.getKey());
			p.rightText(priced ? Fmt.coins(e.getValue() * Prices.price(e.getKey())) : Prices.mode() == Prices.Mode.NPC ? "no NPC price" : "no price", x1, y, priced ? t.coins : t.textFaint);
			y += 11;
		}

		int by = ly1 - 18, bx = x0;
		bx += p.chip(bx, by, "HUD " + (cfg.hudEnabled ? "on" : "off"), cfg.hudEnabled, t.accentBoard, () -> {
			cfg.hudEnabled = !cfg.hudEnabled;
			ModConfig.save();
		}) + 3;
		bx += p.chip(bx, by, "Garden only", cfg.hudOnlyInGarden, t.accentBoard, () -> {
			cfg.hudOnlyInGarden = !cfg.hudOnlyInGarden;
			ModConfig.save();
		}) + 3;
		bx += p.chip(bx, by, "Ready alert", cfg.alertWhenReady, t.accentBoard, () -> {
			cfg.alertWhenReady = !cfg.alertWhenReady;
			ModConfig.save();
		}) + 3;
		p.chip(bx, by, "Move HUD", false, t.accentBoard, () -> Platform.setScreen(new HudEditScreen()));
		boolean armed = System.currentTimeMillis() < resetArmedUntil;
		String reset = armed ? "Click again" : "Reset";
		p.chip(x1 - g.width(t.chipLabel(reset)) - 8, by, reset, armed, t.accentDanger, () -> {
			if (System.currentTimeMillis() < resetArmedUntil) {
				TrackerData.reset();
				selectedSession = -1;
				resetArmedUntil = 0;
				showToast("Tracker history deleted");
			} else resetArmedUntil = System.currentTimeMillis() + 4000;
		});
	}

	/** The tracker's period: chart, item list and "per day" follow it. */
	private enum Range {
		WEEK(7, "last 7 days", "7d", "7 days"),
		MONTH(30, "last 30 days", "30d", "30 days"),
		ALL(1_000_000, "all time", "all", "All time");

		final int days;
		final String label, shortLabel, chip;

		Range(int days, String label, String shortLabel, String chip) {
			this.days = days;
			this.label = label;
			this.shortLabel = shortLabel;
			this.chip = chip;
		}
	}

	/** Remembered while the game runs, like the other tabs. */
	private static int trackerRange;

	/** For tests: 0 = 7 days, 1 = 30 days, 2 = all time. */
	public static void setTrackerRange(int range) {
		trackerRange = range;
		chartCache = null;
	}
	private static List<Painter.Point> chartCache;
	private static long chartCacheAt;
	private static int chartCacheSessions = -1, chartCacheRange = -1;
	private static Prices.Mode chartCacheMode;

	/**
	 * Bars for the chosen period: one per day for 7 and 30 days; for all time one per day, per week or per month,
	 * whatever keeps it to about 30 bars. Worked out once a second, not every frame.
	 */
	private static List<Painter.Point> chartPoints(TrackerData data, Range range, long now) {
		if (chartCache != null && chartCacheRange == range.ordinal() && chartCacheSessions == data.sessions.size() && chartCacheMode == Prices.mode()
				&& now - chartCacheAt < 1000) return chartCache;
		ZoneId zone = ZoneId.systemDefault();
		LocalDate today = LocalDate.now();
		List<LocalDate> starts = new ArrayList<>();
		java.time.temporal.ChronoUnit unit = java.time.temporal.ChronoUnit.DAYS;
		if (range == Range.ALL) {
			LocalDate first = today;
			for (TrackerData.Session s : data.sessions) {
				LocalDate d = java.time.Instant.ofEpochMilli(s.end).atZone(zone).toLocalDate();
				if (d.isBefore(first)) first = d;
			}
			long spanDays = java.time.temporal.ChronoUnit.DAYS.between(first, today) + 1;
			if (spanDays <= 31) {
				for (int d = (int) Math.max(6, spanDays - 1); d >= 0; d--) starts.add(today.minusDays(d));
			} else if (spanDays <= 31 * 7) {
				unit = java.time.temporal.ChronoUnit.WEEKS;
				LocalDate week = today.minusDays(today.getDayOfWeek().getValue() - 1);
				for (LocalDate w = first.minusDays(first.getDayOfWeek().getValue() - 1); !w.isAfter(week); w = w.plusWeeks(1)) starts.add(w);
			} else {
				unit = java.time.temporal.ChronoUnit.MONTHS;
				for (LocalDate m = first.withDayOfMonth(1); !m.isAfter(today); m = m.plusMonths(1)) starts.add(m);
			}
		} else {
			for (int d = range.days - 1; d >= 0; d--) starts.add(today.minusDays(d));
		}
		int n = starts.size();
		double[] values = new double[n];
		long[] bounds = new long[n + 1];
		for (int i = 0; i < n; i++) bounds[i] = starts.get(i).atStartOfDay(zone).toInstant().toEpochMilli();
		bounds[n] = starts.get(n - 1).plus(1, unit).atStartOfDay(zone).toInstant().toEpochMilli();
		for (TrackerData.Session s : data.sessions) {
			if (s.end < bounds[0] || s.end >= bounds[n]) continue;
			int idx = java.util.Arrays.binarySearch(bounds, s.end);
			if (idx < 0) idx = -idx - 2;
			if (idx >= 0 && idx < n) values[idx] += s.value();
		}
		int maxIdx = 0;
		for (int i = 1; i < n; i++) if (values[i] > values[maxIdx]) maxIdx = i;
		// With many bars, only every few get a label (and only the best and the current one a value)
		int every = n <= 8 ? 1 : n <= 16 ? 2 : n <= 31 ? 5 : 8;
		java.time.format.DateTimeFormatter dayFmt = java.time.format.DateTimeFormatter.ofPattern("d.M.");
		java.time.format.DateTimeFormatter monthFmt = java.time.format.DateTimeFormatter.ofPattern("MMM yy", java.util.Locale.ENGLISH);
		List<Painter.Point> out = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			LocalDate d = starts.get(i);
			boolean current = i == n - 1;
			String label;
			if (current) label = unit == java.time.temporal.ChronoUnit.DAYS ? "today" : unit == java.time.temporal.ChronoUnit.WEEKS ? "this wk" : "this mo";
			else if ((n - 1 - i) % every != 0) label = "";
			else if (unit == java.time.temporal.ChronoUnit.MONTHS) label = d.format(monthFmt);
			else if (n <= 8 && unit == java.time.temporal.ChronoUnit.DAYS) label = d.getDayOfWeek().getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH);
			else label = d.format(dayFmt);
			boolean showValue = values[i] > 0 && (n <= 8 || current || i == maxIdx);
			out.add(new Painter.Point(label, values[i], showValue ? Fmt.coins(values[i]) : "", current));
		}
		chartCache = out;
		chartCacheAt = now;
		chartCacheSessions = data.sessions.size();
		chartCacheRange = range.ordinal();
		chartCacheMode = Prices.mode();
		return out;
	}

	private int stat(Painter p, int x0, int x1, int y, String label, String value, int color) {
		p.g.text(label, x0, y, p.t.textSecondary, false);
		p.rightText(p.g.clip(value, x1 - x0 - p.g.width(label) - 8), x1, y, color);
		return y + 11;
	}

	// ---- Input -------------------------------------------------------------------------------------------------

	@Override
	protected boolean click(double x, double y, int button) {
		if (button != 0) return false;
		if (hits.click(x, y)) {
			if (searchBox != null && !searchBox.isMouseOver(x, y)) searchBox.setFocused(false);
			return true;
		}
		return false;
	}

	@Override
	protected boolean scroll(double x, double y, double amount) {
		double step = amount * ROW_H * 3;
		if (x < lx1) {
			if (tab == Tab.FLOWS) listScroll -= step;
			else trackerScroll -= step;
		} else if (tab == Tab.FLOWS) detailScroll -= step;
		return true;
	}

	@Override
	protected boolean key(int keyCode) {
		if (tab != Tab.FLOWS || typing() || visible.isEmpty()) return false;
		if (keyCode != KEY_DOWN && keyCode != KEY_UP) return false;
		int idx = selected == null ? -1 : visible.indexOf(selected);
		idx = Math.max(0, Math.min(visible.size() - 1, idx + (keyCode == KEY_DOWN ? 1 : -1)));
		select(visible.get(idx));
		int listH = ly1 - 4 - listTop;
		if (idx * ROW_H < listScroll) listScroll = idx * ROW_H;
		if ((idx + 1) * ROW_H > listScroll + listH) listScroll = (idx + 1) * ROW_H - listH;
		return true;
	}

	/** For tests: picks a flow by its position in the list. */
	public void selectIndex(int index) {
		if (index >= 0 && index < visible.size()) select(visible.get(index));
	}

	public void showTab(Tab tab) {
		switchTab(tab);
	}

	public String selectedId() {
		return selected == null ? null : selected.id;
	}

	public Tab tab() {
		return tab;
	}
}
