package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.theme.Theme;
import at.tpollheimer.greenhousetool.theme.Themes;

/** Every bundled theme loads, and its text is readable on its own panels (WCAG contrast). */
class ThemeTest {
	@BeforeAll
	static void load() {
		Themes.load(null);
	}

	@Test
	void allThreeLooksAreBundled() {
		List<String> ids = Themes.all().stream().map(t -> t.id).toList();
		assertEquals(List.of("glass", "ledger", "lab"), ids);
		Set<String> names = new HashSet<>();
		for (Theme t : Themes.all()) assertTrue(names.add(t.name), "duplicate name " + t.name);
		assertTrue(Themes.select("ledger"));
		assertEquals("lab", Themes.next().id);
		assertFalse(Themes.select("nope"));
	}

	@Test
	void textIsReadable() {
		for (Theme t : Themes.all()) {
			for (Theme.Panel p : List.of(t.panel, t.panel2)) {
				int bg = over(p.fill, over(t.backdropTop, 0xFF202020));
				assertContrast(t, "text", t.text, bg, 4.5);
				assertContrast(t, "secondary text", t.textSecondary, bg, 4.5);
				assertContrast(t, "labels", t.label, bg, 3.0);
				assertContrast(t, "coins", t.coins, bg, 3.0);
				for (int rarity : new int[]{t.common, t.uncommon, t.rare, t.epic, t.legendary}) assertContrast(t, "rarity", rarity, bg, 3.0);
			}
		}
	}

	@Test
	void eventColoursAreReadableAndTellApart() {
		for (Theme t : Themes.all()) {
			// On the HUD over a mid-dark world, and on the window
			for (int bg : new int[] {over(t.hudFill, 0xFF303030), over(t.panel.fill, over(t.backdropTop, 0xFF202020))}) {
				assertContrast(t, "fully grown", t.eventGrown, bg, 4.5);
				assertContrast(t, "needs water", t.eventWater, bg, 4.5);
				assertContrast(t, "may decay", t.eventDecay, bg, 4.5);
			}
			int g = t.eventGrown, w = t.eventWater, d = t.eventDecay;
			assertTrue((g >> 8 & 255) > (g >> 16 & 255) && (g >> 8 & 255) > (g & 255), t.id + ": grown is green");
			assertTrue((w & 255) > (w >> 16 & 255) && (w & 255) > (w >> 8 & 255), t.id + ": water is blue");
			assertTrue((d >> 16 & 255) > (d >> 8 & 255) && (d >> 16 & 255) > (d & 255), t.id + ": decay is red");
		}
	}

	@Test
	void customThemesOnlyNeedTheirChanges() {
		Theme base = Themes.get("glass");
		Theme custom = Theme.parse(com.google.gson.JsonParser.parseString("{\"id\":\"mine\",\"coins\":\"#123456\"}").getAsJsonObject(), base);
		assertEquals("mine", custom.id);
		assertEquals(0xFF123456, custom.coins);
		assertEquals(base.text, custom.text);
		assertEquals(base.panel.fill, custom.panel.fill);
		assertNotSame(base.panel, custom.panel);
	}

	@Test
	void colorFormats() {
		assertEquals(0xFF112233, Theme.color("#112233"));
		assertEquals(0x80112233, Theme.color("#80112233"));
		assertEquals(0xFFAABBCC, Theme.color("#ABC"));
		assertThrows(IllegalArgumentException.class, () -> Theme.color("#12"));
	}

	private static void assertContrast(Theme t, String what, int fg, int bg, double min) {
		double c = contrast(over(fg, bg), bg);
		assertTrue(c >= min, t.id + ": " + what + " contrast " + String.format("%.2f", c) + " < " + min);
	}

	/** Alpha-blends fg over an opaque bg. */
	static int over(int fg, int bg) {
		double a = (fg >>> 24) / 255.0;
		int r = (int) Math.round(((fg >> 16) & 255) * a + ((bg >> 16) & 255) * (1 - a));
		int g = (int) Math.round(((fg >> 8) & 255) * a + ((bg >> 8) & 255) * (1 - a));
		int b = (int) Math.round((fg & 255) * a + (bg & 255) * (1 - a));
		return 0xFF000000 | (r << 16) | (g << 8) | b;
	}

	static double contrast(int a, int b) {
		double la = lum(a), lb = lum(b);
		return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
	}

	static double lum(int c) {
		double[] ch = {((c >> 16) & 255) / 255.0, ((c >> 8) & 255) / 255.0, (c & 255) / 255.0};
		for (int i = 0; i < 3; i++) ch[i] = ch[i] <= 0.03928 ? ch[i] / 12.92 : Math.pow((ch[i] + 0.055) / 1.055, 2.4);
		return 0.2126 * ch[0] + 0.7152 * ch[1] + 0.0722 * ch[2];
	}
}
