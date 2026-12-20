package at.tpollheimer.greenhousetool.tracker;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import at.tpollheimer.greenhousetool.data.GameData;

/** Reads the hover text of Hypixel's "[Sacks] +1,234 items" messages: lines like "+64 Wheat (Agronomy Sack)". */
public final class SackParser {
	private static final Pattern CHANGE = Pattern.compile("([+-])([\\d,]+) (.+?) \\((.+?)\\)");
	private static final Pattern FORMATTING = Pattern.compile("§.");

	private SackParser() {
	}

	/** Items added (by SkyShards item id); removals are ignored. */
	public static Map<String, Double> added(String hoverText) {
		Map<String, Double> out = new LinkedHashMap<>();
		Matcher m = CHANGE.matcher(FORMATTING.matcher(hoverText).replaceAll(""));
		while (m.find()) {
			if (!"+".equals(m.group(1))) continue;
			try {
				double count = Double.parseDouble(m.group(2).replace(",", ""));
				out.merge(GameData.idFromDisplayName(m.group(3)), count, Double::sum);
			} catch (NumberFormatException ignored) {
				// not a number
			}
		}
		return out;
	}
}
