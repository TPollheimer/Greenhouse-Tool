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
		boolean yours = drop || before.toLowerCase(Locale.ROOT).matches(".*\\byou\\b.*")
				|| (playerName != null && !playerName.isEmpty() && before.contains(playerName));
		return yours ? m.group(1).trim() : null;
	}

	/** True for SkyBlock's special dyes (DYE_…); the item name only counts when there's no SkyBlock id at all. */
	public static boolean isDye(String itemId, String name) {
		if (itemId != null && !itemId.isEmpty()) return itemId.startsWith("DYE_");
		return name != null && name.endsWith(" Dye");
	}
}
