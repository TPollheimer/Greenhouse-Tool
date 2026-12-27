package at.tpollheimer.greenhousetool.plants;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.tracker.HarvestTracker;
import at.tpollheimer.greenhousetool.tracker.TrackerData;

/**
 * Every greenhouse you've been on: what grows there, its water and what's coming up, saved when you're on it and
 * counted forward while you're elsewhere. The coming-up list and the overview both read from here, so they always
 * agree; and it's the one place that sends a chat line for an event (the harvest and Jellybean alerts have their own,
 * so those kinds don't send a second one).
 */
public final class Greenhouses {
	/** One plant as last seen. */
	public static final class PlantSnap {
		public String crop;
		public int x, z, w = 1, h = 1, from, to, max;
		public boolean placed, mutation;
		/** Same key as the events ("x,73,z"), to find this plant's events. */
		public String key = "";
		/** Water then (or null), and what it loses per tick. */
		public Double water;
		/** Never watered as far as we know: worked out from its stage, at worst. */
		public boolean waterGuess;
		/** It drinks, but its water was never read. */
		public boolean waterUnread;
		public double loss;
		public int soggy;
		/** Next decay attempt (pushed back 24 h at a time while the minimum isn't met), or -1. */
		public long decayAt = -1;
		/** Mutations its kind on this plot still has to help spawn before they can decay (shared); known? */
		public int mutates;
		public boolean mutatesKnown, canDecay;
		/** Its decay timer was read, but not how many mutations it still has to help (before 1.22.0). */
		public boolean mutatesUnread;
		/** With mutations still to go: about when they're used up, and the decay attempt after that; -1 if they aren't going down. */
		public long usedUpAt = -1, decayExpected = -1;
		/** Once grown it stays to help grow others (else it's there to harvest); which ones it helps here. */
		public boolean ingredient;
		public List<String> grows = new ArrayList<>();
	}

	/** One greenhouse as last seen. */
	public static final class Snapshot {
		public int cornerX, cornerZ, number;
		/** 1: "needs water" events are for −100 % (since 1.21.1); 0: they were for 0 %. */
		public int waterRule;
		/** When it was last read with everything loaded (0: never). */
		public long analysedAt;
		public long savedAt;
		public List<PlantSnap> plants = new ArrayList<>();
		public List<PlantEvents.Event> events = new ArrayList<>();
		/** Chorus for the next growth tick: the chance one lands on a plant, growing chorus, free cells. */
		public double chorusChance;
		public int chorusYoung, chorusFree;
	}

	private static final Gson GSON = new Gson();
	private static Map<String, Snapshot> plots = new HashMap<>();
	private static boolean dirty;
	private static long lastSave;
	/** Events already announced -> when they were last due (kept a while, so one flickering due/not due isn't sent twice). */
	private static final Map<String, Long> notified = new HashMap<>();
	/** The growth tick we were waiting for (to chime once it's passed). */
	private static long chimeFor;

	private Greenhouses() {
	}

	/** The snapshot of a greenhouse, or null. */
	public static Snapshot get(int cornerX, int cornerZ) {
		return plots.get(keyOf(cornerX, cornerZ));
	}

	public static String keyOf(int cornerX, int cornerZ) {
		return cornerX + "," + cornerZ;
	}

	/** Hypixel's plot number for a greenhouse corner (corner = plot origin + 43). */
	public static int numberOf(int cornerX, int cornerZ) {
		int col = Math.floorDiv(cornerX - 43 + 240, 96), row = Math.floorDiv(cornerZ - 43 + 240, 96);
		return PlantEvents.plotNumber(col, row);
	}

	/** Called with the plot you're on, each time its labels are worked out. */
	static void update(int cornerX, int cornerZ, List<StageMatcher.Found> found, long now) {
		if (found.isEmpty()) return; // not loaded yet: keep what we had
		Snapshot s = new Snapshot();
		s.cornerX = cornerX;
		s.cornerZ = cornerZ;
		s.number = numberOf(cornerX, cornerZ);
		s.savedAt = now;
		s.waterRule = 1;
		String plot = "Plot " + s.number;
		long nextTick = HarvestTracker.nextStageAt(now);
		long cycle = ModConfig.get().cycleMillis();
		for (StageMatcher.Found f : found) {
			PlantSnap p = new PlantSnap();
			p.crop = f.crop().name();
			p.x = f.x();
			p.z = f.z();
			p.w = f.crop().w();
			p.h = f.crop().h();
			p.from = PlantTimers.stageNow(f);
			p.to = Math.max(p.from, f.to());
			p.max = f.crop().maxStage();
			p.placed = f.placed();
			p.mutation = f.crop().mutation();
			String key = PlantTimers.key(f);
			p.key = key;
			Usage.Use use = PlantUses.of(key);
			p.ingredient = use.ingredient();
			p.grows = new ArrayList<>(use.grows());
			PlotInfo.Water w = PlotInfo.water(key);
			if (w != null) {
				p.water = w.level();
				p.waterGuess = w.guess();
				p.loss = w.loss();
				p.soggy = w.soggy();
			}
			p.waterUnread = PlotInfo.waterUnread(f);
			s.plants.add(p);
			// One count and one timer for all of this kind on the plot (only grown or placed ones decay)
			PlotInfo.KindDecay kd = PlotInfo.kindDecay(cornerX, cornerZ, f.crop().name());
			p.mutatesKnown = kd != null && kd.known;
			p.mutates = p.mutatesKnown ? kd.mutates : 0;
			p.mutatesUnread = kd != null && !kd.known && kd.rule < 1 && f.crop().decayMs() >= 0;
			p.canDecay = p.mutatesKnown ? p.mutates <= 0 : !p.mutatesUnread;
			boolean grownOrPlaced = p.placed || p.from >= p.max;
			long rawDecay = f.crop().decayMs() < 0 || kd == null || !grownOrPlaced ? -1 : kd.decayAt;
			// Timer ran out before the minimum was met: it was pushed back by a day (each time)
			p.decayAt = MutationCredit.extended(rawDecay, now, MutationCredit.pushBack(p.crop));
			// With mutations still to go that attempt fails: work out when they're used up at the pace new ones spawn here
			if (p.mutatesKnown && !p.canDecay && p.decayAt > 0) {
				p.usedUpAt = DecayForecast.usedUpAt(p.mutates, p.crop, PlantUses.spots(), kd.used, kd.since, now, nextTick, cycle);
				p.decayExpected = DecayForecast.decayAt(p.decayAt, p.usedUpAt, now, p.crop);
			}
			long decayAt = decayTime(p);
			s.events.addAll(PlantEvents.of(f.crop(), p.from, p.placed, now, nextTick, cycle, PlotInfo.hunger(key, now), decayAt, willDecay(p),
					w == null ? -1 : w.dryAt(), plot, key));
		}
		// (Jellybean 108, harvest and chorus risk aren't listed: the tracker HUD shows those, and /ght plots.)
		s.chorusChance = PlotInfo.chorusChance();
		s.chorusYoung = PlotInfo.chorusYoung();
		s.chorusFree = PlotInfo.chorusFree();
		Snapshot old = plots.put(keyOf(cornerX, cornerZ), s);
		s.analysedAt = PlantTimers.settled() ? now : old == null ? 0 : old.analysedAt;
		if (old == null || !sameShape(old, s)) dirty = true;
		// Kept on disk once per growth stage: that's all "has anything changed" needs
		else if (s.analysedAt != old.analysedAt && canHaveChanged(old, s.analysedAt, TrackerData.get().stageAnchor, cycle)) dirty = true;
		if (now - lastSave > 60_000 && dirty) save();
	}

	/** Whether the plot can look different from when you were last there (as far as we know). */
	static boolean canHaveChanged(int cornerX, int cornerZ, long now) {
		return canHaveChanged(plots.get(keyOf(cornerX, cornerZ)), now, TrackerData.get().stageAnchor, ModConfig.get().cycleMillis());
	}

	/** While you're away plants only change at a growth stage, or when a decay attempt is due. */
	static boolean canHaveChanged(Snapshot s, long now, long anchor, long cycle) {
		if (s == null || s.analysedAt <= 0 || anchor <= 0) return true;
		if (PlantStages.ticksBetween(s.analysedAt, now, anchor, cycle) > 0) return true;
		for (PlantSnap p : s.plants) if (decayTime(p) > s.analysedAt && decayTime(p) <= now) return true;
		return false;
	}

	private static boolean sameShape(Snapshot a, Snapshot b) {
		if (a.plants.size() != b.plants.size()) return false;
		for (int i = 0; i < a.plants.size(); i++) {
			PlantSnap p = a.plants.get(i), q = b.plants.get(i);
			if (!p.crop.equals(q.crop) || p.from != q.from || p.ingredient != q.ingredient || p.placed != q.placed || !java.util.Objects.equals(p.water, q.water)
					|| p.mutates != q.mutates || p.mutatesKnown != q.mutatesKnown || p.mutatesUnread != q.mutatesUnread) return false;
		}
		return true;
	}

	/** For the screenshot test: a made-up plot. */
	public static void putForTest(Snapshot s) {
		plots.put(keyOf(s.cornerX, s.cornerZ), s);
	}

	public static List<Snapshot> all() {
		List<Snapshot> out = new ArrayList<>(plots.values());
		out.sort(Comparator.comparingInt(s -> s.number));
		return out;
	}

	/** Stage of a saved plant now: the growth ticks since then added on (up to its last stage; placed stay). */
	public static int stageNow(Snapshot s, PlantSnap p, long now) {
		if (p.placed) return p.max;
		if (PlantEvents.growsOnlyWhenTended(p.crop)) return p.from; // Noctilume doesn't grow while you're away
		long ticks = PlantStages.ticksBetween(s.savedAt, now, TrackerData.get().stageAnchor, ModConfig.get().cycleMillis());
		return (int) Math.min(p.max, p.from + ticks);
	}

	/** A stage you can harvest at: the last one (Glasscorn from 7, before it starts over); never Dead Plants, Fire … */
	public static boolean harvestable(String crop, int stage, int max) {
		if (Usage.notHarvested(crop)) return false;
		return stage >= ("Glasscorn".equals(crop) ? Math.min(max, PlantEvents.GLASSCORN_HARVEST_STAGE) : max);
	}

	/** Grown, and there to be harvested (not one that stays to grow others). */
	public static boolean ready(Snapshot s, PlantSnap p, long now) {
		return !p.placed && !p.ingredient && harvestable(p.crop, stageNow(s, p, now), p.max);
	}

	/** Everything ready to harvest on these plots, by kind, most first. */
	static Map<String, Integer> readyByKind(List<Snapshot> plots, long now) {
		Map<String, Integer> n = new java.util.TreeMap<>();
		for (Snapshot s : plots) for (PlantSnap p : s.plants) if (ready(s, p, now)) n.merge(p.crop, 1, Integer::sum);
		Map<String, Integer> out = new java.util.LinkedHashMap<>();
		n.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).forEach(e -> out.put(e.getKey(), e.getValue()));
		return out;
	}

	private static final int TOTAL_KINDS = 5;

	/** "Total ready to harvest: 24 (10× Chorus Fruit, 8× Duskbloom, 6× Cactus)", at most 5 kinds by name; null if nothing is. */
	static String readyTotal(List<Snapshot> plots, long now) {
		Map<String, Integer> kinds = readyByKind(plots, now);
		if (kinds.isEmpty()) return null;
		StringBuilder b = new StringBuilder();
		int total = 0, named = 0, others = 0;
		for (var e : kinds.entrySet()) {
			total += e.getValue();
			if (named++ < TOTAL_KINDS) b.append(b.isEmpty() ? "" : ", ").append(e.getValue()).append("× ").append(e.getKey());
			else others += e.getValue();
		}
		return "Total ready to harvest: " + total + " (" + b + (others > 0 ? ", " + others + " more" : "") + ")";
	}

	/** When it may decay: the next attempt, or with mutations still to go the one after they're used up; -1 if not in sight. */
	public static long decayTime(PlantSnap p) {
		return p.canDecay ? p.decayAt : p.decayExpected;
	}

	/** No mutations left to help: the next attempt works, so it decays then for sure (unless you take it first). */
	public static boolean willDecay(PlantSnap p) {
		return p.mutatesKnown && p.mutates <= 0 && p.decayAt > 0;
	}

	/** Fully grown and may decay within a day (its kind has no mutations left to help by then). */
	public static boolean decaysSoon(PlantSnap p, long now) {
		return decayTime(p) > 0 && decayTime(p) - now <= 24 * 3_600_000L;
	}

	/** Enough water to grow fully. */
	public static boolean enoughWater(Snapshot s, PlantSnap p, long now) {
		if (p.water == null) return false;
		return WaterModel.ticksUntilStopped(waterNow(s, p, now), p.loss, p.soggy, p.max - stageNow(s, p, now)) < 0;
	}

	/** It has stopped for lack of water, or will within 6 hours (and before it's fully grown). */
	public static boolean needsWaterSoon(Snapshot s, PlantSnap p, long now) {
		if (p.water == null) return false;
		int stops = WaterModel.ticksUntilStopped(waterNow(s, p, now), p.loss, p.soggy, p.max - stageNow(s, p, now));
		if (stops <= 0) return stops == 0;
		long next = HarvestTracker.nextStageAt(now);
		return next > 0 && PlantEvents.tickAt(next, ModConfig.get().cycleMillis(), stops) - now <= LoginSummary.WATER_SOON;
	}

	/** Plots saved before 1.21.1: move their "needs water" from the tick below 0 % to the one that stops the plant. */
	static void toWaterRule1(Snapshot s, long cycle) {
		if (s.waterRule >= 1) return;
		s.waterRule = 1;
		Map<String, PlantSnap> byKey = new HashMap<>();
		for (PlantSnap p : s.plants) byKey.put(p.key, p);
		List<PlantEvents.Event> out = new ArrayList<>();
		for (PlantEvents.Event e : s.events) {
			PlantSnap p = byKey.get(e.key());
			if (e.kind() != PlantEvents.Kind.DRY || p == null || p.water == null) {
				out.add(e);
				continue;
			}
			int stops = WaterModel.ticksUntilStopped(p.water, p.loss, p.soggy, p.max - p.from);
			if (stops < 0) continue; // enough to grow fully
			int low = WaterModel.ticksUntilLow(p.water, p.loss, p.soggy);
			out.add(new PlantEvents.Event(e.at() + (long) (stops - low) * cycle, e.kind(), e.text(), e.plot(), e.key()));
		}
		s.events = out;
	}

	/** Water of a saved plant now, or null. */
	public static Double waterNow(Snapshot s, PlantSnap p, long now) {
		if (p.water == null) return null;
		if (PlantEvents.growsOnlyWhenTended(p.crop)) return p.water;
		long ticks = PlantStages.ticksBetween(s.savedAt, now, TrackerData.get().stageAnchor, ModConfig.get().cycleMillis());
		int drinking = (int) Math.max(0, Math.min(ticks, p.max - p.from));
		return WaterModel.after(p.water, drinking, p.loss, p.soggy);
	}

	/** What's coming up on every plot, soonest first: decay, fully grown, needs water (+ the extras if turned on). */
	public static List<PlantEvents.Event> upcoming(long now) {
		List<PlantEvents.Event> out = new ArrayList<>();
		boolean extras = ModConfig.get().comingUpExtras;
		for (Snapshot s : plots.values()) for (PlantEvents.Event e : s.events) if (extras || PlantEvents.essential(e.kind())) out.add(e);
		out = PlantEvents.grouped(out);
		out.sort(Comparator.comparingLong(PlantEvents.Event::at));
		return out;
	}

	/** The next watering trip over all greenhouses: {@code at} when to be there, {@code nextAt} the one after (-1: none). */
	public record WaterTrip(long at, int plants, String plots, long nextAt) {
	}

	/** Null if nothing will need water, or the growth timer isn't known. */
	public static WaterTrip waterTrip(long now) {
		long next = HarvestTracker.nextStageAt(now), cycle = ModConfig.get().cycleMillis();
		if (next <= 0) return null;
		List<WaterPlan.Drinker> drinkers = new ArrayList<>();
		for (Snapshot s : plots.values()) for (PlantSnap p : s.plants) {
			int left = p.max - stageNow(s, p, now);
			Double water = p.water == null || p.placed || left <= 0 || PlantEvents.growsOnlyWhenTended(p.crop) ? null : waterNow(s, p, now);
			if (water != null) drinkers.add(new WaterPlan.Drinker(s.number, water, p.loss, p.soggy, left));
		}
		WaterPlan.Plan plan = WaterPlan.of(drinkers);
		if (plan == null) return null;
		StringBuilder where = new StringBuilder(plan.plots().size() == 1 ? "Plot " : "Plots ");
		for (int i = 0; i < plan.plots().size(); i++) where.append(i == 0 ? "" : ", ").append(plan.plots().get(i));
		return new WaterTrip(plan.tick() == 0 ? now : next + (plan.tick() - 1) * cycle, plan.plants(), where.toString(),
				plan.next() < 0 ? -1 : next + (plan.next() - 1) * cycle);
	}

	/**
	 * Once a second: a chat line and a sound for each event that just came due. Once per event: it's remembered until
	 * the event is gone (plant harvested, watered, fed …), so it can tell you again next time. Old ones (over 10 minutes
	 * when you log in) are only listed, not announced.
	 */
	public static void tick(long now) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !ProfileData.ready()) return;
		// Chime on the growth tick (in the Garden)
		long next = HarvestTracker.nextStageAt(now);
		if (chimeFor > 0 && next > chimeFor && now - chimeFor < 30_000 && ModConfig.get().growthChime
				&& at.tpollheimer.greenhousetool.integration.SkyblockerBridge.isInGarden()) Platform.pling();
		chimeFor = next;
		Set<String> due = new HashSet<>();
		boolean alerts = ModConfig.get().comingUpAlerts, totalSaid = false;
		for (PlantEvents.Event e : upcoming(now)) {
			if (e.at() > now) break;
			if (!e.kind().notifies) continue;
			String id = idOf(e);
			due.add(id);
			if (notified.put(id, now) != null) continue;
			if (!alerts || now - e.at() > 10 * 60_000L) continue;
			var line = Component.literal("[Greenhouse Tool] ").withStyle(ChatFormatting.DARK_GREEN)
					.append(Component.literal(e.text().replace(PlantEvents.WILL_DECAY, " decays now")).withStyle(chatColour(e.kind())))
					.append(Component.literal(e.plot().isEmpty() ? "" : " (" + e.plot() + ")").withStyle(ChatFormatting.GRAY));
			// Something new is grown: how much there is to harvest now, all in all (once, in the same message)
			String total = totalSaid || (e.kind() != PlantEvents.Kind.GROWN && e.kind() != PlantEvents.Kind.GLASSCORN) ? null : readyTotal(all(), now);
			if (total != null) {
				totalSaid = true;
				line.append(Component.literal("\n " + total).withStyle(ChatFormatting.GREEN));
			}
			mc.player.sendSystemMessage(line);
			Platform.pling();
		}
		notified.entrySet().removeIf(en -> !due.contains(en.getKey()) && now - en.getValue() > 30 * 60_000L);
	}

	/** Fully grown green, water blue, decay red, everything else yellow. */
	static ChatFormatting chatColour(PlantEvents.Kind k) {
		return switch (k) {
			case GROWN -> ChatFormatting.GREEN;
			case DRY -> ChatFormatting.BLUE;
			case DECAY -> ChatFormatting.RED;
			default -> ChatFormatting.YELLOW;
		};
	}

	/** Same event across updates (its time can move a little as timers are corrected). */
	static String idOf(PlantEvents.Event e) {
		return e.kind() + "|" + e.plot() + "|" + e.key() + "|" + e.text().replace(PlantEvents.WILL_DECAY, PlantEvents.MAY_DECAY); // the same event, told once
	}

	// ---- Saving ------------------------------------------------------------------------------------------------------

	private static Path file() {
		Path dir = ProfileData.dir();
		return dir == null ? null : dir.resolve("greenhouses.json");
	}

	public static void load() {
		plots = new HashMap<>();
		notified.clear();
		Path f = file();
		if (f == null || !Files.exists(f)) return;
		try (Reader r = Files.newBufferedReader(f)) {
			Map<String, Snapshot> m = GSON.fromJson(r, new TypeToken<HashMap<String, Snapshot>>() {
			}.getType());
			if (m != null) plots = new HashMap<>(m);
			for (Snapshot s : plots.values()) toWaterRule1(s, ModConfig.get().cycleMillis());
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Couldn't read greenhouses.json: {}", e.toString());
		}
	}

	public static void save() {
		dirty = false;
		lastSave = System.currentTimeMillis();
		if (file() == null) return;
		try {
			at.tpollheimer.greenhousetool.util.SafeFiles.write(file(), GSON.toJson(plots));
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Couldn't save greenhouses.json: {}", e.toString());
		}
	}

	public static void saveIfDirty() {
		if (dirty) save();
	}
}
