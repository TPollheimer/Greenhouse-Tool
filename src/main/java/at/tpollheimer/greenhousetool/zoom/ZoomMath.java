package at.tpollheimer.greenhousetool.zoom;

/** The etherwarp zoom's easing, without any game classes (so it can be tested on its own). */
public final class ZoomMath {
	private ZoomMath() {
	}

	/** Moves the zoom towards in (1) or out (0) by dt seconds of a transition that takes {@code seconds}. */
	public static float step(float progress, boolean in, float dt, float seconds) {
		if (seconds <= 0.001f) return in ? 1 : 0;
		float p = progress + (in ? dt : -dt) / seconds;
		return Math.max(0, Math.min(1, p));
	}

	/** Field-of-view multiplier at a point of the transition: eased (slow start, slow stop). */
	public static float factor(float progress, int percent) {
		float e = progress * progress * (3 - 2 * progress);
		float amount = Math.max(0, Math.min(90, percent)) / 100f;
		return 1 - amount * e;
	}

	/** Turning speed multiplier at a point of the zoom (1 = normal). */
	public static float mouseFactor(float progress, int percent) {
		float e = progress * progress * (3 - 2 * progress);
		float target = Math.max(10, Math.min(100, percent)) / 100f;
		return 1 - (1 - target) * e;
	}

	/** A key mapping (by its translation key) that zooms and isn't ours. */
	public static boolean isOtherZoomKey(String name) {
		return name.contains("zoom") && !name.contains("greenhouse_tool") && !name.contains("greenhouse-tool");
	}

	/**
	 * Whether to zoom: only at a block you could etherwarp to, so one at most {@code max} blocks away (no block in
	 * reach: no zoom), and only far ones, at least {@code min} away. Once zoomed it stays in until 1 block closer than
	 * {@code min}, so it doesn't flicker at that edge; past {@code max} it's out at once (you can't warp there).
	 */
	public static boolean shouldZoom(Double distance, int min, int max, boolean zoomed) {
		if (distance == null || distance > max) return false;
		return distance >= (zoomed ? min - 1 : min);
	}
}
