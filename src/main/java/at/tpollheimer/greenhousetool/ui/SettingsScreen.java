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
import at.tpollheimer.greenhousetool.meme.GemstoneMeme;
import at.tpollheimer.greenhousetool.theme.Theme;
import at.tpollheimer.greenhousetool.theme.Themes;
import at.tpollheimer.greenhousetool.tracker.TrackerData;
import at.tpollheimer.greenhousetool.util.Fmt;

/** {@code /ght settings}: everything you can turn off or adjust, in one list. */
public class SettingsScreen extends BaseScreen {
	private static final int ROW_H = 24;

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
	private final List<Row> rows = new ArrayList<>();
	private double scroll;
	private long resetArmedUntil;
	private String toast;
	private long toastUntil;

	public SettingsScreen(Screen parent) {
		super(Component.literal("Greenhouse Tool settings"));
		this.parent = parent;
		build();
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

		section("Hologram panel");
		rows.add(new Row("Show the hologram panel", "Rotate, mirror and switch layouts; click it with chat open (T)",
				toggle(() -> cfg.holoPanel, v -> cfg.holoPanel = v)));
		rows.add(new Row("Only in the Garden", "Hide it everywhere else", toggle(() -> cfg.holoOnlyInGarden, v -> cfg.holoOnlyInGarden = v)));
		rows.add(new Row("Show ground blocks", "Colour the blocks under the paste that need farmland, soul sand, end stone…",
				toggle(() -> cfg.groundPreview, v -> cfg.groundPreview = v)));
		rows.add(new Row("Hologram keybinds", "Optional, unbound by default: Controls → Greenhouse Tool",
				new Action(() -> "Controls…", () -> Platform.openKeyBinds(this), false)));

		section("Plant timers");
		rows.add(new Row("Stage & timers over plants", "37/120 · next stage · fully grown in, over every mutation (learns stages from the Diagnostics Tool)",
				toggle(() -> cfg.plantTimers, v -> cfg.plantTimers = v)));

		section("Gear check");
		rows.add(new Row("Gear check", "Pet, armor, equipment and the right hoe while in the Garden", toggle(() -> cfg.gearCheck, v -> cfg.gearCheck = v)));
		rows.add(new Row("Show the gear box", "Green = right, red = wrong, grey = not known yet", toggle(() -> cfg.gearHud, v -> cfg.gearHud = v)));
		rows.add(new Row("Only in the Garden", "Hide the box everywhere else", toggle(() -> cfg.gearOnlyInGarden, v -> cfg.gearOnlyInGarden = v)));
		rows.add(new Row("One line when all good", "Shrink the box while your gear is right", toggle(() -> cfg.gearCompact, v -> cfg.gearCompact = v)));
		rows.add(new Row("Hoe check", "With a hoe in hand: is it the best one for the mutation you look at?", toggle(() -> cfg.hoeCheck, v -> cfg.hoeCheck = v)));
		rows.add(new Row("Chat warning", "Tell me what's wrong when I enter the Garden", toggle(() -> cfg.gearChatWarning, v -> cfg.gearChatWarning = v)));
		rows.add(new Row("Edit rules", "gear.json: pet, armor, equipment, best hoe per mutation", new Action(() -> "Edit…", () -> {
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
		rows.add(new Row("Growth cycle", "Length of one growth cycle (default 1h 44m 20s)", new Stepper(
				() -> Fmt.duration(cfg.cycleMillis()), () -> stepCycle(-1), () -> stepCycle(1))));
		rows.add(new Row("Reset growth cycle", "Back to the default length", new Action(() -> "Default", () -> {
			cfg.cycleMinutes = ModConfig.DEFAULT_CYCLE_MINUTES;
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

		section("Server textures");
		rows.add(new Row("Keep SkyBlock textures loaded", "Load Hypixel's pack once per game start, not on every join, leave or kick",
				toggle(() -> cfg.keepServerPacks, v -> cfg.keepServerPacks = v)));

		section("Memes");
		rows.add(new Row("Gemstone cat & drop montage", "A cat mines every gemstone you break; a big drop goes full MLG",
				toggle(() -> cfg.memeGemstones, v -> cfg.memeGemstones = v)));
		rows.add(new Row("Dye drops too", "Any dye you drop starts the montage as well", toggle(() -> cfg.memeDyes, v -> cfg.memeDyes = v)));
		rows.add(new Row("Phoenix drops too", "A Phoenix pet drop starts the montage", toggle(() -> cfg.memePhoenix, v -> cfg.memePhoenix = v)));
		rows.add(new Row("Ender Dragon drops too", "An Ender Dragon pet drop starts the montage", toggle(() -> cfg.memeEnderDragon, v -> cfg.memeEnderDragon = v)));
		rows.add(new Row("Daedalus Stick drops too", "A Daedalus Stick drop starts the montage", toggle(() -> cfg.memeDaedalus, v -> cfg.memeDaedalus = v)));
		rows.add(new Row("Hide other HUDs", "Hotbar, chat, scoreboard and other mods' HUDs vanish while it plays",
				toggle(() -> cfg.memeHideHud, v -> cfg.memeHideHud = v)));
		rows.add(new Row("Chaos", "How much happens at once on a Glossy drop", new Choice(
				() -> switch (cfg.memeChaos) { case 1 -> "1 · some"; case 2 -> "2 · more"; default -> "3 · MAXIMUM"; },
				() -> cfg.memeChaos = cfg.memeChaos >= 3 ? 1 : cfg.memeChaos + 1)));
		rows.add(new Row("Cat zooms in at the end", "When its 3 seconds are up, the cat flies into the camera", toggle(() -> cfg.memeCatZoom, v -> cfg.memeCatZoom = v)));
		rows.add(new Row("Meme speed", "Speeds up the cat and the chaos", new Choice(() -> speedLabel(cfg.memeSpeed), () -> cfg.memeSpeed = nextSpeed(cfg.memeSpeed))));
		rows.add(new Row("Ending after the chaos", "Your ending clip (meme/ending.png) once the chaos is over", toggle(() -> cfg.memeEnding, v -> cfg.memeEnding = v)));
		rows.add(new Row("Ending speed", "Speeds up just the ending", new Choice(() -> speedLabel(cfg.memeEndingSpeed), () -> cfg.memeEndingSpeed = nextSpeed(cfg.memeEndingSpeed))));
		rows.add(new Row("Meme sounds", "Minecraft's own sounds: goat horn, hit dings, fireworks", toggle(() -> cfg.memeSound, v -> cfg.memeSound = v)));
		rows.add(new Row("Your own cat & chaos clips", "cat.png and chaos/*.png in config/greenhouse-tool/meme", new Action(() -> "Open", () -> {
			GemstoneMeme.loadFiles();
			Platform.openUri(GemstoneMeme.folder().toUri().toString());
		}, false)));
		rows.add(new Row("Reload meme files", "After adding or changing them", new Action(() -> "Reload", () -> showToast("Loaded " + GemstoneMeme.loadFiles()), false)));
		rows.add(new Row("Try it", "/ght meme cat and /ght meme glossy do the same", new Action(() -> "Glossy!", () -> {
			Platform.setScreen(null);
			GemstoneMeme.onGemBroken(net.minecraft.world.item.Items.STAINED_GLASS.purple());
			GemstoneMeme.onGlossy();
		}, false)));

		section("Etherwarp zoom");
		rows.add(new Row("Zoom in for etherwarp", "Sneak with an AOTE/AOTV with Etherwarp Merger or the Etherwarp Conduit",
				toggle(() -> cfg.etherZoom, v -> cfg.etherZoom = v)));
		rows.add(new Row("Only from", "Zoom only when the block you aim at is at least this far away", new Stepper(
				() -> cfg.etherZoomMinDistance <= 0 ? "always" : cfg.etherZoomMinDistance + " blocks",
				() -> cfg.etherZoomMinDistance = Math.max(0, cfg.etherZoomMinDistance - 2),
				() -> cfg.etherZoomMinDistance = Math.min(50, cfg.etherZoomMinDistance + 2))));
		rows.add(new Row("How far", "How much closer it gets (percent less field of view)", new Stepper(
				() -> cfg.etherZoomPercent + "%", () -> cfg.etherZoomPercent = Math.max(5, cfg.etherZoomPercent - 5),
				() -> cfg.etherZoomPercent = Math.min(80, cfg.etherZoomPercent + 5))));
		rows.add(new Row("Mouse while zoomed", "Slower turning while zoomed in, for precise aim (100% = unchanged)", new Stepper(
				() -> cfg.etherZoomMouse + "%", () -> cfg.etherZoomMouse = Math.max(10, cfg.etherZoomMouse - 10),
				() -> cfg.etherZoomMouse = Math.min(100, cfg.etherZoomMouse + 10))));
		rows.add(new Row("How smooth", "How long zooming in and out takes", new Stepper(
				() -> cfg.etherZoomTime <= 0 ? "instant" : String.format(java.util.Locale.ROOT, "%.2f s", cfg.etherZoomTime),
				() -> cfg.etherZoomTime = Math.max(0, Math.round((cfg.etherZoomTime - 0.05) * 100) / 100.0),
				() -> cfg.etherZoomTime = Math.min(1, Math.round((cfg.etherZoomTime + 0.05) * 100) / 100.0))));

		section("Accounts");
		rows.add(new Row("Accounts button", "On the title screen and the server list", toggle(() -> cfg.accountsButtonOnTitle, v -> cfg.accountsButtonOnTitle = v)));
		rows.add(new Row("Manage accounts", "Add, import from Prism, switch", new Action(() -> "Accounts…", () -> Platform.setScreen(new AccountsScreen(this)), false)));

		section("Files");
		rows.add(new Row("Config folder", "NPC prices, custom themes, settings", new Action(() -> "Open", () -> Platform.openUri(GreenhouseTool.configDir().toUri().toString()), false)));
		rows.add(new Row("NPC prices", "Reload after editing npc_prices.json", new Action(() -> "Reload", () -> {
			GameData.load();
			showToast("NPC prices reloaded");
		}, false)));
	}

	private void section(String name) {
		rows.add(new Row(name, null, null));
	}

	private static Toggle toggle(BooleanSupplier get, Consumer<Boolean> set) {
		return new Toggle(get, set);
	}

	private static final double[] SPEEDS = {1, 1.5, 2, 3};

	private static String speedLabel(double v) {
		return (v == Math.rint(v) ? String.valueOf((int) v) : String.valueOf(v)) + "×";
	}

	private static double nextSpeed(double v) {
		for (int i = 0; i < SPEEDS.length; i++) if (Math.abs(SPEEDS[i] - v) < 0.01) return SPEEDS[(i + 1) % SPEEDS.length];
		return 1;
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
		cfg.cycleMinutes = Math.max(10, Math.min(600, Math.round(cfg.cycleMinutes) + dir));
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
		int w = Math.min(420, width - 24);
		int x0 = (width - w) / 2, x1 = x0 + w, y0 = 14, y1 = height - 14;
		if (t.hasFrame) p.frame(x0 - 8, y0 - 8, x1 + 8, y1 + 8);
		p.panel(t.panel, x0, y0, x1, y1);
		p.title("SETTINGS", x0 + 10, y0 + 8);
		p.rightText("Greenhouse Tool " + GreenhouseTool.version(), x1 - 10, y0 + 8, t.textFaint);

		int top = y0 + 26, bottom = y1 - 28;
		g.fill(x0 + 6, top - 3, x1 - 6, top - 2, Painter.alpha(t.chipBorder, 0x80));
		int total = 0;
		for (Row r : rows) total += r.control == null ? 16 : ROW_H;
		double max = Math.max(0, total - (bottom - top));
		scroll = Math.max(0, Math.min(scroll, max));
		g.scissor(x0 + 6, top, x1 - 6, bottom);
		boolean mouseIn = my >= top && my < bottom;
		int y = top - (int) scroll;
		int i = 0;
		for (Row r : rows) {
			int h = r.control == null ? 16 : ROW_H;
			if (y + h >= top && y <= bottom) {
				if (r.control == null) {
					p.label(r.label, x0 + 12, y + 6);
				} else {
					boolean hover = mouseIn && p.hover(x0 + 6, y, w - 12, h);
					p.row(x0 + 6, y, x1 - 6, h, i, false, hover);
					int cw = drawControl(p, r.control, x1 - 12, y + 6, mouseIn, top, bottom);
					g.text(g.clip(r.label, w - 30 - cw), x0 + 12, y + 3, t.heading, t.textShadow);
					g.text(g.clip(r.help, w - 30 - cw), x0 + 12, y + 13, t.textFaint, false);
				}
			}
			if (r.control != null) i++;
			y += h;
		}
		g.endScissor();
		p.scrollbar(x1 - 5, top, bottom, scroll, max);

		int doneW = Math.max(50, g.width(t.chipLabel("Done")) + 12);
		p.button(x1 - 10 - doneW, y1 - 22, doneW, "Done", t.accentPrimary, true, true, this::onClose, null);
		if (toast != null && System.currentTimeMillis() < toastUntil) g.text(toast, x0 + 12, y1 - 18, t.good, t.textShadow);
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
