package at.tpollheimer.greenhousetool.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.compat.BaseScreen;
import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.data.GameData;
import at.tpollheimer.greenhousetool.data.Prices;
import at.tpollheimer.greenhousetool.gear.GearCheck;
import at.tpollheimer.greenhousetool.theme.Theme;
import at.tpollheimer.greenhousetool.theme.Themes;
import at.tpollheimer.greenhousetool.tracker.TrackerData;
import at.tpollheimer.greenhousetool.util.Fmt;

/**
 * {@code /ght settings}: everything you can turn off or adjust. Topics on the left, the chosen topic's settings on the
 * right, grouped under small headings.
 */
public class SettingsScreen extends BaseScreen {
	private static final int ROW_H = 24;
	private static final int SIDE_ITEM_H = 20;

	/** The topics in the sidebar, in order, with the line shown under the topic's title. */
	private static final String[][] PAGES = {
			{"General", "Look, help and the mod's files"},
			{"HUDs", "What stays on screen while you play"},
			{"Harvest tracker", "Logging harvests, prices and the growth cycle"},
			{"Plant timers", "Growth stage and water over every plant"},
			{"Chorus & protection", "Chorus collision risk and break protection"},
			{"Pest traps", "Chat reminder when your traps are full"},
			{"Gear check", "Pet, armor, equipment and hoe in the Garden"},
			{"Flow rankings", "How the flow list is sorted and filtered"}};

	/** Groups that share a topic; every other group is its own topic. */
	private static final java.util.Map<String, String> PAGE_OF = java.util.Map.ofEntries(
			java.util.Map.entry("Look", "General"), java.util.Map.entry("Files", "General"), java.util.Map.entry("Help", "General"), java.util.Map.entry("Moved to Universal Tool", "General"), 
			java.util.Map.entry("Tracker HUD", "HUDs"), java.util.Map.entry("Hologram panel", "HUDs"), java.util.Map.entry("Coming up", "HUDs"),
			java.util.Map.entry("Follow the flow", "HUDs"), java.util.Map.entry("Layout switch", "HUDs"),
			java.util.Map.entry("Chorus collision", "Chorus & protection"), java.util.Map.entry("Break protection", "Chorus & protection"));

	/** The topic you had open last time. */
	private static String lastPage = PAGES[0][0];

	/** A row's control on the right. */
	private sealed interface Control permits Toggle, Choice, Stepper, Action {
	}

	private record Toggle(BooleanSupplier get, Consumer<Boolean> set) implements Control {
	}

	/** Click: next value. */
	private record Choice(Supplier<String> value, Runnable next) implements Control {
	}

	private record Stepper(Supplier<String> value, Runnable minus, Runnable plus) implements Control {
	}

	private record Action(Supplier<String> label, Runnable run, boolean danger) implements Control {
	}

	/** A section heading (control == null) or a setting. */
	private record Row(String label, String help, Control control) {
	}

	private final Screen parent;
	private final Hits hits = new Hits();
	private final java.util.Map<String, List<Row>> pages = new java.util.LinkedHashMap<>();
	private List<Row> rows;
	private String page;
	private double scroll;
	private long resetArmedUntil;
	private String toast;
	private long toastUntil;

	public SettingsScreen(Screen parent) {
		this(parent, lastPage);
	}

	/** Opens on one topic (e.g. "HUDs"). */
	public SettingsScreen(Screen parent, String page) {
		super(Component.literal("Greenhouse Tool settings"));
		this.parent = parent;
		for (String[] pg : PAGES) pages.put(pg[0], new ArrayList<>());
		build();
		select(pages.containsKey(page) ? page : PAGES[0][0]);
	}

	private void select(String name) {
		if (!name.equals(page)) scroll = 0;
		page = name;
		lastPage = name;
		rows = pages.get(name);
	}

	private void build() {
		ModConfig cfg = ModConfig.get();
		section("Look");
		rows.add(new Row("Theme", "How the window and HUDs look", new Choice(() -> Themes.current().name, () -> {
			Theme next = Themes.next();
			Themes.select(next.id);
			cfg.theme = next.id;
		})));

		section("Tracker HUD");
		rows.add(new Row("Show the tracker HUD", "Next stage, next harvest, profit today", toggle(() -> cfg.hudEnabled, v -> cfg.hudEnabled = v)));
		rows.add(new Row("Only in the Garden", "Hide it everywhere else", toggle(() -> cfg.hudOnlyInGarden, v -> cfg.hudOnlyInGarden = v)));
		rows.add(new Row("Position", "Drag the HUDs where you want them", new Action(() -> "Move HUDs…", () -> Platform.setScreen(new HudEditScreen(this)), false)));

		rows.add(new Row("Keep HUDs apart", "A box that grows pushes the one below it down instead of covering it", toggle(() -> cfg.hudApart, v -> cfg.hudApart = v)));

		section("Hologram panel");
		rows.add(new Row("Show the hologram panel", "Rotate, mirror and switch layouts; click it with chat open (T)",
				toggle(() -> cfg.holoPanel, v -> cfg.holoPanel = v)));
		rows.add(new Row("Only in the Garden", "Hide it everywhere else", toggle(() -> cfg.holoOnlyInGarden, v -> cfg.holoOnlyInGarden = v)));
		rows.add(new Row("Show ground blocks", "Colour the blocks under the paste that need farmland, soul sand, end stone…",
				toggle(() -> cfg.groundPreview, v -> cfg.groundPreview = v)));
		rows.add(new Row("Hologram keybinds", "Optional, unbound by default: Controls → Greenhouse Tool",
				new Action(() -> "Controls…", () -> Platform.openKeyBinds(this), false)));

		section("Layout switch");
		rows.add(new Row("Step by step", "Checklist in the hologram panel (take out, soil, plant) and \"next\" over the cell to do next",
				toggle(() -> cfg.layoutSteps, v -> cfg.layoutSteps = v)));
		rows.add(new Row("Turn to fit", "Show on plot turns and mirrors the layout the way the plot is set up: plants and ground, compared with every step of the flow",
				toggle(() -> cfg.layoutAutoTurn, v -> cfg.layoutAutoTurn = v)));

		section("Follow the flow");
		rows.add(new Row("Follow the tracked flow", "Which step each plot is on, how well the plot fits it, and when the step is done (hologram panel)",
				toggle(() -> cfg.flowFollow, v -> cfg.flowFollow = v)));
		rows.add(new Row("Show the next layout", "When a step is done and the flow's layout is on the plot, put the next step's layout there",
				toggle(() -> cfg.flowAutoShow, v -> cfg.flowAutoShow = v)));

		section("Coming up");
		rows.add(new Row("Show the coming-up list", "When plants decay, are fully grown or need water, over all greenhouses (harvest and Jellybean 108 stay in the tracker)",
				toggle(() -> cfg.comingUp, v -> cfg.comingUp = v)));
		rows.add(new Row("Only in the Garden", "Hide it everywhere else", toggle(() -> cfg.comingUpOnlyInGarden, v -> cfg.comingUpOnlyInGarden = v)));
		rows.add(new Row("Plant specials too", "Also list Snoozling asleep, Thunderling charged, Glasscorn, Aloe, Fleshtrap meat",
				toggle(() -> cfg.comingUpExtras, v -> cfg.comingUpExtras = v)));
		rows.add(new Row("Lines", "How many events it lists", new Stepper(() -> String.valueOf(cfg.comingUpLines),
				() -> cfg.comingUpLines = Math.max(1, cfg.comingUpLines - 1), () -> cfg.comingUpLines = Math.min(12, cfg.comingUpLines + 1))));
		rows.add(new Row("Chat alert when due", "Chat and sound when something on the list comes due; when plants are grown, also the total ready to harvest",
				toggle(() -> cfg.comingUpAlerts, v -> cfg.comingUpAlerts = v)));
		rows.add(new Row("Summary when you join", "One chat message: what's fully grown, needs water or decays soon, per plot, and the total to harvest",
				toggle(() -> cfg.loginSummary, v -> cfg.loginSummary = v)));
		rows.add(new Row("All greenhouses", "Every plot you've visited, counted forward while you're away (/ght plots)",
				new Action(() -> "Open…", () -> Platform.setScreen(new PlotsScreen(this)), false)));
		rows.add(new Row("What to keep", "When you can harvest mutations you still need: how many not to sell (your flow's next step, or to replace decaying ones)",
				toggle(() -> cfg.keepList, v -> cfg.keepList = v)));
		rows.add(new Row("Watering as one trip", "When to water, how many plants, and how long you're free after that. Off: a line per kind of plant",
				toggle(() -> cfg.waterPlan, v -> cfg.waterPlan = v)));

		section("Plant timers");
		rows.add(new Row("Stage & timers over plants", "37/120 · next stage · fully grown in, over every mutation (learns stages from the Diagnostics Tool)",
				toggle(() -> cfg.plantTimers, v -> cfg.plantTimers = v)));
		rows.add(new Row("Water over plants", "Water level of each plant that will stop growing (-100 %) before it's fully grown, and when",
				toggle(() -> cfg.waterLabels, v -> cfg.waterLabels = v)));
		rows.add(new Row("Water highlight", "Colours the soil of plants that need more water to grow fully (black −100 %, red, yellow 0 %, green)",
				toggle(() -> cfg.waterHighlight, v -> cfg.waterHighlight = v)));
		rows.add(new Row("Outline what's ready", "Green outline around everything ready to harvest, not around plants that stay to grow others",
				toggle(() -> cfg.highlightGrown, v -> cfg.highlightGrown = v)));
		rows.add(new Row("One label per kind", "\"14× Sunflower 8/15\" once, and everything about the plant you look at. Off: text over every plant",
				toggle(() -> cfg.groupLabels, v -> cfg.groupLabels = v)));
		rows.add(new Row("Say when a plot is analysed", "Chat lines when the mod reads a greenhouse again: a growth stage passed or a decay was due since your last visit",
				toggle(() -> cfg.plotNotice, v -> cfg.plotNotice = v)));
		rows.add(new Row("Chime on growth tick", "A short sound when the greenhouse grows a stage (in the Garden)",
				toggle(() -> cfg.growthChime, v -> cfg.growthChime = v)));
		rows.add(new Row("Jellybean 108/120 alert", "One chat line per plot when more Magic Jellybeans reach 108 or are done, title and sound when all have; countdown in the tracker HUD",
				toggle(() -> cfg.jellyAlert, v -> cfg.jellyAlert = v)));

		section("Chorus collision");
		rows.add(new Row("Chorus warning", "Chance a teleporting chorus breaks a plant at the next tick, and which chorus to take",
				toggle(() -> cfg.chorusWarning, v -> cfg.chorusWarning = v)));
		rows.add(new Row("Loss you accept", "The break order takes chorus until the chance is at or under this", new Stepper(
				() -> String.format(java.util.Locale.ROOT, "%.1f%%", cfg.chorusTolerance),
				() -> cfg.chorusTolerance = Math.max(0, Math.round((cfg.chorusTolerance - 0.1) * 10) / 10.0),
				() -> cfg.chorusTolerance = Math.min(5, Math.round((cfg.chorusTolerance + 0.1) * 10) / 10.0))));
		section("Break protection");
		rows.add(new Row("While pests are active", "No breaking mutations while the pest debuff lowers your fortune",
				toggle(() -> cfg.protectPests, v -> cfg.protectPests = v)));
		rows.add(new Row("Chorus break order", "No breaking young chorus that isn't in the suggested break order",
				toggle(() -> cfg.protectChorusOrder, v -> cfg.protectChorusOrder = v)));
		rows.add(new Row("With the wrong tool", "No breaking grown crops and mutations in a greenhouse with another tool, if you have the right one with you",
				toggle(() -> cfg.protectTool, v -> cfg.protectTool = v)));
		rows.add(new Row("Before harvestable", "No breaking mutations that aren't harvestable yet",
				toggle(() -> cfg.protectUnripe, v -> cfg.protectUnripe = v)));
		rows.add(new Row("Under Farming Fortune", "No breaking mutations under the fortune below (needs the tab list's Stats widget)",
				toggle(() -> cfg.protectFortune, v -> cfg.protectFortune = v)));
		rows.add(new Row("Fortune threshold", "Farming Fortune needed to break mutations", new Stepper(
				() -> String.valueOf(cfg.fortuneThreshold), () -> cfg.fortuneThreshold = Math.max(0, cfg.fortuneThreshold - 50),
				() -> cfg.fortuneThreshold = Math.min(5000, cfg.fortuneThreshold + 50))));
		rows.add(new Row("Break anyway", "Hold Left Alt (rebind in Controls) and the protection lets your click through",
				new Action(() -> "Controls…", () -> Platform.openKeyBinds(this), false)));

		section("Pest traps");
		rows.add(new Row("Tell me when they're full", "Chat line wherever you are on SkyBlock. Reads the Pest Traps widget (/tablist) in the Garden and counts on from there",
				toggle(() -> cfg.trapAlert, v -> cfg.trapAlert = v)));
		rows.add(new Row("Remind me again", "Until you've emptied them. Off: only once", new Stepper(
				() -> cfg.trapReminder <= 0 ? "off" : "every " + cfg.trapReminder + " min", () -> stepReminder(-1), () -> stepReminder(1))));

		section("Gear check");
		rows.add(new Row("Gear check", "Pet, armor, equipment and the right tool while in the Garden", toggle(() -> cfg.gearCheck, v -> cfg.gearCheck = v)));
		rows.add(new Row("Show the gear box", "Green = right, red = wrong, grey = not known yet", toggle(() -> cfg.gearHud, v -> cfg.gearHud = v)));
		rows.add(new Row("Only in the Garden", "Hide the box everywhere else", toggle(() -> cfg.gearOnlyInGarden, v -> cfg.gearOnlyInGarden = v)));
		rows.add(new Row("One line when all good", "Shrink the box while your gear is right", toggle(() -> cfg.gearCompact, v -> cfg.gearCompact = v)));
		rows.add(new Row("Tool check", "With a farming tool in hand: is it the best one for the mutation or crop you look at?", toggle(() -> cfg.hoeCheck, v -> cfg.hoeCheck = v)));
		rows.add(new Row("Chat warning", "Tell me what's wrong when I enter the Garden", toggle(() -> cfg.gearChatWarning, v -> cfg.gearChatWarning = v)));
		rows.add(new Row("Edit rules", "gear.json: pet, armor, equipment, best tool per mutation and crop", new Action(() -> "Edit…", () -> {
			try {
				java.nio.file.Path file = GearCheck.exportDefaults();
				Platform.openUri(file.getParent().toUri().toString());
				showToast("Edit gear.json, then press Reload");
			} catch (java.io.IOException e) {
				showToast("Couldn't write gear.json: " + e.getMessage());
			}
		}, false)));
		rows.add(new Row("Reload rules", "After editing gear.json", new Action(() -> "Reload", () -> {
			GearCheck.load();
			showToast("Gear rules reloaded");
		}, false)));

		section("Harvest tracker");
		rows.add(new Row("Harvest every", "How many growth cycles you wait between harvests", new Stepper(
				() -> cfg.every + (cfg.every == 1 ? " cycle" : " cycles"), () -> stepEvery(-1), () -> stepEvery(1))));
		rows.add(new Row("Growth cycle", "Learnt from two Diagnostics readings a few cycles apart; − / + sets it by hand", new Stepper(
				() -> Fmt.duration(cfg.cycleMillis()) + (cfg.cycleAuto && TrackerData.get().learnedCycleMs > 0 ? " ✓" : ""),
				() -> stepCycle(-1), () -> stepCycle(1))));
		rows.add(new Row("Reset growth cycle", "Default length, and learn it again", new Action(() -> "Default", () -> {
			cfg.cycleMinutes = ModConfig.DEFAULT_CYCLE_MINUTES;
			cfg.cycleAuto = true;
			TrackerData.get().learnedCycleMs = 0;
			TrackerData.save();
			showToast("Growth cycle reset");
		}, false)));
		rows.add(new Row("Value harvests at", "NPC price (Ironman), or Bazaar prices from Hypixel", new Choice(() -> Prices.mode().label, () -> {
			Prices.Mode next = Prices.mode().next();
			Prices.setMode(next);
			cfg.priceMode = next.name();
		})));
		rows.add(new Row("Refresh prices", "Fetch Hypixel's item list and Bazaar again", new Action(() -> "Refresh", () -> {
			Prices.refreshItems();
			Prices.refreshBazaarIfStale();
			showToast("Fetching prices from Hypixel");
		}, false)));
		rows.add(new Row("Ready alert", "Sound and message when the next harvest is due", toggle(() -> cfg.alertWhenReady, v -> cfg.alertWhenReady = v)));
		rows.add(new Row("Export harvests", "Saves your harvests as one file and opens its folder. Send that file to your co-op member", new Action(() -> "Export", () -> {
			showToast(TrackerData.exportHarvests(net.minecraft.client.Minecraft.getInstance().getUser().getName()));
			if (java.nio.file.Files.isDirectory(TrackerData.shareFolder())) Platform.openUri(TrackerData.shareFolder().toUri().toString());
		}, false)));
		rows.add(new Row("Import harvests", "Put the file you got into that folder, then press Import. No harvest is counted twice", new Action(() -> "Import",
				() -> showToast(TrackerData.importHarvests()), false)));
		rows.add(new Row("Delete harvest history", "Removes every logged harvest", new Action(
				() -> System.currentTimeMillis() < resetArmedUntil ? "Click again" : "Delete", () -> {
					if (System.currentTimeMillis() < resetArmedUntil) {
						TrackerData.reset();
						resetArmedUntil = 0;
						showToast("Harvest history deleted");
					} else resetArmedUntil = System.currentTimeMillis() + 4000;
				}, true)));

		section("Flow rankings");
		rows.add(new Row("Board", "Which SkyShards ranking the window opens on", new Choice(
				() -> cfg.board.equals("normal") ? "Normal" : "Ironman", () -> cfg.board = cfg.board.equals("normal") ? "ironman" : "normal")));
		rows.add(new Row("Sort by", "Order of the list", new Choice(() -> capitalize(cfg.sort), () -> cfg.sort = switch (cfg.sort) {
			case "coins" -> "uptime";
			case "uptime" -> "effort";
			case "effort" -> "likes";
			default -> "coins";
		})));
		rows.add(new Row("Have starting items", "Include flows that need a starter kit", toggle(() -> cfg.kit, v -> cfg.kit = v)));

		section("Help");
		rows.add(new Row("Tour", "A short walk through what the mod does, with examples", new Action(() -> "Start", () -> Platform.setScreen(new TourScreen(this)), false)));
		rows.add(new Row("What's new", "What changed since the version you had before", new Action(() -> "Show", () -> Platform.setScreen(new WhatsNewScreen(this)), false)));

		rows.add(new Row("Tell me about updates", "One chat line when a new version is out (asks GitHub once per start, downloads nothing)",
				toggle(() -> cfg.updateNotice, v -> cfg.updateNotice = v)));

		section("Moved to Universal Tool");
		rows.add(GreenhouseTool.hasUniversalTool()
				? new Row("Mouse, accounts, zoom & more", "Universal Tool is installed: type /ut", new Action(() -> "Page…", () -> Platform.openUri(GreenhouseTool.UNIVERSAL_TOOL_URL), false))
				: new Row("Mouse, accounts, zoom & more", "Also cursor in the middle, server textures and the memes. They're their own mod now, which takes your settings over",
						new Action(() -> "Get it…", () -> Platform.openUri(GreenhouseTool.UNIVERSAL_TOOL_URL), false)));

		section("Files");
		rows.add(new Row("Config folder", "NPC prices, custom themes, settings", new Action(() -> "Open", () -> Platform.openUri(GreenhouseTool.configDir().toUri().toString()), false)));
		rows.add(new Row("NPC prices", "Reload after editing npc_prices.json", new Action(() -> "Reload", () -> {
			GameData.load();
			showToast("NPC prices reloaded");
		}, false)));
	}

	/** Starts a group of settings: under its topic, with a small heading if the topic has more than one group. */
	private static void stepReminder(int by) {
		ModConfig cfg = ModConfig.get();
		int[] v = ModConfig.TRAP_REMINDERS;
		int at = 0;
		for (int i = 0; i < v.length; i++) if (v[i] <= cfg.trapReminder) at = i;
		cfg.trapReminder = v[Math.max(0, Math.min(v.length - 1, at + by))];
	}

	private void section(String name) {
		String pg = PAGE_OF.getOrDefault(name, name);
		rows = pages.computeIfAbsent(pg, k -> new ArrayList<>());
		if (!pg.equals(name)) rows.add(new Row(name, null, null));
	}

	private static Toggle toggle(BooleanSupplier get, Consumer<Boolean> set) {
		return new Toggle(get, set);
	}

	private static String capitalize(String s) {
		return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	private static void stepEvery(int dir) {
		ModConfig cfg = ModConfig.get();
		int[] v = ModConfig.EVERY_VALUES;
		int at = 0;
		for (int i = 0; i < v.length; i++) if (v[i] == cfg.every) at = i;
		cfg.every = v[Math.max(0, Math.min(v.length - 1, at + dir))];
	}

	private static void stepCycle(int dir) {
		ModConfig cfg = ModConfig.get();
		// Setting it by hand: start from what's in use now, and stop learning
		cfg.cycleMinutes = Math.max(10, Math.min(600, Math.round(cfg.cycleMillis() / 60_000.0) + dir));
		cfg.cycleAuto = false;
	}

	private void showToast(String text) {
		toast = text;
		toastUntil = System.currentTimeMillis() + 2500;
	}

	@Override
	protected void draw(Gfx g, int mx, int my, float delta) {
		hits.begin();
		Painter p = new Painter(g, hits, mx, my);
		Theme t = p.t;
		p.backdrop(width, height);
		int w = Math.min(600, width - 24);
		int x0 = (width - w) / 2, x1 = x0 + w, y0 = 14, y1 = height - 14;
		if (t.hasFrame) p.frame(x0 - 8, y0 - 8, x1 + 8, y1 + 8);
		p.panel(t.panel, x0, y0, x1, y1);
		p.title("SETTINGS", x0 + 10, y0 + 8);
		p.rightText("Greenhouse Tool " + GreenhouseTool.version(), x1 - 10, y0 + 8, t.textFaint);

		int top = y0 + 26, bottom = y1 - 28;
		g.fill(x0 + 6, top - 3, x1 - 6, top - 2, Painter.alpha(t.chipBorder, 0x80));

		// ---- Topics on the left
		int sideW = w < 420 ? 92 : 124;
		int sx0 = x0 + 6, sx1 = sx0 + sideW;
		int sy = top + 4;
		for (String[] pg : PAGES) {
			String name = pg[0];
			boolean sel = name.equals(page);
			boolean hover = p.hover(sx0, sy, sideW, SIDE_ITEM_H);
			p.row(sx0, sy, sx1, SIDE_ITEM_H, 0, sel, hover && !sel);
			if (sel) g.fill(sx0, sy, sx0 + 2, sy + SIDE_ITEM_H - 1, t.accentPrimary | 0xFF000000);
			int count = 0;
			for (Row r : pages.get(name)) if (r.control != null) count++;
			String n = String.valueOf(count);
			g.text(g.clip(name, sideW - 18 - g.width(n)), sx0 + 7, sy + 6, sel ? t.heading : t.textSecondary, t.textShadow);
			g.text(n, sx1 - 5 - g.width(n), sy + 6, t.textFaint, false);
			if (!sel) hits.add(sx0, sy, sideW, SIDE_ITEM_H, () -> select(name), null);
			sy += SIDE_ITEM_H + 1;
		}
		g.fill(sx1 + 5, top, sx1 + 6, bottom, Painter.alpha(t.chipBorder, 0x60));

		// ---- The chosen topic on the right
		int cx0 = sx1 + 12, cx1 = x1 - 8, cw = cx1 - cx0;
		String blurb = "";
		for (String[] pg : PAGES) if (pg[0].equals(page)) blurb = pg[1];
		g.text(page, cx0 + 2, top + 4, t.heading, t.textShadow);
		g.text(g.clip(blurb, cw - 4), cx0 + 2, top + 15, t.textFaint, false);
		int listTop = top + 28;
		g.fill(cx0, listTop - 3, cx1, listTop - 2, Painter.alpha(t.chipBorder, 0x50));

		int total = 0;
		for (Row r : rows) total += height(g, r, cw);
		double max = Math.max(0, total - (bottom - listTop));
		scroll = Math.max(0, Math.min(scroll, max));
		g.scissor(cx0, listTop, cx1, bottom);
		boolean mouseIn = my >= listTop && my < bottom && mx >= cx0;
		int y = listTop - (int) scroll;
		int i = 0;
		boolean first = true;
		for (Row r : rows) {
			int h = height(g, r, cw);
			if (y + h >= listTop && y <= bottom) {
				if (r.control == null) {
					// A group heading: a gap above (not for the first), the name, a rule under it
					int hy = y + (first ? 2 : 8);
					p.label(r.label, cx0 + 2, hy);
					g.fill(cx0, hy + 10, cx1, hy + 11, Painter.alpha(t.accentPrimary, 0x70));
				} else {
					boolean hover = mouseIn && p.hover(cx0, y, cw, h);
					p.row(cx0, y, cx1, h, i, false, hover);
					int ctrlW = drawControl(p, r.control, cx1 - 6, y + (h - 12) / 2, mouseIn, listTop, bottom);
					int textW = cw - 18 - ctrlW;
					g.text(g.clip(r.label, textW), cx0 + 6, y + 4, t.heading, t.textShadow);
					int ly = y + 15;
					for (String line : wrap(g, r.help, textW)) {
						g.text(line, cx0 + 6, ly, t.textFaint, false);
						ly += 10;
					}
				}
			}
			if (r.control != null) i++;
			y += h;
			first = false;
		}
		g.endScissor();
		p.scrollbar(cx1 + 3, listTop, bottom, scroll, max);

		int doneW = Math.max(50, g.width(t.chipLabel("Done")) + 12);
		p.button(x1 - 10 - doneW, y1 - 22, doneW, "Done", t.accentPrimary, true, true, this::onClose, null);
		if (toast != null && System.currentTimeMillis() < toastUntil) g.text(toast, cx0 + 2, y1 - 18, t.good, t.textShadow);
	}

	/** A row's height: headings are short, settings grow by a line when their help text needs two. */
	private int height(Gfx g, Row r, int contentW) {
		if (r.control == null) return r == rows.get(0) ? 16 : 22;
		int lines = wrap(g, r.help, contentW - 18 - controlWidth(g, r.control)).size();
		return Math.max(ROW_H, 17 + lines * 10);
	}

	/** Roughly the width a control takes (for laying out before drawing). */
	private int controlWidth(Gfx g, Control c) {
		Theme t = at.tpollheimer.greenhousetool.theme.Themes.current();
		return switch (c) {
			case Toggle tg -> Math.max(28, g.width(t.chipLabel("Off")) + 8);
			case Choice ch -> g.width(t.chipLabel(ch.value().get() + "  ▸")) + 8;
			case Stepper st -> Math.max(70, g.width(st.value().get()) + 8) + g.width("+") + g.width("−") + 20;
			case Action a -> g.width(t.chipLabel(a.label().get())) + 8;
		};
	}

	/** Splits help text into at most two lines that fit {@code w} (the second ends in … if it still doesn't). */
	private static List<String> wrap(Gfx g, String text, int w) {
		List<String> out = new ArrayList<>();
		if (text == null || text.isEmpty()) return out;
		if (g.width(text) <= w) {
			out.add(text);
			return out;
		}
		StringBuilder line = new StringBuilder();
		String[] words = text.split(" ");
		int k = 0;
		for (; k < words.length; k++) {
			String next = line.isEmpty() ? words[k] : line + " " + words[k];
			if (g.width(next) > w && !line.isEmpty()) break;
			line.setLength(0);
			line.append(next);
		}
		out.add(line.toString());
		if (k < words.length) out.add(g.clip(String.join(" ", java.util.Arrays.copyOfRange(words, k, words.length)), w));
		return out;
	}

	/** Draws a control right-aligned at {@code right}; returns its width. Clicks only count inside the list area. */
	private int drawControl(Painter p, Control c, int right, int y, boolean mouseIn, int top, int bottom) {
		Theme t = p.t;
		Gfx g = p.g;
		boolean clickable = y - 2 >= top && y + 12 <= bottom;
		switch (c) {
			case Toggle tg -> {
				boolean on = tg.get().getAsBoolean();
				String label = on ? "On" : "Off";
				int cw = Math.max(28, g.width(t.chipLabel(label)) + 8);
				int x = right - cw;
				p.chip(x, y, label, on, t.accentBoard, clickable ? () -> {
					tg.set().accept(!on);
					ModConfig.save();
				} : null);
				return cw;
			}
			case Choice ch -> {
				String label = ch.value().get() + "  ▸";
				int cw = g.width(t.chipLabel(label)) + 8;
				p.chip(right - cw, y, label, true, t.accentSort, clickable ? () -> {
					ch.next().run();
					ModConfig.save();
				} : null);
				return cw;
			}
			case Stepper st -> {
				String value = st.value().get();
				int vw = Math.max(70, g.width(value) + 8);
				int plusW = g.width("+") + 8, minusW = g.width("−") + 8;
				int x = right - plusW;
				p.chip(x, y, "+", false, t.accentBoard, clickable ? () -> {
					st.plus().run();
					ModConfig.save();
				} : null);
				x -= vw + 2;
				g.text(value, x + (vw - g.width(value)) / 2, y + 2, t.text, t.textShadow);
				x -= minusW + 2;
				p.chip(x, y, "−", false, t.accentBoard, clickable ? () -> {
					st.minus().run();
					ModConfig.save();
				} : null);
				return right - x;
			}
			case Action a -> {
				String label = a.label().get();
				int cw = g.width(t.chipLabel(label)) + 8;
				p.chip(right - cw, y, label, false, a.danger() ? t.accentDanger : t.accentPrimary, clickable ? a.run() : null);
				return cw;
			}
		}
	}

	@Override
	protected boolean click(double x, double y, int button) {
		return button == 0 && hits.click(x, y);
	}

	@Override
	protected boolean scroll(double x, double y, double amount) {
		scroll -= amount * ROW_H;
		return true;
	}

	/** Up/down (arrow keys) switch topics. */
	@Override
	protected boolean key(int key, boolean shift) {
		int dir = key == KEY_UP ? -1 : key == KEY_DOWN ? 1 : 0;
		if (dir == 0) return false;
		for (int k = 0; k < PAGES.length; k++) {
			if (PAGES[k][0].equals(page)) {
				select(PAGES[Math.floorMod(k + dir, PAGES.length)][0]);
				return true;
			}
		}
		return false;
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
