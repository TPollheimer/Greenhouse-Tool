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
import at.tpollheimer.greenhousetool.ui.GreenhouseScreen;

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
			context.runOnClient(mc -> ModConfig.get().hudOnlyInGarden = false);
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
			}
			context.setScreen(() -> null);
		}
		context.runOnClient(mc -> Themes.select("glass"));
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
		ModConfig.get().activeFlowTitle = "Chloronite";
		ModConfig.get().activeFlowExpected = 3_957_726;
	}
}
