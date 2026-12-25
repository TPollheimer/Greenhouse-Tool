package at.tpollheimer.greenhousetool.plants;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Greenhouse water, per growth-stage tick:
 * <ul>
 * <li>a growing plant loses 20 per tick, 26 beside Water Drain (Immunity blocks it); Water Retain is ignored (see
 * {@link Effect#loss()});</li>
 * <li>a growing Soggybud beside it drains another 2.5 % per tick while it has water left;</li>
 * <li>at −100 % the plant stops growing; watering fills it to 100 %. Fully grown and placed plants don't drink.</li>
 * </ul>
 * Plain maths on a 10x10 grid, no game classes.
 */
public final class WaterModel {
	public static final double LOSS_PER_TICK = 20;
	public static final double HALT = -100;
	public static final double FULL = 100;
	public static final double SOGGYBUD_DRAIN = 2.5;

	/** A plant on the grid: its corner, size, crop and whether it has stopped (gives no effects then). */
	public record Cell(int x, int z, StageTable.Crop crop, boolean halted, boolean growingSoggybud) {
		boolean covers(int cx, int cz) {
			return cx >= x && cx < x + crop.w() && cz >= z && cz < z + crop.h();
		}

		boolean besideTile(int cx, int cz) {
			if (covers(cx, cz)) return false;
			for (int dx = 0; dx < crop.w(); dx++) {
				for (int dz = 0; dz < crop.h(); dz++) {
					if (Math.abs(x + dx - cx) + Math.abs(z + dz - cz) == 1) return true;
				}
			}
			return false;
		}

		boolean touches(Cell o) {
			return x <= o.x + o.crop.w() && o.x <= x + crop.w() && z <= o.z + o.crop.h() && o.z <= z + crop.h();
		}
	}

	private WaterModel() {
	}

	/** The water effects a plant holds: Retain 0 / 50 / 100 (%), and whether Water Drain counts (not with Immunity). */
	public record Effect(int retain, boolean drain) {
		public static final Effect NONE = new Effect(0, false);

		/**
		 * 20 a stage, 26 with Water Drain. Water Retain is ignored on purpose: measured in game with Crop Diagnostics
		 * (Greenhouse Companion, 27 Oct 2026) the loss stayed a flat 20 beside Retain, and the wiki lists a bug where
		 * water modifiers don't apply while the Garden is unloaded, which is most of the time. Better to warn a little
		 * early than too late.
		 */
		public double loss() {
			return LOSS_PER_TICK * (drain ? 1.3 : 1.0);
		}
	}

	/**
	 * The water effects on each plant: effects of the plants beside it (Effect Spread passes on what a plant receives,
	 * worked out east to west, north to south). One per cell, same order as {@code cells}.
	 */
	public static Effect[] waterEffects(List<Cell> cells) {
		List<Set<StageTable.Effect>> applied = new ArrayList<>();
		for (Cell c : cells) applied.add(new HashSet<>(c.crop().effects()));
		List<Integer> order = new ArrayList<>();
		for (int i = 0; i < cells.size(); i++) order.add(i);
		order.sort((a, b) -> cells.get(a).x() != cells.get(b).x() ? Integer.compare(cells.get(b).x(), cells.get(a).x()) : Integer.compare(cells.get(a).z(), cells.get(b).z()));
		for (int i : order) {
			Set<StageTable.Effect> received = new HashSet<>();
			for (int j = 0; j < cells.size(); j++) {
				if (j == i || cells.get(j).halted() || !orthogonal(cells.get(i), cells.get(j))) continue;
				received.addAll(applied.get(j));
			}
			if (received.stream().anyMatch(e -> e.name().equals("EffectSpread"))) {
				received.removeIf(e -> e.name().equals("EffectSpread"));
				Set<StageTable.Effect> mine = new HashSet<>(cells.get(i).crop().effects());
				mine.addAll(received);
				applied.set(i, mine);
			}
		}
		Effect[] out = new Effect[cells.size()];
		for (int i = 0; i < cells.size(); i++) {
			Cell c = cells.get(i);
			Set<StageTable.Effect> at = new HashSet<>();
			for (int j = 0; j < cells.size(); j++) {
				if (j == i || cells.get(j).halted()) continue;
				if (cells.get(j).besideTile(c.x(), c.z())) at.addAll(applied.get(j));
			}
			int retain = 0;
			boolean drain = false, immune = false;
			for (StageTable.Effect e : at) {
				if (e.kind().equals("Immunity")) immune = true;
				else if (e.kind().equals("Water") && e.percent() > 0) retain = Math.max(retain, e.percent()); // improved replaces plain
				else if (e.kind().equals("Water") && e.percent() < 0) drain = true;
			}
			out[i] = new Effect(retain, drain && !immune);
		}
		return out;
	}

	private static boolean orthogonal(Cell a, Cell b) {
		for (int dx = 0; dx < a.crop().w(); dx++) {
			for (int dz = 0; dz < a.crop().h(); dz++) {
				if (b.besideTile(a.x() + dx, a.z() + dz)) return true;
			}
		}
		return false;
	}

	/** How many growing Soggybuds touch each cell (they drain it). */
	public static int[] soggybudsBeside(List<Cell> cells) {
		int[] out = new int[cells.size()];
		for (int i = 0; i < cells.size(); i++) {
			for (int j = 0; j < cells.size(); j++) {
				if (i != j && cells.get(j).growingSoggybud() && cells.get(i).touches(cells.get(j))) out[i]++;
			}
		}
		return out;
	}

	/**
	 * Water after {@code ticks} ticks of drinking: own loss every tick, Soggybud drain only while there's water above
	 * 0. Never below −100.
	 */
	public static double after(double water, int ticks, double ownLoss, int soggybuds) {
		double drain = soggybuds * SOGGYBUD_DRAIN;
		double w = water;
		int left = ticks;
		if (drain > 0 && w > 0) {
			int fast = (int) Math.min(left, Math.ceil(w / (ownLoss + drain)));
			w -= fast * (ownLoss + drain);
			left -= fast;
		}
		w -= left * ownLoss;
		return Math.max(HALT, w);
	}

	/** Ticks until its water is below 0 (growth may skip stages from then on), 0 if it already is, -1 if never. */
	public static int ticksUntilLow(double water, double ownLoss, int soggybuds) {
		if (water < 0) return 0;
		if (ownLoss <= 0 && soggybuds == 0) return -1;
		int ticks = 0;
		double w = water;
		while (w >= 0 && ticks < 10_000) {
			w -= ownLoss + (w > 0 ? soggybuds * SOGGYBUD_DRAIN : 0);
			ticks++;
		}
		return ticks;
	}

	/** Ticks until the plant stops at −100 %, or -1 if it never does. */
	public static int ticksUntilHalt(double water, double ownLoss, int soggybuds) {
		if (water <= HALT) return 0;
		if (ownLoss <= 0 && (soggybuds == 0 || water <= 0)) return -1;
		int ticks = 0;
		double w = water;
		while (w > HALT && ticks < 10_000) {
			w -= ownLoss + (w > 0 ? soggybuds * SOGGYBUD_DRAIN : 0);
			ticks++;
		}
		return ticks;
	}

	/**
	 * Water of a plant that was never watered, at worst: it starts at 0 % at stage 1, and every stage it grew cost it
	 * one loss. {@code from}..{@code to}: the stages it can be at (the highest counts). Null if it's further than a dry
	 * plant can get: then it was watered some time.
	 */
	public static Double neverWatered(int from, int to, double ownLoss) {
		int most = ticksUntilHalt(0, ownLoss, 0) - 1; // stages it can grow from 0 % before it stops
		if (most < 0) return 0.0; // loses nothing
		if (from - 1 > most) return null;
		return 0 - ownLoss * Math.max(0, Math.min(to - 1, most));
	}

	/**
	 * Ticks until it stops growing for lack of water (that tick reaches −100 % and doesn't grow it), 0 if it has
	 * stopped; -1 if it's fully grown before that ({@code left}: stages to go), so it needs no more water.
	 */
	public static int ticksUntilStopped(double water, double ownLoss, int soggybuds, int left) {
		if (left <= 0) return -1;
		int halt = ticksUntilHalt(water, ownLoss, soggybuds);
		return halt < 0 || halt > left ? -1 : halt;
	}

	/** The words over a plant always have this colour (bright on any background); the soil shows the level. */
	public static final int TEXT_RGB = 0x7FD4FF;

	/** "Water 45% · needs water in 3h 2m"; {@code dryIn}: ms until it stops, below 0 if that's not known. */
	public static String text(double level, boolean guess, long dryIn) {
		String text = "Water " + (guess ? "~" : "") + Math.round(level) + "%";
		if (dryIn == 0) return text + " · needs water now";
		return dryIn < 0 ? text : text + " · needs water in " + at.tpollheimer.greenhousetool.util.Fmt.duration(dryIn);
	}

	/**
	 * Colour for a water level: −100 black, then red getting lighter up to yellow at 0, green above, and dark green
	 * at 100.
	 */
	public static int colour(double water) {
		if (water <= HALT) return 0x000000;
		if (water >= FULL) return 0x0B6B1E;
		if (water < 0) {
			double t = (water - HALT) / -HALT; // 0 just above −100 … 1 at 0
			return t < 0.5 ? mix(0x8B0000, 0xFF2020, t * 2) : mix(0xFF2020, 0xFFE030, (t - 0.5) * 2);
		}
		double t = water / FULL;
		return t < 0.7 ? mix(0xFFE030, 0x3BD64B, t / 0.7) : mix(0x3BD64B, 0x0B6B1E, (t - 0.7) / 0.3);
	}

	private static int mix(int a, int b, double t) {
		t = Math.max(0, Math.min(1, t));
		int r = (int) Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
		int g = (int) Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
		int bl = (int) Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
		return r << 16 | g << 8 | bl;
	}
}
