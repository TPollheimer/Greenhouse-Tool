package at.tpollheimer.greenhousetool.plants;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What's coming up for a plant: when it dries out, falls asleep, is fully charged, starves, can reset or decay. Pure
 * time maths, no game classes. Times are epoch ms; a time in the past means "now".
 */
public final class PlantEvents {
	public enum Kind {
		/** Harvest due (the tracker's own alert covers it). */
		HARVEST(false),
		/** Magic Jellybean at 108 (has its own alert). */
		JELLY(false),
		/** A growing mutation reaches its last stage. */
		GROWN(true),
		DRY(true), DECAY(true), GLASSCORN(true), ALOE(true), SLEEP(true), CHARGE(true), HUNGER(true), CHORUS(false);

		/** Whether the coming-up list sends its own chat line and sound when it's due (no double alerts). */
		public final boolean notifies;

		Kind(boolean notifies) {
			this.notifies = notifies;
		}
	}

	/** {@code key}: the plant (or "" for the plot); {@code plot}: which greenhouse, e.g. "Plot 3". */
	public record Event(long at, Kind kind, String text, String plot, String key) {
	}

	public static final int FLESHTRAP_HUNGER_PER_TICK = 20;
	public static final int GLASSCORN_HARVEST_STAGE = 7;
	/** It wraps back to stage 1 after 8 (the wiki: "Reduced Glasscorn Growth Stages from 9 to 8"). */
	public static final int GLASSCORN_LAST_STAGE = 8;
	/** Cheesebite gets a rat at these stages and stops until it's vacuumed (SkyShards' simulator notes). */
	static final List<Integer> CHEESEBITE_RAT = List.of(4, 7);

	private PlantEvents() {
	}

	/** Grows only while you're online and have set the time of day (SkyShards' notes): no timing it ahead. */
	public static boolean growsOnlyWhenTended(String crop) {
		return "Noctilume".equals(crop);
	}

	/** Time of the tick that is {@code n} ticks away (n ≥ 1), with the next one at {@code nextTick}. */
	public static long tickAt(long nextTick, long cycle, int n) {
		return nextTick + (long) Math.max(0, n - 1) * cycle;
	}

	/**
	 * Events of one plant. {@code stage}: its stage now (lowest it can be); {@code hunger}: food left now (Fleshtrap) or
	 * -1; {@code decayAt}/{@code dryAt}: epoch ms or -1.
	 */
	public static List<Event> of(StageTable.Crop crop, int stage, boolean placed, long now, long nextTick, long cycle, int hunger, long decayAt,
			long dryAt, String plot, String key) {
		return of(crop, stage, placed, now, nextTick, cycle, hunger, decayAt, false, dryAt, plot, key);
	}

	/** {@code sure}: it has no mutations left to help, so that decay attempt works: "will decay", not "may decay". */
	public static List<Event> of(StageTable.Crop crop, int stage, boolean placed, long now, long nextTick, long cycle, int hunger, long decayAt,
			boolean sure, long dryAt, String plot, String key) {
		List<Event> out = new ArrayList<>();
		String name = crop.name();
		int max = crop.maxStage();
		boolean growing = !placed && stage < max;
		// Some never decay (Magic Jellybean, Fleshtrap, Aloe …), whatever the Diagnostics Tool shows
		if (decayAt > 0 && crop.decayMs() >= 0) out.add(new Event(decayAt, Kind.DECAY, name + (sure ? WILL_DECAY : MAY_DECAY), plot, key));
		if (nextTick <= 0) return out; // no growth timer yet: nothing to count ticks with
		if (placed || stage >= max) return out; // fully grown counts as placed: only decay matters now
		if (growsOnlyWhenTended(name)) return out; // Noctilume: when it grows is up to you
		// Water only matters while it still grows (it halts at -100%, and only if that comes before it's grown)
		long grownAt = tickAt(nextTick, cycle, max - stage);
		if (dryAt > 0 && dryAt <= grownAt) out.add(new Event(dryAt, Kind.DRY, name + " needs water", plot, key));

		// Glasscorn starts over after its last stage: harvest from 7 on, before that
		if (crop.resets()) {
			if (stage < GLASSCORN_HARVEST_STAGE) out.add(new Event(tickAt(nextTick, cycle, GLASSCORN_HARVEST_STAGE - stage), Kind.GLASSCORN, name + " harvestable", plot, key));
			else out.add(new Event(tickAt(nextTick, cycle, Math.max(1, Math.min(max, GLASSCORN_LAST_STAGE) - stage + 1)), Kind.GLASSCORN, name + " resets", plot, key));
			return out;
		}
		if (!growing) return out;
		out.add(new Event(grownAt, Kind.GROWN, name + " fully grown", plot, key));
		// All-in Aloe can reset from its first reset stage on
		int reset = crop.firstResetStage();
		if (reset > 0) out.add(new Event(stage >= reset ? now : tickAt(nextTick, cycle, reset - stage), Kind.ALOE, name + " can reset", plot, key));
		// Snoozling / Jerryflower stop at their sleep stages
		// Plants that stop until you do something: Snoozling asleep, Jerryflower wants Move Jerry, Cheesebite's rat
		boolean jerry = name.equals("Jerryflower"), cheese = name.equals("Cheesebite");
		List<Integer> stops = cheese ? CHEESEBITE_RAT : crop.sleepStages();
		String now0 = jerry ? " needs 10 Move Jerry" : cheese ? " has a rat (vacuum it)" : " is asleep";
		String soon = jerry ? " needs Move Jerry" : cheese ? " gets a rat" : " falls asleep";
		for (int s : stops) {
			if (s == stage) {
				out.add(new Event(now, Kind.SLEEP, name + now0, plot, key));
				break;
			}
			if (s > stage) {
				out.add(new Event(tickAt(nextTick, cycle, s - stage), Kind.SLEEP, name + soon, plot, key));
				break;
			}
		}
		// Thunderling stops once fully charged
		int full = crop.fullChargeStage();
		if (full > 0 && full <= max) out.add(new Event(stage >= full ? now : tickAt(nextTick, cycle, full - stage), Kind.CHARGE, name + " fully charged", plot, key));
		// Fleshtrap stops when its food runs out
		if (crop.hunger() && hunger >= 0) {
			int ticks = (hunger + FLESHTRAP_HUNGER_PER_TICK - 1) / FLESHTRAP_HUNGER_PER_TICK;
			out.add(new Event(ticks <= 0 ? now : tickAt(nextTick, cycle, ticks), Kind.HUNGER, name + " needs meat", plot, key));
		}
		return out;
	}

	/** The three that matter most (decay, fully grown, needs water); the rest are optional extras. */
	public static boolean essential(Kind k) {
		return k == Kind.DECAY || k == Kind.GROWN || k == Kind.DRY;
	}

	/** For sure (no mutations left to help), or by the forecast. */
	static final String WILL_DECAY = " will decay", MAY_DECAY = " may decay";

	private static final String[] ACTIONS = {WILL_DECAY, MAY_DECAY, " fully grown", " needs water", " grown", " water", " decays", " harvestable", " resets", " can reset", " is asleep",
			" falls asleep", " needs 10 Move Jerry", " needs Move Jerry", " has a rat (vacuum it)", " gets a rat", " fully charged", " needs meat"};

	/**
	 * Same kind of thing at about the same time (within a minute) becomes one line, whatever the crop or plot:
	 * "4× Magic Jellybean needs water", "3× Lonelily, 1× Sunflower may decay" over "Plots 4, 12". One chat line, not
	 * four. Keys are joined so it's told again once one of them changes.
	 */
	public static List<Event> grouped(List<Event> events) {
		List<Event> sorted = new ArrayList<>(events);
		sorted.sort(java.util.Comparator.comparingLong(Event::at));
		List<Event> out = new ArrayList<>();
		boolean[] used = new boolean[sorted.size()];
		for (int i = 0; i < sorted.size(); i++) {
			if (used[i]) continue;
			Event e = sorted.get(i);
			String action = actionOf(e.text());
			java.util.Map<String, Integer> crops = new java.util.LinkedHashMap<>();
			java.util.Set<String> plots = new java.util.LinkedHashSet<>();
			crops.merge(e.text().substring(0, e.text().length() - action.length()), 1, Integer::sum);
			plots.add(e.plot());
			StringBuilder keys = new StringBuilder(e.key());
			int n = 1;
			for (int j = i + 1; j < sorted.size() && sorted.get(j).at() - e.at() <= 60_000L; j++) {
				Event o = sorted.get(j);
				if (used[j] || o.kind() != e.kind() || !actionOf(o.text()).equals(action)) continue;
				used[j] = true;
				n++;
				crops.merge(o.text().substring(0, o.text().length() - action.length()), 1, Integer::sum);
				plots.add(o.plot());
				keys.append(';').append(o.key());
			}
			if (n == 1) {
				out.add(e);
				continue;
			}
			StringBuilder text = new StringBuilder();
			for (var c : crops.entrySet()) {
				if (!text.isEmpty()) text.append(", ");
				text.append(c.getValue()).append("× ").append(c.getKey());
			}
			plots.remove("");
			String plot = plots.size() <= 1 ? String.join("", plots)
					: "Plots " + String.join(", ", plots.stream().map(p -> p.replace("Plot ", "")).toList());
			out.add(new Event(e.at(), e.kind(), text + action, plot, keys.toString()));
		}
		return out;
	}

	/** The text split in who and what: {"2× Chorus Fruit, 1× Lonelily", " may decay"}, so only the first is cut short. */
	public static String[] split(String text) {
		String a = actionOf(text);
		return new String[] {text.substring(0, text.length() - a.length()), a};
	}

	/** Shorter for the HUD list, where the colour says the rest: "2× Chorus Fruit grown", "… water"; decay stays as it is. */
	public static String brief(String text) {
		return text.replaceFirst(" fully grown$", " grown").replaceFirst(" needs water$", " water");
	}

	/** " needs water" etc. at the end of an event's text (or "" if none known: then only identical texts group). */
	private static String actionOf(String text) {
		for (String a : ACTIONS) if (text.endsWith(a) && text.length() > a.length()) return a;
		return "";
	}

	private static final Pattern PART = Pattern.compile("(\\d+)\\s*([dhms])");

	/** "1d 4h 3m", "45m 10s" → ms; -1 if there's no time in it. */
	public static long duration(String text) {
		if (text == null) return -1;
		Matcher m = PART.matcher(text.toLowerCase(java.util.Locale.ROOT));
		long ms = 0;
		boolean any = false;
		while (m.find()) {
			any = true;
			long n = Long.parseLong(m.group(1));
			ms += switch (m.group(2)) {
				case "d" -> n * 86_400_000L;
				case "h" -> n * 3_600_000L;
				case "m" -> n * 60_000L;
				default -> n * 1000L;
			};
		}
		return any ? ms : -1;
	}

	/** Hypixel's Garden plot number from where the plot is (5x5 grid around the barn), or 0 for the barn. */
	public static int plotNumber(int column, int row) {
		int[][] numbers = {{21, 13, 9, 14, 22}, {15, 5, 1, 6, 16}, {10, 2, 0, 3, 11}, {17, 7, 4, 8, 18}, {23, 19, 12, 20, 24}};
		if (row < 0 || row > 4 || column < 0 || column > 4) return 0;
		return numbers[row][column];
	}
}
