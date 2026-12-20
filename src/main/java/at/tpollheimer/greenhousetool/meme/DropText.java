package at.tpollheimer.greenhousetool.meme;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads drop messages: is this one of your own dye drops? Pure text logic, so it can be tested. */
public final class DropText {
	private static final Pattern DYE = Pattern.compile("((?:[A-Z][A-Za-z']*\\s){1,3}Dye)\\b");
	/** Buying, selling, trading or claiming one isn't a drop. */
	private static final Pattern NOT_A_DROP = Pattern.compile(
			"(?i)\\b(bought|buy|purchas\\w*|sold|sell\\w*|claim\\w*|auction\\w*|bazaar|trade\\w*|gift\\w*|offer\\w*|listed|withdr\\w*|deposit\\w*|collected)\\b");

	private DropText() {
	}

	/**
	 * The dye's name if {@code text} says that you got one ("RARE DROP! Wild Strawberry Dye", "WOW! You found a Mango
	 * Dye!", or the same with your name), else null. Other players' drops and chat about dyes give null.
	 */
	public static String dyeDrop(String text, String playerName) {
		if (text == null || text.contains("[Greenhouse Tool]")) return null;
		Matcher m = DYE.matcher(text);
		if (!m.find()) return null;
		String before = text.substring(0, m.start());
		boolean drop = before.contains("DROP");
		// Someone typing in chat ("[MVP+] Name: wild strawberry dye when?")
		if (before.contains(": ") && !drop) return null;
		if (NOT_A_DROP.matcher(text).find()) return null;
		return yours(before, drop, playerName) ? m.group(1).trim() : null;
	}

	/** The rare drops besides Glossy and dyes: what the message says, and how to tell the item. */
	public enum Rare {
		PHOENIX("Phoenix", null, true),
		ENDER_DRAGON("Ender Dragon", null, true),
		DAEDALUS_STICK("Daedalus Stick", "DAEDALUS_STICK", false);

		public final String name;
		final String itemId;
		final boolean pet;

		Rare(String name, String itemId, boolean pet) {
			this.name = name;
			this.itemId = itemId;
			this.pet = pet;
		}
	}

	/**
	 * Which of the rare drops {@code text} says you got ("PET DROP! Phoenix", "RARE DROP! Daedalus Stick", "You found
	 * an Ender Dragon"), else null. "Autopet equipped your Ender Dragon", other players' drops and chat give null.
	 */
	public static Rare rareDrop(String text, String playerName) {
		if (text == null || text.contains("[Greenhouse Tool]")) return null;
		for (Rare r : Rare.values()) {
			int at = text.indexOf(r.name);
			if (at < 0) continue;
			String before = text.substring(0, at);
			boolean drop = before.contains("DROP");
			if (before.contains(": ") && !drop) continue;
			if (NOT_A_DROP.matcher(text).find()) continue;
			// The dragon fight itself ("The Ender Dragon has been slain") isn't the pet
			if (r == Rare.ENDER_DRAGON && !drop && !before.matches("(?is).*\\b(found|dropped|obtained)\\b.*")) continue;
			if (yours(before, drop, playerName)) return r;
		}
		return null;
	}

	/** A drop message, or "You/your name found|dropped|obtained …" right before the item. */
	private static boolean yours(String before, boolean drop, String playerName) {
		if (drop) return true;
		String lower = before.toLowerCase(Locale.ROOT);
		boolean found = lower.matches("(?s).*\\b(found|dropped|obtained)\\b.*");
		if (!found) return false;
		return lower.matches("(?s).*\\byou\\b.*") || (playerName != null && !playerName.isEmpty() && before.contains(playerName));
	}

	/** Which rare drop an inventory item is: by SkyBlock id, or a pet by its name ("[Lvl 1] Phoenix"). */
	public static Rare rareItem(String itemId, String name) {
		String plain = name == null ? "" : name.replaceFirst("^\\[Lvl \\d+\\]\\s*", "").trim();
		for (Rare r : Rare.values()) {
			if (r.itemId != null && r.itemId.equals(itemId)) return r;
			if (r.pet && ("PET".equals(itemId) || (itemId == null || itemId.isEmpty()) && name != null && name.startsWith("[Lvl "))
					&& (plain.equals(r.name) || plain.endsWith(" " + r.name))) return r;
		}
		return null;
	}

	/** True for SkyBlock's special dyes (DYE_…); the item name only counts when there's no SkyBlock id at all. */
	public static boolean isDye(String itemId, String name) {
		if (itemId != null && !itemId.isEmpty()) return itemId.startsWith("DYE_");
		return name != null && name.endsWith(" Dye");
	}
}
