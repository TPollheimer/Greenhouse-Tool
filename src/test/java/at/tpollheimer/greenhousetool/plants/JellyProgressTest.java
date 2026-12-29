package at.tpollheimer.greenhousetool.plants;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** One line per greenhouse for all its jellybeans, once. */
class JellyProgressTest {
	private long now = 1_000_000;

	/** Stands on the plot for 20 s with these numbers; the lines it says. */
	private String stay(JellyProgress p, String key, int plot, int total, int reached, int done) {
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < 20; i++) {
			var s = p.on(key, plot, total, reached, done, now += 1_000);
			if (s != null) b.append(b.isEmpty() ? "" : "\n").append(s.text()).append(s.allReached() ? " !" : "");
		}
		return b.toString();
	}

	@Test
	void oneLineForThemAll() {
		var p = new JellyProgress(null);
		assertEquals("", stay(p, "a", 9, 12, 0, 0));
		assertEquals("Plot 9: 10/12 Magic Jellybeans are at 108/120 or more", stay(p, "a", 9, 12, 10, 0));
		assertEquals("", stay(p, "a", 9, 12, 10, 0), "once is enough");
		assertEquals("Plot 9: 12/12 Magic Jellybeans are at 108/120 or more !", stay(p, "a", 9, 12, 12, 0));
		assertEquals("Plot 9: 12/12 Magic Jellybeans are at 108/120 or more, 10 done", stay(p, "a", 9, 12, 12, 10));
		assertEquals("Plot 9: 12/12 Magic Jellybeans are done", stay(p, "a", 9, 12, 12, 12));
	}

	@Test
	void waitsUntilTheNumbersHold() {
		var p = new JellyProgress(null);
		for (int reached = 1; reached <= 10; reached++) assertNull(p.on("a", 9, 12, reached, 0, now += 1_000));
		assertEquals("Plot 9: 10/12 Magic Jellybeans are at 108/120 or more", stay(p, "a", 9, 12, 10, 0));
	}

	@Test
	void eachPlotOnceAlsoAfterComingBackOrRestarting() {
		var p = new JellyProgress(null);
		assertFalse(stay(p, "a", 9, 12, 10, 0).isEmpty());
		assertEquals("Plot 4: 3/16 Magic Jellybeans are at 108/120 or more", stay(p, "b", 4, 16, 3, 0));
		assertEquals("", stay(p, "a", 9, 12, 10, 0));
		var gson = new com.google.gson.Gson();
		var saved = gson.<java.util.Map<String, JellyProgress.Said>>fromJson(gson.toJson(p.said()),
				new com.google.gson.reflect.TypeToken<java.util.Map<String, JellyProgress.Said>>() { }.getType());
		assertEquals("", stay(new JellyProgress(saved), "a", 9, 12, 10, 0));
	}

	@Test
	void newOnesCountAfterTheHarvest() {
		var p = new JellyProgress(null);
		stay(p, "a", 9, 12, 12, 12);
		assertEquals("", stay(p, "a", 9, 12, 0, 0), "harvested, new ones growing");
		assertEquals("Plot 9: 5/12 Magic Jellybeans are at 108/120 or more", stay(p, "a", 9, 12, 5, 0));
		assertEquals("1/1 Magic Jellybean is done", JellyProgress.text(1, 1, 1));
	}
}
