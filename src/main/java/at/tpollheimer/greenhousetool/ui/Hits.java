package at.tpollheimer.greenhousetool.ui;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.chat.Component;

/** Click areas and tooltips registered while a frame is drawn; checked on the next click. */
public final class Hits {
	public record Hit(int x, int y, int w, int h, Runnable action, List<Component> tooltip) {
		public boolean contains(double mx, double my) {
			return w > 0 && h > 0 && mx >= x && my >= y && mx < x + w && my < y + h;
		}
	}

	private List<Hit> current = new ArrayList<>();
	private List<Hit> last = new ArrayList<>();

	/** Call at the start of a frame. */
	public void begin() {
		last = current;
		current = new ArrayList<>();
	}

	public void add(int x, int y, int w, int h, Runnable action, List<Component> tooltip) {
		current.add(new Hit(x, y, w, h, action, tooltip));
	}

	/** Runs the topmost clickable area under the mouse in the last drawn frame; true if one did. */
	public boolean click(double mx, double my) {
		List<Hit> list = current.isEmpty() ? last : current;
		for (int i = list.size() - 1; i >= 0; i--) {
			Hit h = list.get(i);
			if (h.action() != null && h.contains(mx, my)) {
				h.action().run();
				return true;
			}
		}
		return false;
	}

	public List<Component> tooltipAt(int mx, int my) {
		for (int i = current.size() - 1; i >= 0; i--) {
			Hit h = current.get(i);
			if (h.tooltip() != null && h.contains(mx, my)) return h.tooltip();
		}
		return null;
	}
}
