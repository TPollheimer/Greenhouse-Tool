package at.tpollheimer.greenhousetool.plants;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;

/**
 * Magic Jellybean at 108/120: time to switch to the Jellybean + Chorus layout. A title with a sound, a chat line, a
 * countdown in the tracker HUD and a different label colour. Once per plant.
 */
public final class JellyAlert {
	public static final String CROP = "Magic Jellybean";
	public static final int STAGE = 108;
	private static final long TITLE_MS = 3500;

	private static JellyProgress progress = new JellyProgress(null);
	private static long titleUntil;
	private static String titleSub = "";
	/** Earliest time a growing jellybean on this plot reaches 108 (0 = one has, -1 = none growing). */
	private static volatile long eta = -1;

	private JellyAlert() {
	}

	public static long eta() {
		return eta;
	}

	public static boolean reached(StageTable.Crop crop, int stage) {
		return CROP.equals(crop.name()) && stage >= STAGE;
	}

	/** Called with every growing jellybean found and the time it gets to 108 (0 if it has). */
	static void update(long earliest) {
		eta = earliest;
	}

	/** The jellybeans on the plot you're on (fully loaded): one chat line for all of them when more got there. */
	static void onPlot(String key, int plot, int total, int reached, int done, long now) {
		if (!ModConfig.get().jellyAlert) return;
		JellyProgress.Say say = progress.on(key, plot, total, reached, done, now);
		if (say == null) return;
		if (say.allReached()) {
			titleUntil = now + TITLE_MS;
			titleSub = "Switch to the Jellybean + Chorus plot";
			Platform.pling();
		}
		var line = Component.literal("[Greenhouse Tool] ").withStyle(ChatFormatting.DARK_GREEN)
				.append(Component.literal(say.text()).withStyle(ChatFormatting.LIGHT_PURPLE));
		if (say.allReached()) line.append(Component.literal(": time for the Jellybean + Chorus plot.").withStyle(ChatFormatting.GRAY));
		Platform.message(line);
	}

	/** What was said per plot, saved with the plot data. */
	static java.util.Map<String, JellyProgress.Said> said() {
		return progress.said();
	}

	static void load(java.util.Map<String, JellyProgress.Said> said) {
		progress = new JellyProgress(said);
	}

	public static void render(Gfx g) {
		if (System.currentTimeMillis() > titleUntil) return;
		String title = "JELLYBEAN " + STAGE + "/120";
		int w = Platform.guiWidth(), h = Platform.guiHeight();
		g.push();
		g.translate(w / 2f, h / 3f);
		g.scale(3f);
		g.text(title, -g.width(title) / 2, -9, 0xFFFF55FF, true);
		g.pop();
		g.text(titleSub, (w - g.width(titleSub)) / 2, h / 3 + 6, 0xFFFFFFFF, true);
	}
}
