package at.tpollheimer.greenhousetool.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.ui.HudStack.Box;

class HudStackTest {
	private static Map<String, Box> apart(int w, int h, Box... boxes) {
		Map<String, Box> out = new HashMap<>();
		for (Box b : HudStack.apart(List.of(boxes), w, h)) out.put(b.id(), b);
		assertEquals(boxes.length, out.size());
		return out;
	}

	@Test
	void theLowerBoxMovesDown() {
		// As in the screenshot: the tracker grew to 85 high and covered the hologram panel's title
		var m = apart(640, 360, new Box("tracker", 3, 52, 149, 57), new Box("hologram", 3, 98, 181, 64), new Box("gear", 3, 165, 116, 18));
		assertEquals(52, m.get("tracker").y());
		assertEquals(113, m.get("hologram").y());
		assertEquals(181, m.get("gear").y(), "pushed on by the hologram panel");
	}

	@Test
	void nothingMovesWithoutOverlap() {
		var m = apart(640, 360, new Box("tracker", 4, 40, 100, 50), new Box("hologram", 4, 90, 100, 50), new Box("coming", 300, 40, 200, 60));
		assertEquals(90, m.get("hologram").y());
		assertEquals(40, m.get("coming").y());
	}

	@Test
	void besideItWhenTheresNoRoomBelow() {
		var m = apart(640, 200, new Box("a", 4, 40, 100, 120), new Box("b", 4, 100, 100, 60));
		assertEquals(108, m.get("b").x());
		assertEquals(100, m.get("b").y());
	}

	@Test
	void neverOverlapsIfThereIsRoom() {
		Random r = new Random(4);
		for (int n = 0; n < 2_000; n++) {
			Box[] boxes = new Box[4];
			for (int i = 0; i < 4; i++) boxes[i] = new Box("b" + i, r.nextInt(200), r.nextInt(150), 60 + r.nextInt(120), 20 + r.nextInt(60));
			var out = HudStack.apart(List.of(boxes), 960, 540);
			for (Box a : out) for (Box b : out) if (a != b) assertFalse(a.hits(b), a + " " + b);
			for (Box a : out) assertTrue(a.y() + a.h() <= 540 && a.x() + a.w() <= 960, a.toString());
		}
	}
}
