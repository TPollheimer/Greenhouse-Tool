package at.tpollheimer.greenhousetool.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.theme.Theme;
import at.tpollheimer.greenhousetool.theme.Themes;
import at.tpollheimer.greenhousetool.tracker.TrackerData;
import at.tpollheimer.greenhousetool.ui.AccountsScreen;
import at.tpollheimer.greenhousetool.api.FlowDetail;
import at.tpollheimer.greenhousetool.api.SkyShardsApi;
import at.tpollheimer.greenhousetool.integration.Hologram;
import at.tpollheimer.greenhousetool.integration.GroundPreview;
import at.tpollheimer.greenhousetool.gear.GearCheck;
import java.util.List;
import at.tpollheimer.greenhousetool.ui.GreenhouseScreen;
import at.tpollheimer.greenhousetool.ui.HudEditScreen;
import at.tpollheimer.greenhousetool.meme.GemstoneMeme;
import at.tpollheimer.greenhousetool.ui.SettingsScreen;

/**
 * Starts the real game, opens every screen in every theme with live SkyShards data and saves screenshots
 * (build/run/clientGameTest/screenshots). Fails if a screen throws or never finishes loading.
 */
@SuppressWarnings("UnstableApiUsage")
public class ScreenshotTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> {
			mc.options.guiScale().set(3);
			seedTracker();
		});
		context.getInput().resizeWindow(1920, 1080);
		context.waitTicks(10);

		// The account screens work from the title screen
		for (Theme theme : Themes.all()) {
			String id = theme.id;
			context.runOnClient(mc -> Themes.select(id));
			context.setScreen(() -> new AccountsScreen(null));
			context.getInput().setCursorPos(2, 1078); // opening a screen recenters the mouse; move it off the UI so no tooltip shows
			context.waitTicks(3);
			context.takeScreenshot("accounts-" + id);
		}
		context.setScreen(() -> null);

		// Everything else is used in-game: item icons only exist once a world is loaded
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			context.runOnClient(mc -> {
				ModConfig.get().hudOnlyInGarden = false;
				ModConfig.get().holoOnlyInGarden = false;
				ModConfig.get().gearOnlyInGarden = false;
			});
			for (Theme theme : Themes.all()) {
				String id = theme.id;
				context.runOnClient(mc -> Themes.select(id));
				context.setScreen(() -> null);
				context.waitTicks(3);
				context.takeScreenshot("hud-" + id);

				context.setScreen(() -> new GreenhouseScreen(GreenhouseScreen.Tab.FLOWS));
				context.getInput().setCursorPos(2, 1078); // opening a screen recenters the mouse; move it off the UI so no tooltip shows
				context.waitFor(mc -> Platform.screen() instanceof GreenhouseScreen s && s.settled(), 20 * 60);
				context.runOnClient(mc -> {
					if (Platform.screen() instanceof GreenhouseScreen s && s.hasRows()) s.selectIndex(1);
				});
				context.waitFor(mc -> Platform.screen() instanceof GreenhouseScreen s && s.settled(), 20 * 60);
				context.waitTicks(40); // player-head textures download in the background
				context.takeScreenshot("flows-" + id);

				context.runOnClient(mc -> ((GreenhouseScreen) Platform.screen()).showTab(GreenhouseScreen.Tab.TRACKER));
				context.waitTicks(3);
				context.takeScreenshot("tracker-" + id);
				if (id.equals("glass")) {
					for (int r = 1; r <= 2; r++) {
						int range = r;
						context.runOnClient(mc -> GreenhouseScreen.setTrackerRange(range));
						context.waitTicks(3);
						context.takeScreenshot("tracker-" + id + (range == 1 ? "-30d" : "-all"));
					}
					context.runOnClient(mc -> GreenhouseScreen.setTrackerRange(0));
				}
			}
			context.setScreen(() -> null);

			// Reopening goes back to where you left off: same flow, same tab
			context.setScreen(() -> new GreenhouseScreen(GreenhouseScreen.Tab.FLOWS));
			context.waitFor(mc -> Platform.screen() instanceof GreenhouseScreen s && s.settled(), 20 * 60);
			context.runOnClient(mc -> ((GreenhouseScreen) Platform.screen()).selectIndex(5));
			context.waitFor(mc -> Platform.screen() instanceof GreenhouseScreen s && s.settled(), 20 * 60);
			String picked = context.computeOnClient(mc -> ((GreenhouseScreen) Platform.screen()).selectedId());
			context.setScreen(() -> null);
			context.waitTicks(3);
			context.setScreen(GreenhouseScreen::new);
			context.waitFor(mc -> Platform.screen() instanceof GreenhouseScreen s && s.settled(), 20 * 60);
			String reopened = context.computeOnClient(mc -> ((GreenhouseScreen) Platform.screen()).selectedId());
			if (picked == null || !picked.equals(reopened)) {
				throw new AssertionError("Reopened on flow " + reopened + " instead of " + picked);
			}
			context.runOnClient(mc -> ((GreenhouseScreen) Platform.screen()).showTab(GreenhouseScreen.Tab.TRACKER));
			context.setScreen(() -> null);
			context.waitTicks(3);
			context.setScreen(GreenhouseScreen::new);
			GreenhouseScreen.Tab reopenedTab = context.computeOnClient(mc -> ((GreenhouseScreen) Platform.screen()).tab());
			if (reopenedTab != GreenhouseScreen.Tab.TRACKER) throw new AssertionError("Reopened on tab " + reopenedTab + " instead of TRACKER");
			context.runOnClient(mc -> ModConfig.get().lastTab = "FLOWS");
			context.setScreen(() -> null);

			// The HUD with a hologram on the plot, and the HUD editor
			FlowDetail flow = SkyShardsApi.detail(picked).join();
			context.runOnClient(mc -> Hologram.setForTest(flow, 0, 0, 1, true));
			context.runOnClient(mc -> GroundPreview.setMissingForTest(new java.util.LinkedHashMap<>(java.util.Map.of("soul_sand", 3))));
			context.runOnClient(mc -> GearCheck.setForTest(List.of(
					new GearCheck.Line("Rose Dragon", "", GearCheck.State.OK),
					new GearCheck.Line("Helianthus armor", "4/4", GearCheck.State.OK),
					new GearCheck.Line("Rooted equipment", "2/3", GearCheck.State.BAD),
					new GearCheck.Line("Zorro's Cape", "open /equipment once", GearCheck.State.UNKNOWN)),
					new GearCheck.Line("Coalroot", "missing Turbo-Warts", GearCheck.State.BAD)));
			context.waitTicks(3);
			context.takeScreenshot("hud-hologram");
			// Following the flow on the plot: step, fit, exits
			context.runOnClient(mc -> at.tpollheimer.greenhousetool.flow.FlowFollow.setForTest(new at.tpollheimer.greenhousetool.flow.FlowFollow.Status(
					flow.title, 1, 1, 0, 2, "Grow", "Water every login",
					new at.tpollheimer.greenhousetool.flow.PlotMatch.Result(0, 28, 24, java.util.Map.of("carrot", 2, "potato", 2),
							List.of(new at.tpollheimer.greenhousetool.flow.PlotMatch.Plant("melon", 3, 3, 1, 4, 4, false, false)), 0, 72, 9, 0.82, List.of()),
					List.of(new at.tpollheimer.greenhousetool.flow.FlowConditions.Exit(at.tpollheimer.greenhousetool.flow.FlowConditions.Tri.FALSE,
									"When 4 x Scourroot harvested \u2192 Step 2", 1, "2/4 harvested"),
							new at.tpollheimer.greenhousetool.flow.FlowConditions.Exit(at.tpollheimer.greenhousetool.flow.FlowConditions.Tri.UNKNOWN,
									"When you have 64+ Wheat \u2192 Step 2", 1, "10/64 Wheat in inventory")),
					null)));
			context.waitTicks(3);
			context.takeScreenshot("hud-follow");
			context.runOnClient(mc -> at.tpollheimer.greenhousetool.flow.FlowFollow.setForTest(null));
			// Meme: the cat mining a gemstone, then the Glossy montage (muted in the test)
			context.runOnClient(mc -> {
				ModConfig.get().memeSound = false;
				GemstoneMeme.onGemBroken(net.minecraft.world.item.Items.STAINED_GLASS.red());
			});
			context.waitTicks(10);
			context.takeScreenshot("meme-cat");
			context.runOnClient(mc -> {
				GemstoneMeme.onGemBroken(net.minecraft.world.item.Items.STAINED_GLASS.purple());
				GemstoneMeme.onGlossy();
			});
			context.waitTicks(20);
			context.takeScreenshot("meme-glossy");
			context.waitTicks(25);
			context.takeScreenshot("meme-glossy-2");
			boolean hidden = context.computeOnClient(mc -> GemstoneMeme.hidesHud());
			if (!hidden) throw new AssertionError("The montage should hide the other HUDs");
			context.waitTicks(140);

			// A dye drop starts the same montage, with the dye's name and item
			context.runOnClient(mc -> GemstoneMeme.onDye("Wild Strawberry Dye", net.minecraft.world.item.ItemStack.EMPTY));
			context.waitTicks(30);
			context.takeScreenshot("meme-dye");
			context.waitTicks(190);
			boolean back = context.computeOnClient(mc -> !GemstoneMeme.hidesHud());
			if (!back) throw new AssertionError("The HUD should be back after the montage");

			// Etherwarp zoom: in, then out again (the camera hook must be running for this to move)
			context.runOnClient(mc -> at.tpollheimer.greenhousetool.zoom.EtherwarpZoom.setForTest(true));
			context.waitTicks(20);
			float zoomed = context.computeOnClient(mc -> at.tpollheimer.greenhousetool.zoom.EtherwarpZoom.progress());
			context.takeScreenshot("etherwarp-zoom");
			context.runOnClient(mc -> at.tpollheimer.greenhousetool.zoom.EtherwarpZoom.setForTest(false));
			context.waitTicks(20);
			float out = context.computeOnClient(mc -> at.tpollheimer.greenhousetool.zoom.EtherwarpZoom.progress());
			context.runOnClient(mc -> at.tpollheimer.greenhousetool.zoom.EtherwarpZoom.setForTest(null));
			if (zoomed < 0.99f || out > 0.01f) throw new AssertionError("Etherwarp zoom: in " + zoomed + ", out " + out);

			// Your own clips: made-up test strips (coloured blocks) for the cat, a chaos clip and the ending
			context.runOnClient(mc -> {
				try {
					java.nio.file.Path dir = GemstoneMeme.folder();
					writeClip(dir, "cat", 0xFFFF8800, 40, 60, 2000);
					writeClip(dir.resolve("chaos"), "test", 0xFF00CCFF, 48, 27, 1000);
					writeClip(dir, "ending", 0xFFFF00CC, 64, 36, 10000);
					// full-screen overlays: a frame around the edges that runs all the time, and one in the sequence
					writeOverlay(dir.resolve("overlay"), "a_loop", 0xFFFFEE00, ",\"loop\":true");
					writeOverlay(dir.resolve("overlay"), "b_turn", 0xFFFF3300, "");
				} catch (java.io.IOException e) {
					throw new RuntimeException(e);
				}
				GemstoneMeme.loadFiles();
				GemstoneMeme.onGemBroken(net.minecraft.world.item.Items.STAINED_GLASS.lime());
			});
			context.waitTicks(10);
			context.takeScreenshot("meme-own-cat");
			context.runOnClient(mc -> GemstoneMeme.onGlossy());
			context.waitTicks(30);
			context.takeScreenshot("meme-own-chaos");
			// The chaos takes 10 s of real time; the test machine runs slowly, so wait for the ending itself
			context.waitFor(mc -> GemstoneMeme.phase() == GemstoneMeme.Phase.ENDING, 20 * 120);
			context.waitTicks(5);
			context.takeScreenshot("meme-own-ending");
			context.runOnClient(mc -> {
				try {
					java.nio.file.Path dir = GemstoneMeme.folder();
					for (String f : new String[] {"cat.png", "cat.json", "ending.png", "ending.json", "chaos/test.png", "chaos/test.json", "overlay/a_loop.png", "overlay/a_loop.json", "overlay/b_turn.png", "overlay/b_turn.json"}) java.nio.file.Files.deleteIfExists(dir.resolve(f));
				} catch (java.io.IOException e) {
					throw new RuntimeException(e);
				}
				GemstoneMeme.loadFiles();
			});
			context.waitTicks(60);

			for (Theme theme : Themes.all()) {
				String id = theme.id;
				context.runOnClient(mc -> Themes.select(id));
				context.setScreen(HudEditScreen::new);
				context.getInput().setCursorPos(2, 1078);
				context.waitTicks(3);
				context.takeScreenshot("hud-edit-" + id);
				context.setScreen(() -> new SettingsScreen(null, "General"));
				context.getInput().setCursorPos(2, 1078);
				context.waitTicks(3);
				context.takeScreenshot("settings-" + id);
				for (String topic : new String[] {"HUDs", "Memes", "Etherwarp zoom"}) {
					if (!id.equals("glass") && !topic.equals("Memes")) continue;
					context.setScreen(() -> new SettingsScreen(null, topic));
					context.getInput().setCursorPos(2, 1078);
					context.waitTicks(3);
					context.takeScreenshot("settings-" + id + "-" + topic.toLowerCase(java.util.Locale.ROOT).replace(' ', '-'));
				}
			}
			context.setScreen(() -> null);
		}
		context.runOnClient(mc -> Themes.select("glass"));
		// All greenhouses and one from above, with made-up plots
		context.runOnClient(mc -> seedPlots());
		context.setScreen(() -> new at.tpollheimer.greenhousetool.ui.PlotsScreen(null));
		context.getInput().setCursorPos(2, 1078);
		context.waitTicks(3);
		context.takeScreenshot("plots");
		context.runOnClient(mc -> at.tpollheimer.greenhousetool.onboarding.Changelog.load());
		context.setScreen(() -> new at.tpollheimer.greenhousetool.ui.WhatsNewScreen(null));
		context.getInput().setCursorPos(2, 1078);
		context.waitTicks(3);
		context.takeScreenshot("whats-new");
		for (int i = 0; i < 11; i++) {
			final int page = i;
			context.setScreen(() -> {
				var tour = new at.tpollheimer.greenhousetool.ui.TourScreen(null);
				for (int k = 0; k < page; k++) tour.next();
				return tour;
			});
			context.getInput().setCursorPos(2, 1078);
			context.waitTicks(2);
			context.takeScreenshot("tour-" + (page + 1));
		}
		context.setScreen(() -> new at.tpollheimer.greenhousetool.ui.PlotDetailScreen(null,
				at.tpollheimer.greenhousetool.plants.Greenhouses.all().getFirst()));
		context.getInput().setCursorPos(2, 1078);
		context.waitTicks(3);
		context.takeScreenshot("plot-detail");
		// The mouse screen, with a stand-in Kone Aimo
		context.runOnClient(mc -> at.tpollheimer.greenhousetool.mouse.MouseService.useForTest(at.tpollheimer.greenhousetool.mouse.FakeAimo::new));
		var mouse = context.computeOnClient(mc -> new at.tpollheimer.greenhousetool.ui.MouseScreen(null));
		context.setScreen(() -> mouse);
		context.getInput().setCursorPos(2, 1078);
		for (int i = 0; i < 40 && context.computeOnClient(mc -> at.tpollheimer.greenhousetool.mouse.MouseService.state()) != at.tpollheimer.greenhousetool.mouse.MouseService.State.READY; i++) context.waitTicks(2);
		String[] names = {"mouse-performance", "mouse-lighting", "mouse-buttons"};
		for (int tab = 0; tab < 3; tab++) {
			final int tb = tab;
			context.runOnClient(mc -> mouse.showForTest(tb, false, -1, false));
			context.waitTicks(2);
			context.takeScreenshot(names[tab]);
		}
		context.runOnClient(mc -> mouse.showForTest(2, true, 19, false));
		context.waitTicks(2);
		context.takeScreenshot("mouse-buttons-picker");
		context.runOnClient(mc -> mouse.showForTest(2, true, 19, true));
		context.waitTicks(2);
		context.takeScreenshot("mouse-buttons-key");
		context.runOnClient(mc -> {
			at.tpollheimer.greenhousetool.mouse.MouseService.useForTest(() -> null);
			at.tpollheimer.greenhousetool.mouse.MouseService.connect();
		});
		context.setScreen(() -> new at.tpollheimer.greenhousetool.ui.MouseScreen(null));
		context.waitTicks(6);
		context.takeScreenshot("mouse-permission");
		// An unsupported mouse: named, with its read-only details
		context.runOnClient(mc -> at.tpollheimer.greenhousetool.mouse.MouseService.unsupportedForTest(new at.tpollheimer.greenhousetool.mouse.MouseFinder.Found(
				"Turtle Beach Kone II Air", 0x1E7D, 0x2C00, java.util.List.of(new at.tpollheimer.greenhousetool.mouse.MouseFinder.Interface("/dev/hidraw3", 2,
						"usage pages: 0x0001, 0xff00\nfeature 0x00: 64 bytes\ninput 0x01: 8 bytes\n", "0600ff0901")))));
		context.setScreen(() -> new at.tpollheimer.greenhousetool.ui.MouseScreen(null));
		context.waitTicks(6);
		context.takeScreenshot("mouse-unsupported");
		context.runOnClient(mc -> {
			at.tpollheimer.greenhousetool.mouse.MouseService.unsupportedForTest(null);
			at.tpollheimer.greenhousetool.mouse.MouseService.useForTest(null);
		});
		context.setScreen(() -> null);
	}

	/** Two made-up greenhouses: Jellybean + Chorus, and a mixed one. */
	private static void seedPlots() {
		long now = System.currentTimeMillis();
		String[][] crops = {{"Magic Jellybean", "120", "1", "1"}, {"Chorus Fruit", "12", "1", "1"}, {"Lonelily", "10", "1", "1"}, {"Fleshtrap", "14", "2", "2"},
				{"Sunflower", "1", "1", "1"}};
		for (int n = 0; n < 2; n++) {
			var s = new at.tpollheimer.greenhousetool.plants.Greenhouses.Snapshot();
			s.cornerX = 43 + 96 * n;
			s.cornerZ = 43;
			s.number = n == 0 ? 4 : 12;
			s.savedAt = now - n * 14 * 60_000L;
			java.util.Random r = new java.util.Random(n);
			for (int z = 0; z < 10; z++) {
				for (int x = 0; x < 10; x++) {
					if ((x + z) % 3 == 0) continue;
					String[] c = crops[n == 0 ? (x % 2) : r.nextInt(crops.length)];
					int w = Integer.parseInt(c[2]);
					if (w > 1 && (x % 2 != 1 || z % 2 != 1 || x > 8 || z > 8)) c = crops[2];
					w = Integer.parseInt(c[2]);
					var p = new at.tpollheimer.greenhousetool.plants.Greenhouses.PlantSnap();
					p.crop = c[0];
					p.max = Integer.parseInt(c[1]);
					p.w = p.h = w;
					p.x = x;
					p.z = z;
					p.mutation = true;
					p.placed = c[0].equals("Sunflower");
					p.from = p.to = r.nextInt(p.max + 1);
					p.key = (s.cornerX + x) + ",73," + (s.cornerZ + z);
					if (!p.placed && r.nextBoolean()) {
						p.water = r.nextDouble() * 200 - 100;
						p.loss = 15;
					}
					s.plants.add(p);
					if (p.from < p.max && !p.placed) s.events.add(new at.tpollheimer.greenhousetool.plants.PlantEvents.Event(now + (p.max - p.from) * 3_600_000L,
							at.tpollheimer.greenhousetool.plants.PlantEvents.Kind.GROWN, p.crop + " fully grown", "Plot " + s.number, p.key));
					if (p.placed) s.events.add(new at.tpollheimer.greenhousetool.plants.PlantEvents.Event(now + 60 * 3_600_000L,
							at.tpollheimer.greenhousetool.plants.PlantEvents.Kind.DECAY, p.crop + " may decay", "Plot " + s.number, p.key));
				}
			}
			s.chorusYoung = n == 0 ? 14 : 0;
			s.chorusFree = 31;
			at.tpollheimer.greenhousetool.plants.Greenhouses.putForTest(s);
		}
	}

	/** A few days of made-up harvests so the tracker screens have something to show. */
	private static void seedTracker() {
		TrackerData data = TrackerData.get();
		if (!data.sessions.isEmpty()) return;
		long now = System.currentTimeMillis();
		data.trackingSince = now - 5 * 86_400_000L;
		data.stageAnchor = now + 37 * 60_000L;
		String[][] drops = {{"cactus", "41000"}, {"sugar_cane", "54000"}, {"ethereal_vine", "3"}, {"fermento", "1"}, {"chloronite", "1"}};
		for (int i = 0; i < 12; i++) {
			TrackerData.Session s = new TrackerData.Session();
			s.start = now - i * 9 * 3_600_000L - 7_200_000L;
			s.end = s.start + 95_000;
			s.cells = 40 + (i * 7) % 23;
			for (String[] d : drops) s.items.put(d[0], (double) Math.round(Double.parseDouble(d[1]) * (0.8 + (i % 5) * 0.1)));
			data.sessions.addFirst(s);
		}
		// Older harvests, every other day for almost three months, so "30 days" and "all time" have something too
		data.trackingSince = now - 85 * 86_400_000L;
		for (int k = 1; k <= 40; k++) {
			TrackerData.Session s = new TrackerData.Session();
			s.start = now - 5 * 86_400_000L - k * 2 * 86_400_000L;
			s.end = s.start + 95_000;
			s.cells = 30 + (k * 5) % 30;
			for (String[] d : drops) s.items.put(d[0], (double) Math.round(Double.parseDouble(d[1]) * (0.5 + (k % 7) * 0.12)));
			data.sessions.addFirst(s);
		}
		ModConfig.get().activeFlowTitle = "Chloronite";
		ModConfig.get().activeFlowExpected = 3_957_726;
	}

	/** A strip of 6 frames: a block that grows, with a darker border, as a stand-in animation. */
	private static void writeClip(java.nio.file.Path dir, String name, int argb, int w, int h, int ms) throws java.io.IOException {
		writeClip(dir, name, argb, w, h, ms, "");
	}

	private static void writeClip(java.nio.file.Path dir, String name, int argb, int w, int h, int ms, String extraJson) throws java.io.IOException {
		java.nio.file.Files.createDirectories(dir);
		int frames = 6;
		java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w * frames, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		for (int f = 0; f < frames; f++) {
			int inset = (frames - 1 - f) * Math.min(w, h) / (frames * 3);
			for (int y = inset; y < h - inset; y++) {
				for (int x = inset; x < w - inset; x++) {
					boolean edge = y == inset || x == inset || y == h - inset - 1 || x == w - inset - 1;
					img.setRGB(f * w + x, y, edge ? 0xFF000000 : argb);
				}
			}
		}
		javax.imageio.ImageIO.write(img, "png", dir.resolve(name + ".png").toFile());
		java.nio.file.Files.writeString(dir.resolve(name + ".json"), "{\"frames\":" + frames + ",\"fps\":" + (frames * 1000 / ms) + ",\"width\":" + w + ",\"height\":" + h + extraJson + "}");
	}

	/** A 64x36 overlay: transparent in the middle, a coloured frame at the edges (like the green-screen packs). */
	private static void writeOverlay(java.nio.file.Path dir, String name, int argb, String extraJson) throws java.io.IOException {
		java.nio.file.Files.createDirectories(dir);
		int w = 64, h = 36, frames = 4;
		java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w * frames, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		for (int f = 0; f < frames; f++) {
			int band = 2 + f;
			for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
				if (x < band || y < band || x >= w - band || y >= h - band) img.setRGB(f * w + x, y, argb);
			}
		}
		javax.imageio.ImageIO.write(img, "png", dir.resolve(name + ".png").toFile());
		java.nio.file.Files.writeString(dir.resolve(name + ".json"), "{\"frames\":4,\"fps\":8,\"width\":64,\"height\":36" + extraJson + "}");
	}
}
