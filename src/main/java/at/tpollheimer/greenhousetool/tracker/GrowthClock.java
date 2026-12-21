package at.tpollheimer.greenhousetool.tracker;

/**
 * The maths behind an accurate growth-stage timer (approach from MagicAddons, GPL-3.0):
 * <ul>
 * <li>The greenhouse grows on the server's game ticks. While you're in the Garden, real time that the server didn't
 * tick (lag) pushes the next stage back by the same amount. Away from the Garden it runs on real time.</li>
 * <li>The cycle length is learnt from two Plant Diagnostics readings some cycles apart, so a slightly wrong setting
 * can't drift by a few seconds every cycle.</li>
 * <li>Hypixel's formula, for reference: 4 h / (1 + 0.025 · min(10, distinct crops) + 0.0025 · Crop Growth + greenhouse
 * upgrade (0.05 per level, 0.5 at level 9) + 0.001 · growth attribute).</li>
 * </ul>
 * Pure maths, no game classes, so it can be tested.
 */
public final class GrowthClock {
	/** At most this much lag is counted per check; bigger gaps are loading screens or being away. */
	public static final long MAX_LAG_STEP_MS = 5_000;
	/** A check longer than this apart means you weren't there: no lag counted. */
	public static final long AWAY_MS = 20_000;

	private GrowthClock() {
	}

	/** Lag between two checks: real time that passed minus the time the server ticked (50 ms a tick). */
	public static long lag(long realMs, long serverTicks) {
		if (realMs <= 0 || realMs > AWAY_MS || serverTicks < 0) return 0;
		long lag = realMs - serverTicks * 50;
		return Math.max(-MAX_LAG_STEP_MS, Math.min(MAX_LAG_STEP_MS, lag));
	}

	/**
	 * The cycle length measured from two readings of the next stage ({@code previous} and {@code next}, epoch ms) with
	 * {@code lagBetween} ms of lag counted in between; -1 if they're too close or don't fit the current length.
	 */
	public static long measuredCycle(long previous, long next, long lagBetween, long currentLength) {
		if (previous <= 0 || currentLength <= 0) return -1;
		long span = next - previous - lagBetween;
		long cycles = Math.round((double) span / currentLength);
		if (cycles < 1) return -1;
		long measured = span / cycles;
		return Math.abs(measured - currentLength) <= currentLength * 0.05 ? measured : -1;
	}

	/** Hypixel's stage length in ms for these upgrades (for reference and tests). */
	public static long formula(int distinctCrops, int cropGrowth, int greenhouseUpgrade, int growthAttribute) {
		double upgrade = greenhouseUpgrade >= 9 ? 0.5 : 0.05 * Math.max(0, greenhouseUpgrade);
		double d = 1 + 0.025 * Math.min(10, distinctCrops) + 0.0025 * cropGrowth + upgrade + 0.001 * growthAttribute;
		return Math.round(14_400_000 / d);
	}
}
