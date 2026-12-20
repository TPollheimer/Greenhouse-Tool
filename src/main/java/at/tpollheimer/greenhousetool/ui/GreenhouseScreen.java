package at.tpollheimer.greenhousetool.ui;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import at.tpollheimer.greenhousetool.api.FlowDetail;
import at.tpollheimer.greenhousetool.api.FlowEntry;
import at.tpollheimer.greenhousetool.api.SkyShardsApi;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.data.GameData;
import at.tpollheimer.greenhousetool.data.Layout;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;
import at.tpollheimer.greenhousetool.tracker.HarvestTracker;
import at.tpollheimer.greenhousetool.tracker.TrackerData;
import at.tpollheimer.greenhousetool.util.Fmt;

/**
 * The in-game Greenhouse window: SkyShards flow rankings on the left, the selected flow's guide on the right
 * (with per-plot steps, a layout picture and the Skyblocker plot preview), and a Tracker tab for your harvests.
 */
public class GreenhouseScreen extends Screen {
	public enum Tab { FLOWS, TRACKER }

	private static final int ROW_H = 14;
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM. HH:mm");

	// state kept across resizes (init() runs again on resize)
	private Tab tab;
	private List<FlowEntry> entries = new ArrayList<>();
	private List<FlowEntry> visible = new ArrayList<>();
	private String status = "Loading the rankings…";
	private int requestToken;
	private FlowEntry selected;
	private FlowDetail detail;
	private String detailStatus;
	private int selectedPlot;
	private int selectedStep;
	private double listScroll;
	private double detailScroll;
	private int detailContentHeight;
	private double trackerScroll;
	private int selectedSession = -1;
	private String search = "";
	private String toast;
	private long toastUntil;
	private long resetArmedUntil;

	// layout, computed in init()
	private int lx0, ly0, lx1, ly1, rx0, rx1, listTop, detailBottom;
	private EditBox searchBox;
	private final List<Ui.Hit> hits = new ArrayList<>();

	public GreenhouseScreen(Tab tab) {
		super(Component.literal("Greenhouse Tool"));
		this.tab = tab;
		reload(false);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	protected void init() {
		int m = 8;
		lx0 = m;
		ly0 = m;
		ly1 = height - m;
		lx1 = Math.max(260, (int) (width * 0.55));
		rx0 = lx1 + 6;
		rx1 = width - m;
		listTop = ly0 + 58;
		detailBottom = ly1 - 38;

		searchBox = new EditBox(font, lx1 - 108, ly0 + 40, 100, 12, Component.literal("Search"));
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
		SkyShardsApi.list(cfg.board, cfg.kit, cfg.every, cfg.plotsFilter, force).whenComplete((list, err) -> minecraft().execute(() -> {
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
				FlowEntry again = null;
				for (FlowEntry e : entries) if (e.id.equals(selected.id)) again = e;
				if (again != null) selected = again;
			}
			if (selected == null && !visible.isEmpty()) select(visible.getFirst());
		}));
	}

	private net.minecraft.client.Minecraft minecraft() {
		return net.minecraft.client.Minecraft.getInstance();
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
		if (e == null || (selected != null && selected.id.equals(e.id) && detail != null)) {
			selected = e;
			return;
		}
		selected = e;
		detail = null;
		detailScroll = 0;
		selectedPlot = 0;
		selectedStep = 0;
		detailStatus = "Loading the guide…";
		String id = e.id;
		SkyShardsApi.detail(id).whenComplete((d, err) -> minecraft().execute(() -> {
			if (selected == null || !selected.id.equals(id)) return;
			if (err != null) {
				detailStatus = "Couldn't load the guide: " + rootMessage(err);
				return;
			}
			detail = d;
			detailStatus = null;
			selectedPlot = 0;
			selectedStep = 0;
			if (!d.plots.isEmpty()) selectedStep = Math.max(0, Math.min(d.plots.getFirst().startIndex, d.plots.getFirst().steps.size() - 1));
		}));
	}

	private void setEvery(int every) {
		ModConfig.get().every = every;
		ModConfig.save();
		reload(false);
	}

	private void showToast(String text) {
		toast = text;
		toastUntil = System.currentTimeMillis() + 2500;
	}

	// ---- Rendering ---------------------------------------------------------------------------------------------

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		hits.clear();
		Ui.panel(g, lx0, ly0, lx1, ly1);
		Ui.panel(g, rx0, ly0, rx1, ly1);
		drawHeader(g, mouseX, mouseY);
		if (tab == Tab.FLOWS) {
			drawFilters(g, mouseX, mouseY);
			drawList(g, mouseX, mouseY);
			drawDetail(g, mouseX, mouseY);
		} else {
			drawSessions(g, mouseX, mouseY);
			drawTrackerSummary(g, mouseX, mouseY);
		}
		searchBox.visible = tab == Tab.FLOWS;
		super.extractRenderState(g, mouseX, mouseY, delta);

		if (toast != null && System.currentTimeMillis() < toastUntil) {
			int w = font.width(toast) + 12;
			int x = (width - w) / 2, y = height - 24;
			g.fill(x, y, x + w, y + 14, 0xF0102010);
			Ui.border(g, x, y, x + w, y + 14, Ui.GREEN);
			g.text(font, toast, x + 6, y + 3, Ui.GREEN_TEXT, false);
		}
		for (Ui.Hit hit : hits) {
			if (hit.tooltip() != null && hit.contains(mouseX, mouseY)) {
				g.setComponentTooltipForNextFrame(font, hit.tooltip(), mouseX, mouseY);
				break;
			}
		}
	}

	private void drawHeader(GuiGraphicsExtractor g, int mx, int my) {
		g.text(font, tab == Tab.FLOWS ? "Leaderboard" : "Harvest tracker", lx0 + 6, ly0 + 5, 0xFFFFFFFF, true);
		String sub = tab == Tab.FLOWS ? "Community flows from greenhouse.skyshards.com, valued at NPC prices" : "Your logged greenhouse harvests";
		g.text(font, Ui.clip(font, sub, lx1 - lx0 - 120), lx0 + 6, ly0 + 16, Ui.FAINT, false);
		int x = lx1 - 6 - font.width("Tracker") - 8;
		Ui.chip(g, font, hits, x, ly0 + 5, "Tracker", tab == Tab.TRACKER, Ui.GREEN_TEXT, mx, my, () -> switchTab(Tab.TRACKER));
		x -= font.width("Flows") + 8 + 4;
		Ui.chip(g, font, hits, x, ly0 + 5, "Flows", tab == Tab.FLOWS, Ui.GREEN_TEXT, mx, my, () -> switchTab(Tab.FLOWS));
	}

	private void switchTab(Tab t) {
		tab = t;
		searchBox.visible = t == Tab.FLOWS;
		if (t != Tab.FLOWS) searchBox.setFocused(false);
	}

	private void drawFilters(GuiGraphicsExtractor g, int mx, int my) {
		ModConfig cfg = ModConfig.get();
		int y = ly0 + 26;
		int x = lx0 + 6;
		x += Ui.chip(g, font, hits, x, y, "Ironman", "ironman".equals(cfg.board), Ui.GREEN_TEXT, mx, my, () -> setBoard("ironman")) + 2;
		x += Ui.chip(g, font, hits, x, y, "Normal", "normal".equals(cfg.board), Ui.GREEN_TEXT, mx, my, () -> setBoard("normal")) + 8;
		x += Ui.chip(g, font, hits, x, y, "Coins", "coins".equals(cfg.sort), Ui.GOLD, mx, my, () -> setSort("coins")) + 2;
		x += Ui.chip(g, font, hits, x, y, "Uptime", "uptime".equals(cfg.sort), Ui.GOLD, mx, my, () -> setSort("uptime")) + 2;
		x += Ui.chip(g, font, hits, x, y, "Effort", "effort".equals(cfg.sort), Ui.GOLD, mx, my, () -> setSort("effort")) + 2;
		x += Ui.chip(g, font, hits, x, y, "Likes", "likes".equals(cfg.sort), Ui.GOLD, mx, my, () -> setSort("likes")) + 8;
		for (int p = 0; p <= 3; p++) {
			int plots = p;
			String label = p == 0 ? "Any" : p + (p == 1 ? " plot" : " plots");
			if (x + font.width(label) + 8 > lx1 - 70) break;
			x += Ui.chip(g, font, hits, x, y, label, cfg.plotsFilter == p, Ui.BLUE, mx, my, () -> {
				cfg.plotsFilter = plots;
				ModConfig.save();
				reload(false);
			}) + 2;
		}

		// Every N [-][+]  (right aligned)
		int right = lx1 - 6;
		Ui.chip(g, font, hits, right - 14, y, "+", false, Ui.TEXT, mx, my, () -> stepEvery(1));
		String everyLabel = "Every " + cfg.every;
		int ex = right - 14 - 4 - font.width(everyLabel);
		g.text(font, everyLabel, ex, y + 2, 0xFFFFFFFF, false);
		Ui.chip(g, font, hits, ex - 4 - 14, y, "-", false, Ui.TEXT, mx, my, () -> stepEvery(-1));
		hits.add(new Ui.Hit(ex, y, font.width(everyLabel), 12, null, List.of(
				Component.literal("Login frequency in growth cycles"),
				Component.literal("§7Every 1 = you harvest every cycle (~" + Math.round(cfg.cycleMinutes) + " min)."),
				Component.literal("§7Coins/day are SkyShards' simulation at this frequency."))));

		// second row: starting items toggle, refresh, status
		int y2 = ly0 + 40;
		int x2 = lx0 + 6;
		if ("ironman".equals(cfg.board)) {
			x2 += Ui.chip(g, font, hits, x2, y2, (cfg.kit ? "☑" : "☐") + " I have the starting items", cfg.kit, Ui.GREEN_TEXT, mx, my, () -> {
				cfg.kit = !cfg.kit;
				ModConfig.save();
				reload(false);
			}) + 4;
		}
		x2 += Ui.chip(g, font, hits, x2, y2, "⟳ Refresh", false, Ui.TEXT, mx, my, () -> reload(true)) + 6;
		String count = status == null ? visible.size() + " flows" : "";
		g.text(font, count, x2, y2 + 2, Ui.FAINT, false);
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

	private void stepEvery(int dir) {
		int[] values = ModConfig.EVERY_VALUES;
		int idx = 0;
		for (int i = 0; i < values.length; i++) if (values[i] == ModConfig.get().every) idx = i;
		idx = Math.max(0, Math.min(values.length - 1, idx + dir));
		setEvery(values[idx]);
	}

	private void drawList(GuiGraphicsExtractor g, int mx, int my) {
		int x0 = lx0 + 3, x1 = lx1 - 3, y0 = listTop, y1 = ly1 - 3;
		g.fill(x0, y0 - 2, x1, y0 - 1, Ui.PANEL_BORDER);
		if (status != null) {
			for (FormattedCharSequence line : Ui.wrap(font, status, x1 - x0 - 12)) {
				g.text(font, line, x0 + 6, y0 + 6, Ui.DIM, false);
				y0 += 10;
			}
			return;
		}
		if (visible.isEmpty()) {
			g.text(font, "No flows match.", x0 + 6, y0 + 6, Ui.DIM, false);
			return;
		}
		int maxScroll = Math.max(0, visible.size() * ROW_H - (y1 - y0));
		listScroll = Math.max(0, Math.min(listScroll, maxScroll));
		g.enableScissor(x0, y0, x1, y1);
		int first = (int) (listScroll / ROW_H);
		for (int i = first; i < visible.size(); i++) {
			int ry = y0 + i * ROW_H - (int) listScroll;
			if (ry > y1) break;
			drawRow(g, visible.get(i), i, x0, ry, x1, mx, my, my >= y0 && my < y1);
		}
		g.disableScissor();
		if (maxScroll > 0) {
			int trackH = y1 - y0;
			int barH = Math.max(12, trackH * trackH / (trackH + maxScroll));
			int barY = y0 + (int) ((trackH - barH) * (listScroll / maxScroll));
			g.fill(x1 - 2, barY, x1, barY + barH, 0x80FFFFFF);
		}
	}

	private void drawRow(GuiGraphicsExtractor g, FlowEntry e, int index, int x0, int y, int x1, int mx, int my, boolean mouseInList) {
		boolean isSelected = selected != null && selected.id.equals(e.id);
		boolean hover = mouseInList && mx >= x0 && mx < x1 && my >= y && my < y + ROW_H;
		if (isSelected) {
			g.fill(x0, y, x1, y + ROW_H - 1, 0x3032A852);
			Ui.border(g, x0, y, x1, y + ROW_H - 1, Ui.GREEN);
		} else if (hover) g.fill(x0, y, x1, y + ROW_H - 1, Ui.ROW_HOVER);
		else if (index % 2 == 1) g.fill(x0, y, x1, y + ROW_H - 1, 0x18FFFFFF);

		int rank = index + 1;
		int rankColor = rank == 1 ? 0xFFFFD700 : rank == 2 ? 0xFFC0C0C0 : rank == 3 ? 0xFFCD7F32 : Ui.DIM;
		g.text(font, "#" + rank, x0 + 3, y + 3, rankColor, false);
		int ix = x0 + 26;
		Ui.item(g, SkyblockerBridge.icon(e.mainTarget), ix, y + 1, 11);

		int coinsRight = x1 - 5;
		int perDayRight = coinsRight - 44;
		int uptimeRight = perDayRight - 48;
		String coins = e.verified() ? Fmt.coins(e.coinsPerDay) : "—";
		Ui.rightText(g, font, coins, coinsRight, y + 3, Ui.GOLD);
		if (e.verified() && e.mainTarget != null) Ui.rightText(g, font, Fmt.amount(e.mainTargetPerDay) + "/d", perDayRight, y + 3, Ui.TEXT);
		if (e.verified()) {
			int c = e.uptime >= 0.9 ? Ui.GREEN_TEXT : e.uptime >= 0.5 ? 0xFFFFFF55 : 0xFFFF7755;
			Ui.rightText(g, font, Fmt.percent(e.uptime), uptimeRight, y + 3, c);
		}

		int titleX = ix + 14;
		int titleW = uptimeRight - 30 - titleX;
		int color = GameData.rarity(e.mainTarget).color;
		g.text(font, Ui.clip(font, e.title, titleW), titleX, y + 3, color, false);

		if (hover) {
			List<Component> tip = new ArrayList<>();
			tip.add(Component.literal(e.title));
			tip.add(Component.literal("§7by " + e.author + " · ♥ " + e.likes + " · " + e.plots + " plots"));
			if (e.verified()) {
				tip.add(Component.literal("§6" + Fmt.coins(e.coinsPerDay) + " coins/day §7at every " + ModConfig.get().every));
				tip.add(Component.literal("§7Uptime " + Fmt.percent(e.uptime) + " · Effort " + Fmt.amount(e.effortAvg) + " actions/login"));
			} else tip.add(Component.literal("§cNot verified at this frequency yet"));
			if (!e.excerpt.isBlank()) {
				String ex = Fmt.plainMarkdown(e.excerpt).replace('\n', ' ');
				if (ex.length() > 160) ex = ex.substring(0, 157) + "…";
				tip.add(Component.literal("§8" + ex));
			}
			hits.add(new Ui.Hit(x0, y, x1 - x0, ROW_H, () -> select(e), tip));
		} else hits.add(new Ui.Hit(x0, Math.max(y, listTop), x1 - x0, Math.max(0, Math.min(ROW_H, y + ROW_H - listTop)), () -> select(e), null));
	}

	// ---- Detail / guide ----------------------------------------------------------------------------------------

	private void drawDetail(GuiGraphicsExtractor g, int mx, int my) {
		int x0 = rx0 + 6, x1 = rx1 - 6, top = ly0 + 5, bottom = detailBottom;
		if (selected == null) {
			g.text(font, "Pick a flow on the left.", x0, top + 2, Ui.DIM, false);
			return;
		}
		FlowEntry e = selected;
		int w = x1 - x0;
		boolean inside = mx >= rx0 && mx < rx1 && my >= top && my < bottom;
		g.enableScissor(rx0 + 1, top, rx1 - 1, bottom);
		int y = top - (int) detailScroll;
		int startY = y;

		// title
		Ui.item(g, SkyblockerBridge.icon(e.mainTarget), x0, y, 14);
		g.text(font, Ui.clip(font, "#" + (visible.indexOf(e) + 1) + "  " + e.title, w - 18), x0 + 18, y + 3, GameData.rarity(e.mainTarget).color, true);
		y += 17;
		g.text(font, Ui.clip(font, "by " + e.author + "  ·  ♥ " + e.likes + "  ·  " + e.plots + (e.plots == 1 ? " plot" : " plots") + (e.scripted ? "  ·  scripted" : ""), w), x0, y, Ui.DIM, false);
		y += 13;

		// numbers
		if (!e.verified()) {
			g.text(font, "Not verified at every " + ModConfig.get().every + " yet.", x0, y, Ui.RED, false);
			y += 12;
		} else {
			g.text(font, Fmt.coins(e.coinsPerDay) + " coins/day", x0, y, Ui.GOLD, true);
			g.text(font, " at every " + ModConfig.get().every + " (" + ModConfig.get().board + ", NPC prices)", x0 + font.width(Fmt.coins(e.coinsPerDay) + " coins/day"), y, Ui.FAINT, false);
			y += 11;
			g.text(font, "Uptime " + Fmt.percent(e.uptime) + "  ·  Effort " + Fmt.amount(e.effortAvg) + " actions/login", x0, y, Ui.DIM, false);
			y += 13;
		}

		// coins at each frequency
		if (!e.curve.isEmpty()) {
			g.text(font, "Coins/day by login frequency:", x0, y, Ui.FAINT, false);
			y += 10;
			int cx = x0;
			for (int every : ModConfig.EVERY_VALUES) {
				double c = e.coinsAtEvery(every);
				if (c < 0) continue;
				String label = every + ": " + Fmt.coins(c);
				int cw = font.width(label) + 8;
				if (cx + cw > x1) {
					cx = x0;
					y += 14;
				}
				boolean active = ModConfig.get().every == every;
				int ev = every;
				if (inside) Ui.chip(g, font, hits, cx, y, label, active, Ui.GOLD, mx, my, () -> setEvery(ev));
				else Ui.chip(g, font, hits, cx, y, label, active, Ui.GOLD, mx, my, null);
				cx += cw + 2;
			}
			y += 16;
		}

		// targets & inputs
		if (!e.targets.isEmpty()) {
			g.text(font, "Grows:", x0, y + 3, Ui.FAINT, false);
			int cx = x0 + font.width("Grows: ");
			for (String t : e.targets) {
				String label = GameData.name(t) + (e.produced != null && e.produced.containsKey(t) ? " " + Fmt.amount(e.produced.get(t)) + "/d" : "");
				int iw = 12 + font.width(label) + 8;
				if (cx + iw > x1) {
					cx = x0 + font.width("Grows: ");
					y += 13;
				}
				Ui.item(g, SkyblockerBridge.icon(t), cx, y + 1, 10);
				g.text(font, label, cx + 12, y + 3, GameData.rarity(t).color, false);
				cx += iw;
			}
			y += 14;
		}
		if (!e.inputs.isEmpty()) y = drawItemLine(g, "Uses:", e.inputs.stream().map(GameData::name).toList(), x0, x1, y);
		if (!e.startingItems.isEmpty()) {
			List<String> kit = new ArrayList<>();
			e.startingItems.forEach((k, v) -> kit.add(Math.round(v) + " " + GameData.name(k)));
			y = drawItemLine(g, "Start with:", kit, x0, x1, y);
		}

		// description
		y += 4;
		if (detail == null) {
			g.text(font, detailStatus == null ? "" : detailStatus, x0, y, Ui.DIM, false);
			y += 12;
		} else {
			String desc = Fmt.plainMarkdown(detail.description).strip();
			if (!desc.isEmpty()) {
				for (FormattedCharSequence line : Ui.wrap(font, desc, w)) {
					g.text(font, line, x0, y, Ui.TEXT, false);
					y += 10;
				}
				y += 4;
			}
			y = drawGuide(g, x0, x1, y, mx, my, inside);
		}
		detailContentHeight = y - startY + 6;
		g.disableScissor();

		int maxScroll = Math.max(0, detailContentHeight - (bottom - top));
		detailScroll = Math.max(0, Math.min(detailScroll, maxScroll));
		if (maxScroll > 0) {
			int trackH = bottom - top;
			int barH = Math.max(12, trackH * trackH / (trackH + maxScroll));
			int barY = top + (int) ((trackH - barH) * (detailScroll / maxScroll));
			g.fill(rx1 - 3, barY, rx1 - 1, barY + barH, 0x80FFFFFF);
		}

		drawDetailButtons(g, mx, my);
	}

	private int drawItemLine(GuiGraphicsExtractor g, String label, List<String> parts, int x0, int x1, int y) {
		String text = label + " " + String.join(", ", parts);
		for (FormattedCharSequence line : Ui.wrap(font, text, x1 - x0)) {
			g.text(font, line, x0, y, Ui.DIM, false);
			y += 10;
		}
		return y + 2;
	}

	private int drawGuide(GuiGraphicsExtractor g, int x0, int x1, int y, int mx, int my, boolean inside) {
		if (detail.plots.isEmpty()) return y;
		g.fill(x0, y, x1, y + 1, Ui.PANEL_BORDER);
		y += 5;
		g.text(font, "Guide", x0, y, 0xFFFFFFFF, true);
		y += 13;

		// plot tabs
		int cx = x0;
		boolean allSame = plotsIdentical();
		for (int i = 0; i < detail.plots.size(); i++) {
			int idx = i;
			String label = "Plot " + detail.plots.get(i).id;
			cx += Ui.chip(g, font, hits, cx, y, label, selectedPlot == i, Ui.BLUE, mx, my, inside ? () -> {
				selectedPlot = idx;
				FlowDetail.PlotFlow pf = detail.plots.get(idx);
				selectedStep = pf.steps.isEmpty() ? 0 : Math.max(0, Math.min(pf.startIndex, pf.steps.size() - 1));
			} : null) + 2;
		}
		if (allSame && detail.plots.size() > 1) g.text(font, "all plots run the same flow", cx + 4, y + 2, Ui.FAINT, false);
		y += 16;

		if (selectedPlot >= detail.plots.size()) selectedPlot = 0;
		FlowDetail.PlotFlow plot = detail.plots.get(selectedPlot);
		if (plot.steps.isEmpty()) return y;
		if (selectedStep >= plot.steps.size()) selectedStep = 0;

		// steps
		if (plot.steps.size() > 1 || plot.loop) {
			g.text(font, plot.steps.size() + " steps" + (plot.loop ? ", loops back to the start" : ""), x0, y, Ui.FAINT, false);
			y += 11;
		}
		for (int i = 0; i < plot.steps.size(); i++) {
			FlowDetail.Step step = plot.steps.get(i);
			boolean sel = i == selectedStep;
			int rowY = y;
			boolean hover = inside && mx >= x0 && mx < x1 && my >= rowY && my < rowY + 12;
			if (sel) g.fill(x0, rowY, x1, rowY + 12, 0x3032A852);
			else if (hover) g.fill(x0, rowY, x1, rowY + 12, Ui.ROW_HOVER);
			String label = (i + 1) + ". " + step.title(i) + (i == plot.startIndex && plot.steps.size() > 1 ? "  (start)" : "");
			g.text(font, Ui.clip(font, label, x1 - x0 - 6), x0 + 3, rowY + 2, sel ? Ui.GREEN_TEXT : Ui.TEXT, false);
			int idx = i;
			if (inside) hits.add(new Ui.Hit(x0, rowY, x1 - x0, 12, () -> selectedStep = idx, null));
			y += 12;
		}
		y += 4;

		FlowDetail.Step step = plot.steps.get(selectedStep);
		if (step.note != null && !step.note.isBlank()) {
			for (FormattedCharSequence line : Ui.wrap(font, step.note, x1 - x0)) {
				g.text(font, line, x0, y, 0xFFFFFF99, false);
				y += 10;
			}
			y += 2;
		}
		for (String exit : step.exits) {
			for (FormattedCharSequence line : Ui.wrap(font, exit, x1 - x0 - 6)) {
				g.text(font, line, x0 + 6, y, Ui.DIM, false);
				y += 10;
			}
		}
		y += 4;

		// layout picture
		if (step.layout != null) {
			int cell = Math.max(8, Math.min(16, (x1 - x0) / Layout.SIZE));
			int gw = cell * Layout.SIZE;
			int gx = x0 + (x1 - x0 - gw) / 2;
			drawLayout(g, step.layout, gx, y, cell, mx, my, inside);
			y += gw + 4;
			y = drawCounts(g, "Place:", step.layout.counts(false), x0, x1, y);
			y = drawCounts(g, "Spawns:", step.layout.counts(true), x0, x1, y);
			g.text(font, "North is up. Stand on the plot, then press Show on plot.", x0, y, Ui.FAINT, false);
			y += 12;
		} else {
			g.text(font, "No picture for this step.", x0, y, Ui.FAINT, false);
			y += 12;
		}

		// script notes
		List<String> notes = !plot.scriptNotes.isEmpty() ? plot.scriptNotes : detail.scriptNotes;
		if (!notes.isEmpty()) {
			y += 4;
			g.text(font, "Author's script notes", x0, y, 0xFFFFFFFF, false);
			y += 11;
			for (String note : notes) {
				if (note.isBlank()) {
					y += 5;
					continue;
				}
				for (FormattedCharSequence line : Ui.wrap(font, note, x1 - x0)) {
					g.text(font, line, x0, y, Ui.FAINT, false);
					y += 10;
				}
			}
		}
		return y;
	}

	private boolean plotsIdentical() {
		if (detail == null || detail.plots.size() < 2) return false;
		List<String> first = codes(detail.plots.getFirst());
		for (FlowDetail.PlotFlow p : detail.plots) if (!codes(p).equals(first)) return false;
		return true;
	}

	private static List<String> codes(FlowDetail.PlotFlow p) {
		List<String> out = new ArrayList<>();
		for (FlowDetail.Step s : p.steps) out.add(s.code == null ? "" : s.code);
		return out;
	}

	private void drawLayout(GuiGraphicsExtractor g, Layout layout, int gx, int gy, int cell, int mx, int my, boolean inside) {
		int size = cell * Layout.SIZE;
		g.fill(gx - 1, gy - 1, gx + size + 1, gy + size + 1, 0xFF0A0C0F);
		for (int r = 0; r < Layout.SIZE; r++) {
			for (int c = 0; c < Layout.SIZE; c++) {
				g.fill(gx + c * cell, gy + r * cell, gx + (c + 1) * cell - 1, gy + (r + 1) * cell - 1, (r + c) % 2 == 0 ? 0xFF1C2228 : 0xFF181D22);
			}
		}
		for (Layout.Placement p : layout.placements()) {
			int px = gx + p.col() * cell, py = gy + p.row() * cell;
			int span = Math.min(p.size(), Layout.SIZE - Math.max(p.row(), p.col())) * cell - 1;
			int iconSize = Math.max(6, span - 2);
			if (p.target()) {
				int color = GameData.rarity(p.itemId()).color;
				g.fill(px, py, px + span, py + span, (color & 0x00FFFFFF) | 0x28000000);
				Ui.item(g, SkyblockerBridge.icon(p.itemId()), px + 1, py + 1, iconSize);
				g.fill(px, py, px + span, py + span, 0x70000000);
				Ui.border(g, px, py, px + span, py + span, color);
			} else {
				Ui.item(g, SkyblockerBridge.icon(p.itemId()), px + 1, py + 1, iconSize);
			}
			if (inside && mx >= px && mx < px + span && my >= py && my < py + span) {
				g.fill(px, py, px + span, py + span, 0x40FFFFFF);
				hits.add(new Ui.Hit(px, py, span, span, null, List.of(
						Component.literal(GameData.name(p.itemId())),
						Component.literal(p.target() ? "§7Leave empty: spawns here" : "§7Place here"),
						Component.literal("§8row " + (p.row() + 1) + ", column " + (p.col() + 1)))));
			}
		}
	}

	private int drawCounts(GuiGraphicsExtractor g, String label, Map<String, Integer> counts, int x0, int x1, int y) {
		if (counts.isEmpty()) return y;
		g.text(font, label, x0, y + 2, Ui.FAINT, false);
		int start = x0 + font.width(label) + 4;
		int cx = start;
		for (Map.Entry<String, Integer> e : counts.entrySet()) {
			String text = e.getValue() + "× " + GameData.name(e.getKey());
			int iw = 11 + font.width(text) + 8;
			if (cx + iw > x1 && cx > start) {
				cx = start;
				y += 12;
			}
			Ui.item(g, SkyblockerBridge.icon(e.getKey()), cx, y, 10);
			g.text(font, text, cx + 11, y + 2, GameData.rarity(e.getKey()).color, false);
			cx += iw;
		}
		return y + 13;
	}

	private FlowDetail.Step currentStep() {
		if (detail == null || detail.plots.isEmpty()) return null;
		FlowDetail.PlotFlow plot = detail.plots.get(Math.min(selectedPlot, detail.plots.size() - 1));
		if (plot.steps.isEmpty()) return null;
		return plot.steps.get(Math.min(selectedStep, plot.steps.size() - 1));
	}

	private void drawDetailButtons(GuiGraphicsExtractor g, int mx, int my) {
		int x = rx0 + 6;
		int y = detailBottom + 4;
		g.fill(rx0 + 1, detailBottom, rx1 - 1, detailBottom + 1, Ui.PANEL_BORDER);
		FlowDetail.Step step = currentStep();
		boolean canPaste = step != null && step.code != null;
		x += Ui.button(g, font, hits, x, y, 80, "Show on plot", Ui.GREEN, canPaste, mx, my, () -> {
			String link = step.designerLink();
			onClose();
			SkyblockerBridge.previewOnPlot(link);
		}, "Stand on your greenhouse plot. Skyblocker draws this step's layout there (/skyblocker garden greenhouse paste).") + 3;
		x += Ui.button(g, font, hits, x, y, 16, "⟲", Ui.TEXT, true, mx, my, () -> SkyblockerBridge.rotate(true), "Rotate the preview left") + 2;
		x += Ui.button(g, font, hits, x, y, 16, "⟳", Ui.TEXT, true, mx, my, () -> SkyblockerBridge.rotate(false), "Rotate the preview right") + 2;
		x += Ui.button(g, font, hits, x, y, 16, "⇋", Ui.TEXT, true, mx, my, SkyblockerBridge::mirror, "Mirror the preview") + 2;
		Ui.button(g, font, hits, x, y, 16, "✕", Ui.RED, true, mx, my, SkyblockerBridge::clearPreview, "Remove the preview");

		int y2 = y + 17;
		int x2 = rx0 + 6;
		x2 += Ui.button(g, font, hits, x2, y2, 60, "Copy link", Ui.TEXT, selected != null, mx, my, () -> {
			minecraft().keyboardHandler.setClipboard(selected.siteLink());
			showToast("Copied " + selected.siteLink());
		}, "Copies the flow's page on greenhouse.skyshards.com") + 3;
		x2 += Ui.button(g, font, hits, x2, y2, 60, "Copy layout", Ui.TEXT, canPaste, mx, my, () -> {
			minecraft().keyboardHandler.setClipboard(step.designerLink());
			showToast("Copied this step's Designer link");
		}, "Copies this step's SkyShards Designer link") + 3;
		boolean tracking = selected != null && selected.id.equals(ModConfig.get().activeFlowId);
		Ui.button(g, font, hits, x2, y2, 70, tracking ? "✔ Tracking" : "Track this flow", Ui.GOLD, selected != null, mx, my, () -> {
			ModConfig cfg = ModConfig.get();
			cfg.activeFlowId = selected.id;
			cfg.activeFlowTitle = selected.title;
			cfg.activeFlowExpected = selected.coinsPerDay;
			ModConfig.save();
			showToast("Tracking " + selected.title + " at every " + cfg.every);
		}, "Shows this flow on the HUD and compares your harvests with its expected coins/day");
	}

	// ---- Tracker tab -------------------------------------------------------------------------------------------

	private void drawSessions(GuiGraphicsExtractor g, int mx, int my) {
		List<TrackerData.Session> sessions = TrackerData.get().sessions;
		int x0 = lx0 + 3, x1 = lx1 - 3, y0 = ly0 + 30, y1 = ly1 - 3;
		g.fill(x0, y0 - 2, x1, y0 - 1, Ui.PANEL_BORDER);
		if (sessions.isEmpty()) {
			for (FormattedCharSequence line : Ui.wrap(font, "No harvests logged yet. Harvest your greenhouse and the tracker picks it up: it watches what you break on a greenhouse plot and the items and [Sacks] messages that follow.", x1 - x0 - 12)) {
				g.text(font, line, x0 + 6, y0 + 6, Ui.DIM, false);
				y0 += 10;
			}
			return;
		}
		int maxScroll = Math.max(0, sessions.size() * ROW_H - (y1 - y0));
		trackerScroll = Math.max(0, Math.min(trackerScroll, maxScroll));
		g.enableScissor(x0, y0, x1, y1);
		LocalDate today = LocalDate.now();
		for (int n = 0; n < sessions.size(); n++) {
			int i = sessions.size() - 1 - n;
			TrackerData.Session s = sessions.get(i);
			int ry = y0 + n * ROW_H - (int) trackerScroll;
			if (ry + ROW_H < y0) continue;
			if (ry > y1) break;
			boolean sel = selectedSession == i;
			boolean hover = mx >= x0 && mx < x1 && my >= ry && my < ry + ROW_H && my >= y0 && my < y1;
			if (sel) {
				g.fill(x0, ry, x1, ry + ROW_H - 1, 0x3032A852);
				Ui.border(g, x0, ry, x1, ry + ROW_H - 1, Ui.GREEN);
			} else if (hover) g.fill(x0, ry, x1, ry + ROW_H - 1, Ui.ROW_HOVER);
			LocalDate d = Instant.ofEpochMilli(s.start).atZone(ZoneId.systemDefault()).toLocalDate();
			String when = d.equals(today) ? "Today " + TIME.format(Instant.ofEpochMilli(s.start).atZone(ZoneId.systemDefault()))
					: DATE.format(Instant.ofEpochMilli(s.start).atZone(ZoneId.systemDefault()));
			g.text(font, when, x0 + 4, ry + 3, Ui.TEXT, false);
			String top = topItem(s);
			if (top != null) {
				Ui.item(g, SkyblockerBridge.icon(top), x0 + 84, ry + 1, 11);
				g.text(font, Ui.clip(font, GameData.name(top), x1 - x0 - 200), x0 + 98, ry + 3, Ui.DIM, false);
			}
			Ui.rightText(g, font, s.cells + " plants", x1 - 56, ry + 3, Ui.FAINT);
			Ui.rightText(g, font, Fmt.coins(s.value()), x1 - 5, ry + 3, Ui.GOLD);
			int idx = i;
			if (ry >= y0 && ry + ROW_H <= y1) hits.add(new Ui.Hit(x0, ry, x1 - x0, ROW_H, () -> selectedSession = selectedSession == idx ? -1 : idx, null));
		}
		g.disableScissor();
	}

	private static String topItem(TrackerData.Session s) {
		String best = null;
		double bestValue = -1;
		for (Map.Entry<String, Double> e : s.items.entrySet()) {
			double v = e.getValue() * Math.max(GameData.npcPrice(e.getKey()), GameData.isMutation(e.getKey()) ? 1e9 : 0);
			if (v > bestValue) {
				bestValue = v;
				best = e.getKey();
			}
		}
		return best;
	}

	private void drawTrackerSummary(GuiGraphicsExtractor g, int mx, int my) {
		ModConfig cfg = ModConfig.get();
		TrackerData data = TrackerData.get();
		long now = System.currentTimeMillis();
		int x0 = rx0 + 6, x1 = rx1 - 6, y = ly0 + 6;

		long stage = HarvestTracker.nextStageAt(now);
		long harvest = HarvestTracker.nextHarvestAt();
		y = stat(g, x0, x1, y, "Next growth stage", stage < 0 ? "open Plant Diagnostics once" : Fmt.duration(stage - now), stage < 0 ? Ui.FAINT : 0xFFFFFF55);
		y = stat(g, x0, x1, y, "Next harvest", harvest < 0 ? "after your first harvest" : harvest <= now ? "READY" : Fmt.duration(harvest - now) + " (" + TIME.format(Instant.ofEpochMilli(harvest).atZone(ZoneId.systemDefault())) + ")", harvest > 0 && harvest <= now ? Ui.GREEN_TEXT : 0xFFFFFF55);

		// every stepper
		g.text(font, "Harvest every", x0, y + 2, Ui.DIM, false);
		int ex = x1;
		ex -= Ui.chip(g, font, hits, ex - 14, y, "+", false, Ui.TEXT, mx, my, () -> stepEveryTracker(1));
		String ev = cfg.every + (cfg.every == 1 ? " cycle" : " cycles") + " (" + Fmt.duration(cfg.every * cfg.cycleMillis()) + ")";
		Ui.rightText(g, font, ev, ex - 4, y + 2, 0xFFFFFFFF);
		Ui.chip(g, font, hits, ex - 8 - font.width(ev) - 14, y, "-", false, Ui.TEXT, mx, my, () -> stepEveryTracker(-1));
		y += 16;
		y = stat(g, x0, x1, y, "Growth cycle", Fmt.duration(cfg.cycleMillis()) + "  (/ght cycle <time>)", Ui.FAINT);

		y += 4;
		g.fill(x0, y, x1, y + 1, Ui.PANEL_BORDER);
		y += 6;
		long dayStart = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
		y = stat(g, x0, x1, y, "Today", Fmt.coins(data.valueSince(dayStart)) + "  (" + data.countSince(dayStart) + " harvests)", Ui.GOLD);
		y = stat(g, x0, x1, y, "Last 24h", Fmt.coins(data.valueSince(now - 86_400_000L)), Ui.GOLD);
		double avg7 = data.perDay(7, now);
		y = stat(g, x0, x1, y, "Profit per day (7d)", Fmt.coins(avg7), Ui.GOLD);
		y = stat(g, x0, x1, y, "All time", Fmt.coins(data.totalValue()) + "  (" + data.sessions.size() + " harvests)", Ui.GOLD);
		if (!data.sessions.isEmpty()) y = stat(g, x0, x1, y, "Per harvest", Fmt.coins(data.totalValue() / data.sessions.size()), Ui.GOLD);
		TrackerData.Session last = data.last();
		if (last != null) y = stat(g, x0, x1, y, "Last harvest", Fmt.duration(now - last.end) + " ago", Ui.DIM);
		if (cfg.activeFlowTitle != null) {
			y += 2;
			y = stat(g, x0, x1, y, "Running", Ui.clip(font, cfg.activeFlowTitle, (x1 - x0) / 2), 0xFFFFFFFF);
			if (cfg.activeFlowExpected > 0) {
				String vs = Fmt.coins(cfg.activeFlowExpected) + "/d" + (avg7 > 0 ? "  (you: " + Math.round(100 * avg7 / cfg.activeFlowExpected) + "%)" : "");
				y = stat(g, x0, x1, y, "SkyShards expects", vs, Ui.DIM);
			}
		}

		// items of the selected session, or of the last 7 days
		y += 4;
		g.fill(x0, y, x1, y + 1, Ui.PANEL_BORDER);
		y += 6;
		Map<String, Double> items;
		String header;
		if (selectedSession >= 0 && selectedSession < data.sessions.size()) {
			items = data.sessions.get(selectedSession).items;
			header = "Items from this harvest";
		} else {
			items = data.itemsSince(now - 7 * 86_400_000L);
			header = "Items, last 7 days";
		}
		g.text(font, header, x0, y, 0xFFFFFFFF, false);
		y += 12;
		List<Map.Entry<String, Double>> sorted = new ArrayList<>(items.entrySet());
		sorted.sort((a, b) -> Double.compare(b.getValue() * GameData.npcPrice(b.getKey()), a.getValue() * GameData.npcPrice(a.getKey())));
		int bottom = ly1 - 22;
		for (Map.Entry<String, Double> e : sorted) {
			if (y > bottom - 12) {
				g.text(font, "+" + (sorted.size() - sorted.indexOf(e)) + " more", x0, y, Ui.FAINT, false);
				break;
			}
			Ui.item(g, SkyblockerBridge.icon(e.getKey()), x0, y, 10);
			g.text(font, Ui.clip(font, Fmt.amount(e.getValue()) + "× " + GameData.name(e.getKey()), x1 - x0 - 60), x0 + 13, y + 1, GameData.rarity(e.getKey()).color, false);
			double v = e.getValue() * GameData.npcPrice(e.getKey());
			Ui.rightText(g, font, GameData.isPriced(e.getKey()) ? Fmt.coins(v) : "no NPC price", x1, y + 1, GameData.isPriced(e.getKey()) ? Ui.GOLD : Ui.FAINT);
			y += 12;
		}

		// settings
		int by = ly1 - 18;
		int bx = x0;
		bx += Ui.chip(g, font, hits, bx, by, "HUD " + (cfg.hudEnabled ? "on" : "off"), cfg.hudEnabled, Ui.GREEN_TEXT, mx, my, () -> {
			cfg.hudEnabled = !cfg.hudEnabled;
			ModConfig.save();
		}) + 3;
		bx += Ui.chip(g, font, hits, bx, by, "Garden only", cfg.hudOnlyInGarden, Ui.GREEN_TEXT, mx, my, () -> {
			cfg.hudOnlyInGarden = !cfg.hudOnlyInGarden;
			ModConfig.save();
		}) + 3;
		bx += Ui.chip(g, font, hits, bx, by, "Ready alert", cfg.alertWhenReady, Ui.GREEN_TEXT, mx, my, () -> {
			cfg.alertWhenReady = !cfg.alertWhenReady;
			ModConfig.save();
		}) + 3;
		boolean armed = System.currentTimeMillis() < resetArmedUntil;
		String resetLabel = armed ? "Click again to delete" : "Reset";
		Ui.chip(g, font, hits, x1 - font.width(resetLabel) - 8, by, resetLabel, armed, Ui.RED, mx, my, () -> {
			if (System.currentTimeMillis() < resetArmedUntil) {
				TrackerData.reset();
				selectedSession = -1;
				resetArmedUntil = 0;
				showToast("Tracker history deleted");
			} else resetArmedUntil = System.currentTimeMillis() + 4000;
		});
	}

	private void stepEveryTracker(int dir) {
		int[] values = ModConfig.EVERY_VALUES;
		int idx = 0;
		for (int i = 0; i < values.length; i++) if (values[i] == ModConfig.get().every) idx = i;
		idx = Math.max(0, Math.min(values.length - 1, idx + dir));
		ModConfig.get().every = values[idx];
		ModConfig.save();
		reload(false);
	}

	private int stat(GuiGraphicsExtractor g, int x0, int x1, int y, String label, String value, int color) {
		g.text(font, label, x0, y, Ui.DIM, false);
		Ui.rightText(g, font, Ui.clip(font, value, x1 - x0 - font.width(label) - 8), x1, y, color);
		return y + 11;
	}

	// ---- Input -------------------------------------------------------------------------------------------------

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		if (click.button() == 0) {
			for (Ui.Hit hit : new ArrayList<>(hits)) {
				if (hit.action() != null && hit.contains(click.x(), click.y())) {
					if (searchBox != null && !searchBox.isMouseOver(click.x(), click.y())) searchBox.setFocused(false);
					hit.action().run();
					return true;
				}
			}
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		double step = scrollY * ROW_H * 3;
		if (mouseX < lx1) {
			if (tab == Tab.FLOWS) listScroll -= step;
			else trackerScroll -= step;
		} else if (tab == Tab.FLOWS) detailScroll -= step;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (tab == Tab.FLOWS && (searchBox == null || !searchBox.isFocused()) && !visible.isEmpty()) {
			int key = event.key();
			if (key == InputConstants.KEY_DOWN || key == InputConstants.KEY_UP) {
				int idx = selected == null ? -1 : visible.indexOf(selected);
				idx = Math.max(0, Math.min(visible.size() - 1, idx + (key == InputConstants.KEY_DOWN ? 1 : -1)));
				select(visible.get(idx));
				int listH = ly1 - 3 - listTop;
				if (idx * ROW_H < listScroll) listScroll = idx * ROW_H;
				if ((idx + 1) * ROW_H > listScroll + listH) listScroll = (idx + 1) * ROW_H - listH;
				return true;
			}
		}
		return super.keyPressed(event);
	}
}
