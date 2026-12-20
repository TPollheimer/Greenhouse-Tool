package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.data.GameData;
import at.tpollheimer.greenhousetool.data.Layout;

/** Layout codes taken from the live SkyShards rankings. */
class LayoutTest {
	@BeforeAll
	static void data() {
		GameData.loadBundled();
	}

	@Test
	void chloroniteLayoutMatchesTheSitesSummary() {
		Layout l = Layout.decode("K9Yp0ynSMUzRSdEx1zHTMa2p1MmrSXdKS0lOzQBSiTDglOiY5AjG6YmJSYlgjBAjXZ0eAA");
		assertNotNull(l);
		assertEquals(Map.of("shadevine", 6, "chloronite", 16), l.counts(true));
		Map<String, Integer> placed = l.counts(false);
		assertEquals(53, placed.get("coalroot"));
		assertEquals(12, placed.get("thornshade"));
		assertEquals(4, placed.get("sugar_cane"));
		assertEquals(4, placed.get("cactus"));
		assertEquals(1, placed.get("zombud"));
	}

	@Test
	void scourrootLayout() {
		Layout l = Layout.decode("M9IxrMmtSXR0hKMkJAQByLIQ4SQ4hS7r6IhqAkIWAA");
		assertNotNull(l);
		assertEquals(Map.of("scourroot", 72), l.counts(true));
		assertEquals(Map.of("carrot", 16, "potato", 12), l.counts(false));
	}

	@Test
	void bigMutationsCoverTheirWholeFootprint() {
		Layout l = Layout.decode("q9QxtKwxTK9JSkyEoMRERz0oStTTS4KgpMQksCyQdNRLQpYFkiA9IFmgNFw2Ca4XJJEEUQIA");
		assertNotNull(l);
		assertEquals(9, l.counts(true).get("glasscorn"));
		Layout.Placement first = l.placements().stream().filter(p -> p.itemId().equals("glasscorn")).findFirst().orElseThrow();
		assertEquals(2, first.size());
		assertSame(first, l.at(first.row() + 1, first.col() + 1), "a 2x2 Glasscorn covers the cell diagonally below its corner");
		int covered = 0;
		for (int r = 0; r < Layout.SIZE; r++) for (int c = 0; c < Layout.SIZE; c++) if (l.at(r, c) != null && l.at(r, c).itemId().equals("glasscorn")) covered++;
		assertEquals(36, covered);
	}

	@Test
	void garbageIsNotALayout() {
		assertNull(Layout.decode(""));
		assertNull(Layout.decode("not-a-layout"));
		assertNull(Layout.decode("AAAA"));
	}
}
