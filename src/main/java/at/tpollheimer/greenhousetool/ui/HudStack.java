package at.tpollheimer.greenhousetool.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Keeps the HUD boxes apart. Boxes grow and shrink while you play (chorus risk, flow steps …), so one can run into the
 * next. The upper one stays where you put it, the lower one moves down just enough, or beside it if there's no room
 * below. Only for drawing: the places you chose stay saved. Pure.
 */
public final class HudStack {
	public static final int GAP = 4;

	/** A box where it's wanted. */
	public record Box(String id, int x, int y, int w, int h) {
		boolean hits(Box o) {
			return x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h;
		}
	}

	private HudStack() {
	}

	public static List<Box> apart(List<Box> wanted, int screenW, int screenH) {
		List<Box> order = new ArrayList<>(wanted);
		order.sort(Comparator.comparingInt(Box::y)); // stable: at the same height the first one stays
		List<Box> placed = new ArrayList<>();
		for (Box b : order) placed.add(free(b, placed, screenW, screenH));
		return placed;
	}

	private static Box free(Box b, List<Box> placed, int screenW, int screenH) {
		int x = b.x();
		// Down first; if that runs off the screen, right of whatever is in the way and down again from there
		for (int column = 0; column <= placed.size(); column++) {
			Box at = new Box(b.id(), x, b.y(), b.w(), b.h());
			int right = -1;
			for (Box o = blocker(at, placed); o != null; o = blocker(at, placed)) {
				right = Math.max(right, o.x() + o.w() + GAP);
				at = new Box(b.id(), x, o.y() + o.h() + GAP, b.w(), b.h());
			}
			if (right < 0 || at.y() + at.h() <= screenH) return at;
			if (right + b.w() > screenW) break;
			x = right;
		}
		return b; // no room anywhere: better on top of another than gone
	}

	private static Box blocker(Box b, List<Box> placed) {
		for (Box o : placed) if (b.hits(o)) return o;
		return null;
	}
}
