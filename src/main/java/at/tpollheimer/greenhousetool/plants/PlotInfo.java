package at.tpollheimer.greenhousetool.plants;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.google.gson.Gson;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;
import at.tpollheimer.greenhousetool.tracker.HarvestTracker;
import at.tpollheimer.greenhousetool.tracker.TrackerData;

/**
 * Water and chorus for the plot you're on. Water is known from a reading (Diagnostics Tool "Water: 45/100", the bars
 * Hypixel shows for a few seconds after watering, or 0 % for a plant that just appeared) and counted down tick by
 * tick with {@link WaterModel}. Chorus risk and break order come from {@link ChorusRisk}.
 */
public final class PlotInfo {
	/** A water reading: the level, when, and the plant's stage then (it only drinks until fully grown). */
	public static final class Reading {
		public String crop;
		public double level;
		public long at;
		public int stage;
		/** Not read: worked out for a plant that was never watered as far as we know (any real reading replaces it). */
		public boolean guess;

		Reading(String crop, double level, long at, int stage) {
			this.crop = crop;
			this.level = level;
			this.at = at;
			this.stage = stage;
		}
	}

	/** What a plant's water looks like now. {@code dryAt}/{@code grownAt}: epoch ms, -1 if not. */
	public record Water(double level, long dryAt, long grownAt, double loss, int soggy, boolean guess) {
		/** It has enough to grow fully without another drop. */
		public boolean enough() {
			return grownAt > 0 && dryAt <= 0;
		}
	}

	/** Other readings of a plant: when it may decay (Diagnostics), and Fleshtrap's food (its bar) and when read. */
	public static final class Extra {
		public String crop;
		public int hunger = -1;
		public long hungerAt;

		Extra(String crop) {
			this.crop = crop;
		}

		@SuppressWarnings("unused") // Gson: keeps the defaults above for fields missing in older files
		private Extra() {
			this("");
		}
	}

	private static Map<String, Extra> extras = new HashMap<>();

	private static final Gson GSON = new Gson();
	private static final Set<String> WATERING_CANS = Set.of("HYDRO_CAN_1000", "HYDRO_CAN_TURBO_2000", "HYDRO_CAN_ULTRA_3000", "AQUAMASTER_X", "AQUAMASTER_HYDROMAX");
	private static final long WATERING_WINDOW_MS = 5_000;
	/** Their hunger and charge bars look just like water bars (Greenhouse Companion skips them too). */
	private static final Set<String> OTHER_BARS = Set.of("Fleshtrap", "Thunderling");
	public static final String CHORUS = "Chorus Fruit";

	private static Map<String, Reading> readings = new HashMap<>();
	private static boolean dirty;
	private static long wateringUntil;
	/** Cells that had no plant at the last scan (a plant appearing there starts at 0 % water). */
	/** The empty cells of each greenhouse when it was last read with everything loaded, to notice what spawned since. */
	private static final class Empty {
		Set<String> cells = new HashSet<>();
		long at;
	}

	private static Map<String, Empty> emptyCells = new HashMap<>();
	private static int scanCornerX = Integer.MIN_VALUE, scanCornerZ;

	private static Map<String, Water> water = Map.of();
	private static volatile double chorusChance;
	/** Growing chorus on this plot and free cells they can jump to (chance stays 0 while free ≥ growing). */
	private static volatile int chorusYoung, chorusFree;
	private static volatile List<ChorusRisk.Step> breakOrder = List.of();
	private static volatile Set<String> breakOrderKeys = Set.of();

	private PlotInfo() {
	}

	// ---- Readings ----------------------------------------------------------------------------------------------------

	/**
	 * Whether a plant has water that matters: it needs water, wasn't placed (placed mutations have no water bar), isn't
	 * a Soggybud (it takes its water from the neighbours) and is still growing (a grown plant doesn't drink, and often
	 * looks just like a placed one). Only these get a water label, a highlight or a reading.
	 */
	public static boolean usesWater(StageMatcher.Found p) {
		return p.crop().needsWater() && !p.placed() && !p.crop().drainsNeighbours() && PlantTimers.stageNow(p) < p.crop().maxStage();
	}

	/** It drinks, but we've never seen how much water it has (and can: Fleshtrap and the like show another bar). */
	static boolean waterUnread(StageMatcher.Found p) {
		return usesWater(p) && !OTHER_BARS.contains(p.crop().name()) && water(PlantTimers.key(p)) == null;
	}

	static void reading(String key, String crop, double level, int stage) {
		readings.put(key, new Reading(crop, Math.max(WaterModel.HALT, Math.min(WaterModel.FULL, level)), System.currentTimeMillis(), stage));
		dirty = true;
	}

	/** "Water: 45/100" from the Diagnostics menu, or null. */
	static Double waterFromLore(String line) {
		String t = ChatFormatting.stripFormatting(line);
		if (t == null) return null;
		t = t.trim();
		if (!t.regionMatches(true, 0, "Water", 0, 5) || !t.contains(":")) return null;
		String v = t.substring(t.indexOf(':') + 1);
		int slash = v.indexOf('/');
		if (slash >= 0) v = v.substring(0, slash);
		try {
			return Double.parseDouble(v.trim().replace("%", ""));
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** You used an item: with a watering can, read the water bars for the next few seconds. */
	public static void onUse(ItemStack held) {
		if (held.isEmpty()) return;
		if (WATERING_CANS.contains(SkyblockerBridge.itemId(held))) wateringUntil = System.currentTimeMillis() + WATERING_WINDOW_MS;
	}

	/** While the watering window is open: the bars over watered plants (blue notches, red below zero). */
	static void readWaterBars(Minecraft mc, List<StageMatcher.Found> plants, int cornerX, int cornerZ) {
		if (mc.level == null) return;
		// Hypixel shows the bars while a can is held, and for a moment after one is used
		boolean holding = mc.player != null && WATERING_CANS.contains(SkyblockerBridge.itemId(mc.player.getMainHandItem()));
		if (!holding && System.currentTimeMillis() > wateringUntil) return;
		AABB area = new AABB(cornerX - 1, StageMatcher.SOIL_Y, cornerZ - 1, cornerX + 11, StageMatcher.SOIL_Y + 16, cornerZ + 11);
		for (ArmorStand stand : mc.level.getEntitiesOfClass(ArmorStand.class, area, a -> a.getCustomName() != null)) {
			Integer percent = barPercent(stand.getCustomName());
			if (percent == null) continue;
			int x = (int) Math.floor(stand.getX()) - cornerX, z = (int) Math.floor(stand.getZ()) - cornerZ;
			for (StageMatcher.Found p : plants) {
				if (x < p.x() || x >= p.x() + p.crop().w() || z < p.z() || z >= p.z() + p.crop().h()) continue;
				if (!usesWater(p) || OTHER_BARS.contains(p.crop().name())) break;
				reading(PlantTimers.key(p), p.crop().name(), percent, PlantTimers.stageNow(p));
				break;
			}
		}
	}

	/** A bar of notches (|): blue filled, red below zero, white/grey empty. Null if it isn't a water bar. */
	public static Integer barPercent(Component name) {
		int[] n = new int[4]; // filled, negative, empty, other
		name.visit((Style style, String text) -> {
			int notches = notches(text);
			if (notches > 0) {
				TextColor c = style.getColor();
				int v = c == null ? -1 : c.getValue();
				if (v == colour(ChatFormatting.BLUE)) n[0] += notches;
				else if (v == colour(ChatFormatting.RED)) n[1] += notches;
				else if (v == colour(ChatFormatting.WHITE) || v == colour(ChatFormatting.GRAY) || v == colour(ChatFormatting.DARK_GRAY)) n[2] += notches;
				else n[3] += notches;
			}
			return Optional.empty();
		}, Style.EMPTY);
		int total = n[0] + n[1] + n[2] + n[3];
		if (total == 0 || n[3] > 0) return null;
		if (n[1] > 0) return -(n[1] * 100 / total);
		return n[0] * 100 / total;
	}

	private static int colour(ChatFormatting f) {
		TextColor c = TextColor.fromLegacyFormat(f);
		return c == null ? -2 : c.getValue();
	}

	private static int notches(String text) {
		String run = text.trim();
		if (run.length() >= 3 && !Character.isLetterOrDigit(run.charAt(0)) && run.chars().allMatch(ch -> ch == run.charAt(0))) return run.length();
		int count = 0;
		for (int i = 0; i < text.length(); i++) if (text.charAt(i) == '|') count++;
		return count;
	}

	// ---- After each scan ---------------------------------------------------------------------------------------------

	/** New plants start at 0 % water; readings of plants that are gone or replaced are dropped. */
	// ---- What you touched (so a plot that's still loading isn't taken for planting or harvesting) --------------------

	private static final Map<String, Long> touched = new HashMap<>();
	/** Readings whose plant wasn't seen: since when, and in how many scans. */
	private static final Map<String, long[]> unseen = new HashMap<>();
	private static final long TOUCH_MS = 20_000;

	/** You hit or used this block (or a plant's armor stand there). */
	public static void touch(int x, int z) {
		long now = System.currentTimeMillis();
		touched.put(x + "," + z, now);
		if (touched.size() > 64) touched.values().removeIf(t -> now - t > TOUCH_MS);
	}

	/** Whether you touched the plant (or right next to it) in the last 20 s. */
	private static boolean touchedRecently(StageMatcher.Found p, int cornerX, int cornerZ) {
		return touchedRecently(cornerX + p.x(), cornerZ + p.z(), p.crop().w(), p.crop().h());
	}

	static boolean touchedRecently(int x0, int z0, int w, int h) {
		long now = System.currentTimeMillis();
		for (int x = x0 - 1; x <= x0 + w; x++) {
			for (int z = z0 - 1; z <= z0 + h; z++) {
				Long t = touched.get(x + "," + z);
				if (t != null && now - t < TOUCH_MS) return true;
			}
		}
		return false;
	}

	/**
	 * After a scan. A plant only counts as freshly planted (0 % water) if its cell was empty before AND you just
	 * clicked there; otherwise it was only not loaded yet (coming back from the hub, armor stands arrive late). A
	 * reading is only dropped when you touched that plant, or it's been missing (or another crop) in 3 scans over 45 s.
	 */
	static void onScan(List<StageMatcher.Found> plants, int cornerX, int cornerZ, boolean settled) {
		Set<String> occupied = new HashSet<>();
		Map<String, StageMatcher.Found> byKey = new HashMap<>();
		for (StageMatcher.Found p : plants) {
			for (int dx = 0; dx < p.crop().w(); dx++) for (int dz = 0; dz < p.crop().h(); dz++) occupied.add((p.x() + dx) + "," + (p.z() + dz));
			byKey.put(PlantTimers.key(p), p);
		}
		boolean samePlot = scanCornerX == cornerX && scanCornerZ == cornerZ;
		Empty before = emptyCells.get(Greenhouses.keyOf(cornerX, cornerZ));
		Set<String> emptyBefore = before == null ? null : before.cells;
		if (samePlot && emptyBefore != null) {
			for (StageMatcher.Found p : plants) {
				if (!emptyBefore.contains(p.x() + "," + p.z()) || !usesWater(p)) continue;
				if (!touchedRecently(p, cornerX, cornerZ)) continue; // just loaded late, not planted
				reading(PlantTimers.key(p), p.crop().name(), 0, PlantTimers.stageNow(p));
			}
		}
		// New mutations that spawned by themselves: credit the neighbours their recipe used. Only from a plot that
		// has settled (fully loaded), so a plant that only loaded late isn't taken for a spawn; and only young ones.
		// Also after you were on another plot or offline: what was empty at the last visit is kept per plot.
		if (emptyBefore != null && settled) {
			long now = System.currentTimeMillis();
			long ticks = PlantStages.ticksBetween(before.at, now, TrackerData.get().stageAnchor, ModConfig.get().cycleMillis());
			Set<String> spawns = new HashSet<>();
			List<StageMatcher.Found> spawned = new ArrayList<>();
			for (StageMatcher.Found p : plants) {
				if (!p.crop().mutation() || p.placed() || touchedRecently(p, cornerX, cornerZ)) continue;
				boolean wasEmpty = true;
				for (int dx = 0; dx < p.crop().w() && wasEmpty; dx++) for (int dz = 0; dz < p.crop().h(); dz++) wasEmpty &= emptyBefore.contains((p.x() + dx) + "," + (p.z() + dz));
				if (!wasEmpty || PlantTimers.stageNow(p) > Math.max(1, ticks + 1)) continue;
				spawns.add(PlantTimers.key(p));
				spawned.add(p);
			}
			for (StageMatcher.Found p : spawned) credit(p, plants, cornerX, cornerZ, spawns);
		}
		if (settled || !samePlot) {
			Set<String> empty = new HashSet<>();
			for (int x = 0; x < 10; x++) for (int z = 0; z < 10; z++) if (!occupied.contains(x + "," + z)) empty.add(x + "," + z);
			// While the plot is still loading, keep what we knew: plants missing then were only not loaded yet
			if (settled) {
				dropGoneKinds(plants, cornerX, cornerZ);
				if (!plants.isEmpty()) { // an empty scan is more likely "not loaded yet" than "all harvested"
					Empty e = new Empty();
					e.cells = empty;
					e.at = System.currentTimeMillis();
					emptyCells.put(Greenhouses.keyOf(cornerX, cornerZ), e);
					if (!empty.equals(emptyBefore)) dirty = true;
				}
				scanCornerX = cornerX;
				scanCornerZ = cornerZ;
			}
		}
		if (!plants.isEmpty()) {
			// Every key we keep something for on this plot, checked once per scan
			Map<String, String> cropOf = new HashMap<>();
			for (var e : extras.entrySet()) cropOf.put(e.getKey(), e.getValue().crop);
			for (var e : readings.entrySet()) cropOf.put(e.getKey(), e.getValue().crop);
			for (var e : cropOf.entrySet()) {
				String[] xyz = e.getKey().split(",");
				int x = Integer.parseInt(xyz[0]), z = Integer.parseInt(xyz[2]);
				if (x < cornerX || x >= cornerX + 10 || z < cornerZ || z >= cornerZ + 10) continue;
				StageMatcher.Found p = byKey.get(e.getKey());
				if (p != null && p.crop().name().equals(e.getValue())) {
					unseen.remove(e.getKey());
					continue;
				}
				if (!gone(e.getKey(), x, z)) continue;
				if (readings.remove(e.getKey()) != null) dirty = true;
				if (extras.remove(e.getKey()) != null) dirty = true;
			}
		}
		if (dirty) save();
	}

	/** A reading's plant is really gone: you touched it, or it's been missing in 3 scans over at least 45 s. */
	private static boolean gone(String key, int x, int z) {
		if (touchedRecently(x, z, 1, 1)) {
			unseen.remove(key);
			return true;
		}
		long now = System.currentTimeMillis();
		long[] u = unseen.computeIfAbsent(key, k -> new long[] {now, 0});
		u[1]++;
		if (u[1] >= 3 && now - u[0] >= 45_000) {
			unseen.remove(key);
			return true;
		}
		return false;
	}

	// ---- Working out water and chorus --------------------------------------------------------------------------------

	/** Recomputes water and chorus for the plants found (called when labels are rebuilt). */
	static void update(List<StageMatcher.Found> plants, long now) {
		long cycle = ModConfig.get().cycleMillis();
		long anchor = TrackerData.get().stageAnchor;
		long nextTick = HarvestTracker.nextStageAt(now);

		// Water: first who has stopped (gives no effects), then the effects, then each plant's level
		List<WaterModel.Cell> cells = new ArrayList<>();
		Map<String, Double> levels = new HashMap<>();
		for (StageMatcher.Found p : plants) {
			String key = PlantTimers.key(p);
			Reading r = readings.get(key);
			Double level = null;
			if (r != null && r.crop.equals(p.crop().name())) {
				int ticks = (int) Math.min(10_000, PlantStages.ticksBetween(r.at, now, anchor, cycle));
				int drinking = Math.max(0, Math.min(ticks, p.crop().maxStage() - r.stage));
				level = WaterModel.after(r.level, drinking, WaterModel.LOSS_PER_TICK, 0); // rough, for "halted" only
			}
			levels.put(key, level);
			boolean growing = !p.placed() && PlantTimers.stageNow(p) < p.crop().maxStage();
			cells.add(new WaterModel.Cell(p.x(), p.z(), p.crop(), level != null && !r.guess && level <= WaterModel.HALT,
					p.crop().drainsNeighbours() && growing));
		}
		WaterModel.Effect[] effects = WaterModel.waterEffects(cells);
		int[] soggy = WaterModel.soggybudsBeside(cells);
		Map<String, Water> out = new HashMap<>();
		for (int i = 0; i < plants.size(); i++) {
			StageMatcher.Found p = plants.get(i);
			String key = PlantTimers.key(p);
			Reading r = readings.get(key);
			if (r != null && !r.crop.equals(p.crop().name()) || !usesWater(p)) continue;
			if (r == null || r.guess) r = guessed(key, p, r, effects[i].loss(), now);
			if (r == null) continue;
			int stage = PlantTimers.stageNow(p);
			int max = p.crop().maxStage();
			double loss = effects[i].loss();
			int ticks = (int) Math.min(10_000, PlantStages.ticksBetween(r.at, now, anchor, cycle));
			int drinking = Math.max(0, Math.min(ticks, max - r.stage));
			double level = WaterModel.after(r.level, drinking, loss, soggy[i]);
			// "Needs water": the tick that reaches −100 and stops it, if that comes before it's fully grown
			long dryAt = -1, grownAt = -1;
			if (stage < max && nextTick > 0) {
				int stops = WaterModel.ticksUntilStopped(level, loss, soggy[i], max - stage);
				if (stops == 0) dryAt = now;
				else if (stops > 0) dryAt = nextTick + (long) (stops - 1) * cycle;
				else grownAt = nextTick + (long) (max - stage - 1) * cycle;
			}
			out.put(key, new Water(level, dryAt, grownAt, loss, soggy[i], r.guess));
		}
		water = out;

		// Chorus: tiles for the next tick
		ChorusRisk.Tile[][] tiles = new ChorusRisk.Tile[10][10];
		int[][] stages = new int[10][10];
		for (ChorusRisk.Tile[] col : tiles) java.util.Arrays.fill(col, ChorusRisk.Tile.EMPTY);
		Map<String, String> keyAt = new HashMap<>();
		boolean anyYoung = false;
		for (StageMatcher.Found p : plants) {
			boolean chorus = CHORUS.equals(p.crop().name());
			int stage = PlantTimers.stageNow(p);
			ChorusRisk.Tile kind;
			if (chorus && !p.placed() && stage < p.crop().maxStage()) {
				kind = ChorusRisk.Tile.YOUNG;
				anyYoung = true;
			} else if (chorus) kind = ChorusRisk.Tile.RIPE;
			else if (p.crop().name().equals("Dead Plant")) kind = ChorusRisk.Tile.DEAD;
			else kind = ChorusRisk.Tile.PLANT;
			for (int dx = 0; dx < p.crop().w(); dx++) {
				for (int dz = 0; dz < p.crop().h(); dz++) {
					int x = p.x() + dx, z = p.z() + dz;
					if (x >= 10 || z >= 10) continue;
					tiles[x][z] = kind;
					stages[x][z] = stage;
				}
			}
			keyAt.put(p.x() + "," + p.z(), PlantTimers.key(p));
		}
		int young = 0, free = 0;
		for (ChorusRisk.Tile[] col : tiles) for (ChorusRisk.Tile t : col) {
			if (t == ChorusRisk.Tile.YOUNG) young++;
			else if (t == ChorusRisk.Tile.EMPTY) free++;
		}
		chorusYoung = young;
		chorusFree = free;
		if (!anyYoung) {
			chorusChance = 0;
			breakOrder = List.of();
			breakOrderKeys = Set.of();
			return;
		}
		chorusChance = ChorusRisk.nextTick(tiles);
		List<ChorusRisk.Step> order = ChorusRisk.breakOrder(tiles, stages, ModConfig.get().chorusTolerance / 100.0);
		Set<String> keys = new HashSet<>();
		for (ChorusRisk.Step s : order) keys.add(keyAt.getOrDefault(s.x() + "," + s.z(), ""));
		breakOrder = order;
		breakOrderKeys = keys;
	}

	/**
	 * A plant whose water was never read: new ones start at 0 %, so until it's watered its stage tells the worst case.
	 * Worked out once, then counted down like a reading. Dropped when it grew further than a dry plant can (so it was
	 * watered without us seeing it).
	 */
	private static Reading guessed(String key, StageMatcher.Found p, Reading r, double loss, long now) {
		if (PlantEvents.growsOnlyWhenTended(p.crop().name())) return null;
		int from = PlantTimers.stageNow(p);
		Double level = WaterModel.neverWatered(from, PlantTimers.stageAtMost(p), loss);
		if (level == null) {
			if (r != null) {
				readings.remove(key);
				dirty = true;
			}
			return null;
		}
		if (r != null) return r;
		if (!PlantTimers.settled()) return null; // still loading: it may look younger than it is
		r = new Reading(p.crop().name(), level, now, from);
		r.guess = true;
		readings.put(key, r);
		dirty = true;
		return r;
	}

	// ---- Decay and hunger ---------------------------------------------------------------------------------------------

	private static Extra extra(String key, String crop) {
		Extra e = extras.get(key);
		if (e == null || !crop.equals(e.crop)) {
			e = new Extra(crop);
			extras.put(key, e);
		}
		return e;
	}

	/**
	 * Decay is per mutation type on a plot: all of one kind share one "Mutates Remaining" (mutations they still have
	 * to help spawn) and one decay timer. Read from the Diagnostics Tool's "Decay Info", counted down by new spawns.
	 */
	public static final class KindDecay {
		public long decayAt = -1;
		public boolean known;
		public int mutates;
		public long readAt;
		/** 1: read since "Combined Mutates Remaining" is understood (1.22.0); before, a missing count means nothing. */
		public int rule;
		/** Plants of this kind at the last reading: with fewer now, a lower count isn't all from spawns. */
		public int plants;
		/** What took mutations off the count, and since when that's being watched. */
		public long since;
		public List<DecayForecast.Used> used = new ArrayList<>();

		void used(int n, long now) {
			if (used == null) used = new ArrayList<>();
			used.removeIf(u -> now - u.at > DecayForecast.KEEP_MS);
			used.add(new DecayForecast.Used(now, n));
		}
	}

	private static Map<String, KindDecay> kinds = new HashMap<>();

	private static String kindKey(int cornerX, int cornerZ, String crop) {
		return cornerX + "," + cornerZ + "|" + crop;
	}

	/** The shared decay of a kind on a plot, or null if never read. */
	public static KindDecay kindDecay(int cornerX, int cornerZ, String crop) {
		return kinds.get(kindKey(cornerX, cornerZ, crop));
	}

	/** "Combined Mutates Remaining: 34" and "Decay attempt in: 1d 22h 20m 41s" from the Diagnostics menu, for that kind on that plot. */
	static void decayReading(int cornerX, int cornerZ, StageTable.Crop crop, List<String> lore, int plants) {
		if (crop.decayMs() < 0) return; // never decays
		List<String> plain = new ArrayList<>();
		for (String raw : lore) plain.add(ChatFormatting.stripFormatting(raw));
		DecayInfo info = DecayInfo.parse(plain);
		if (info.attemptIn() < 0 && info.mutates() < 0) return;
		if (reading(kinds.computeIfAbsent(kindKey(cornerX, cornerZ, crop.name()), x -> new KindDecay()), info, plants, System.currentTimeMillis())) dirty = true;
	}

	/** Takes a reading over; false if it's what we knew (the menu is read every few ticks). */
	static boolean reading(KindDecay k, DecayInfo info, int plants, long now) {
		long at = info.attemptIn() >= 0 ? now + info.attemptIn() : k.decayAt;
		int mutates = info.mutates();
		if (Math.abs(at - k.decayAt) <= 60_000 && k.rule >= 1 && (mutates < 0 || (k.known && mutates == k.mutates))) return false;
		k.decayAt = at;
		k.rule = 1;
		if (mutates >= 0) {
			// Lower than we counted: spawns the mod didn't see
			if (k.known && mutates < k.mutates && plants >= k.plants && k.since > 0) k.used(k.mutates - mutates, now);
			if (k.since <= 0) k.since = now;
			k.mutates = mutates;
			k.known = true;
			k.plants = plants;
		}
		k.readAt = now;
		return true;
	}

	/** The decay-related readings of a plant, or null. */
	public static Extra extra(String key) {
		return extras.get(key);
	}

	/** A new mutation spawned: the neighbours its recipe used have helped once more (one mutation less to go). */
	static void credit(StageMatcher.Found spawned, List<StageMatcher.Found> plants, int cornerX, int cornerZ, java.util.Set<String> spawnsThisScan) {
		List<MutationCredit.Plant> others = new ArrayList<>();
		MutationCredit.Plant me = null;
		for (StageMatcher.Found p : plants) {
			String key = PlantTimers.key(p);
			if (p != spawned && spawnsThisScan.contains(key)) continue; // same tick: never a neighbour
			MutationCredit.Plant mp = new MutationCredit.Plant(key, p.x(), p.z(), Math.max(p.crop().w(), p.crop().h()), p.crop().name(), isHalted(key));
			if (p == spawned) me = mp;
			else others.add(mp);
		}
		if (me == null) return;
		Map<String, Integer> took = new HashMap<>();
		for (String key : MutationCredit.credited(me, MutationRecipes.of(spawned.crop().name()), others)) {
			StageMatcher.Found q = byKeyOf(plants, key);
			if (q == null) continue;
			// Each plant it used counts once against its kind's shared count
			took.merge(q.crop().name(), 1, Integer::sum);
		}
		took.forEach((crop, n) -> {
			KindDecay k = kinds.get(kindKey(cornerX, cornerZ, crop));
			if (k == null || !k.known) return;
			k.mutates = Math.max(0, k.mutates - n);
			if (k.since <= 0) k.since = System.currentTimeMillis();
			k.used(n, System.currentTimeMillis());
			dirty = true;
		});
	}

	private static StageMatcher.Found byKeyOf(List<StageMatcher.Found> plants, String key) {
		for (StageMatcher.Found p : plants) if (PlantTimers.key(p).equals(key)) return p;
		return null;
	}

	/** Water at -100 right now (from the last worked-out levels), so it can't help. */
	private static boolean isHalted(String key) {
		Water w = water(key);
		return w != null && !w.guess() && w.level() <= WaterModel.HALT; // a worst case isn't proof
	}

	/** Fleshtrap's food bar (not a water bar: no blue notches), read every second when not watering. */
	static void readHungerBars(Minecraft mc, List<StageMatcher.Found> plants, int cornerX, int cornerZ) {
		if (System.currentTimeMillis() <= wateringUntil || mc.level == null) return;
		for (StageMatcher.Found p : plants) {
			if (!p.crop().hunger() || p.placed()) continue;
			double x0 = cornerX + p.x(), z0 = cornerZ + p.z();
			AABB box = new AABB(x0 - 0.2, StageMatcher.SOIL_Y, z0 - 0.2, x0 + p.crop().w() + 0.2, StageMatcher.SOIL_Y + 6, z0 + p.crop().h() + 0.2);
			for (ArmorStand stand : mc.level.getEntitiesOfClass(ArmorStand.class, box, a -> a.getCustomName() != null)) {
				Integer food = foodBarPercent(stand.getCustomName());
				if (food == null) continue;
				Extra e = extra(PlantTimers.key(p), p.crop().name());
				if (e.hunger != food) dirty = true;
				e.hunger = food;
				e.hungerAt = System.currentTimeMillis();
				break;
			}
		}
	}

	/** A bar with no blue in it: how full it is (red / other coloured notches), or null. */
	static Integer foodBarPercent(Component name) {
		int[] n = new int[4];
		name.visit((Style style, String text) -> {
			int notches = notches(text);
			if (notches > 0) {
				TextColor c = style.getColor();
				int v = c == null ? -1 : c.getValue();
				if (v == colour(ChatFormatting.BLUE)) n[0] += notches;
				else if (v == colour(ChatFormatting.WHITE) || v == colour(ChatFormatting.GRAY) || v == colour(ChatFormatting.DARK_GRAY)) n[2] += notches;
				else n[3] += notches;
			}
			return Optional.empty();
		}, Style.EMPTY);
		int total = n[0] + n[2] + n[3];
		if (total == 0 || n[0] > 0 || n[3] == 0) return null;
		return n[3] * 100 / total;
	}

	/** Fleshtrap's food now (counted down 20 per tick since the reading), or -1 if unknown. */
	public static int hunger(String key, long now) {
		Extra e = extras.get(key);
		if (e == null || e.hunger < 0) return -1;
		long ticks = PlantStages.ticksBetween(e.hungerAt, now, TrackerData.get().stageAnchor, ModConfig.get().cycleMillis());
		return (int) Math.max(0, e.hunger - ticks * PlantEvents.FLESHTRAP_HUNGER_PER_TICK);
	}

	/** Forget kinds that aren't on this plot any more (from a fully loaded scan). */
	static void dropGoneKinds(List<StageMatcher.Found> plants, int cornerX, int cornerZ) {
		if (plants.isEmpty()) return;
		Set<String> here = new HashSet<>();
		for (StageMatcher.Found p : plants) here.add(kindKey(cornerX, cornerZ, p.crop().name()));
		String prefix = cornerX + "," + cornerZ + "|";
		if (kinds.keySet().removeIf(k -> k.startsWith(prefix) && !here.contains(k))) dirty = true;
	}

	public static Water water(String key) {
		return water.get(key);
	}

	public static int chorusYoung() {
		return chorusYoung;
	}

	public static int chorusFree() {
		return chorusFree;
	}

	public static double chorusChance() {
		return chorusChance;
	}

	public static List<ChorusRisk.Step> breakOrder() {
		return breakOrder;
	}

	/** Position (1-based) of the plant at {@code key} in the break order, or 0. */
	public static int orderOf(StageMatcher.Found p) {
		List<ChorusRisk.Step> order = breakOrder;
		for (int i = 0; i < order.size(); i++) if (order.get(i).x() == p.x() && order.get(i).z() == p.z()) return i + 1;
		return 0;
	}

	public static boolean inBreakOrder(String key) {
		return breakOrderKeys.contains(key);
	}

	// ---- Saving ------------------------------------------------------------------------------------------------------

	private static final class Saved {
		Map<String, Reading> readings;
		Map<String, Extra> extras;
		Map<String, KindDecay> kinds;
		Map<String, Empty> empty;
		Map<String, JellyProgress.Said> jelly;
		/** 2: readings made by the "freshly planted" guess before 1.10.2 are dropped (they were often wrong). */
		int version;
	}

	private static Path file() {
		Path dir = ProfileData.dir();
		return dir == null ? null : dir.resolve("water.json");
	}

	static void load() {
		readings = new HashMap<>();
		extras = new HashMap<>();
		kinds = new HashMap<>();
		unseen.clear();
		emptyCells = new HashMap<>();
		JellyAlert.load(null);
		Path f = file();
		if (f == null || !Files.exists(f)) return;
		try (Reader r = Files.newBufferedReader(f)) {
			Saved saved = GSON.fromJson(r, Saved.class);
			if (saved != null && saved.readings != null) readings = new HashMap<>(saved.readings);
			if (saved != null && saved.extras != null) extras = new HashMap<>(saved.extras);
			if (saved != null && saved.kinds != null) kinds = new HashMap<>(saved.kinds);
			if (saved != null && saved.empty != null) emptyCells = new HashMap<>(saved.empty);
			if (saved != null) JellyAlert.load(saved.jelly);
			if (saved == null || saved.version < 2) {
				// Before 1.10.2 a plot that loaded late got 0 % for plants that were only not loaded yet
				readings.values().removeIf(reading -> reading.level == 0);
				dirty = true;
			}
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Couldn't read water.json: {}", e.toString());
		}
	}

	static void save() {
		dirty = false;
		if (file() == null) return;
		try {
			Saved saved = new Saved();
			saved.readings = readings;
			saved.extras = extras;
			saved.kinds = kinds;
			saved.empty = emptyCells;
			saved.jelly = JellyAlert.said();
			saved.version = 2;
			at.tpollheimer.greenhousetool.util.SafeFiles.write(file(), GSON.toJson(saved));
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Couldn't save water.json: {}", e.toString());
		}
	}

	static void saveIfDirty() {
		if (dirty) save();
	}
}
