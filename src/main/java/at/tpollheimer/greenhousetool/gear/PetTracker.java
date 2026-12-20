package at.tpollheimer.greenhousetool.gear;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;

/**
 * Which pet you have out. Skyblocker only learns it from Autopet messages and clicks in /pets, so a pet summoned any
 * other way left it on the old one. This reads, newest first:
 * <ol>
 * <li>the tab list's "Pet:" section (live, if you have that widget on),</li>
 * <li>your own summon / Autopet / despawn messages (remembered across restarts),</li>
 * <li>Skyblocker's memory.</li>
 * </ol>
 */
public final class PetTracker {
	private static final Pattern SUMMON = Pattern.compile("^You summoned your (?<name>.+?)(?: ✦)?!$");
	private static final Pattern AUTOPET = Pattern.compile("^Autopet equipped your \\[Lvl \\d+] (?<name>.+?)(?: ✦)?! VIEW RULE$");
	private static final Pattern DESPAWN = Pattern.compile("^You despawned your (?<name>.+?)(?: ✦)?!$");
	/** "[Lvl 100] Rose Dragon", "[Lvl 200] Golden Dragon ✦" */
	private static final Pattern TAB_PET = Pattern.compile("\\[Lvl \\d+] (?<name>[A-Za-z' ]+?)(?: ✦)?\\s*$");
	/** Saved value meaning "no pet out". */
	public static final String NONE = "-";

	private PetTracker() {
	}

	/** A chat message (formatting already stripped). */
	public static void onChat(String text) {
		if (text == null) return;
		String t = text.trim();
		Matcher m = SUMMON.matcher(t);
		if (!m.matches()) m = AUTOPET.matcher(t);
		if (m.matches()) {
			remember(m.group("name").trim());
			return;
		}
		if (DESPAWN.matcher(t).matches()) remember(NONE);
	}

	private static void remember(String pet) {
		ModConfig cfg = ModConfig.get();
		if (pet.equals(cfg.lastPet)) return;
		cfg.lastPet = pet;
		ModConfig.save();
	}

	/** The pet's name or type ("Rose Dragon" / "ROSE_DRAGON"), {@link #NONE} if none is out, null if unknown. */
	public static String current() {
		String tab = fromTab(SkyblockerBridge.tabWidgetLines("Pet"));
		if (tab != null) return tab;
		String saved = ModConfig.get().lastPet;
		if (saved != null && !saved.isEmpty()) return saved;
		return SkyblockerBridge.currentPetType();
	}

	/** True when {@link #current()} only has Skyblocker's memory to go on (which can be out of date). */
	public static boolean onlyGuessing() {
		String saved = ModConfig.get().lastPet;
		return fromTab(SkyblockerBridge.tabWidgetLines("Pet")) == null && (saved == null || saved.isEmpty());
	}

	/** The pet from the tab list's "Pet:" lines, or null. */
	public static String fromTab(java.util.List<String> lines) {
		if (lines == null) return null;
		for (String line : lines) {
			if (line == null) continue;
			Matcher m = TAB_PET.matcher(line.trim());
			if (m.find()) return m.group("name").trim();
			if (line.contains("No pet selected")) return NONE;
		}
		return null;
	}
}
