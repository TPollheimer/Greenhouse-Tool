package at.tpollheimer.greenhousetool.mouse;

import java.util.HashMap;
import java.util.Map;

/**
 * Keyboard keys as the mouse stores them (HID usages and modifier bits), from Minecraft's key names
 * ("key.keyboard.a"), which are the same on every version (26.2 uses GLFW key codes, 26.3 SDL scancodes).
 */
public final class HidKeys {
	private static final Map<String, Integer> USAGE = new HashMap<>();
	private static final Map<String, Integer> MODIFIER = new HashMap<>();
	private static final Map<Integer, String> LABEL = new HashMap<>();

	static {
		for (int i = 0; i < 26; i++) USAGE.put("key.keyboard." + (char) ('a' + i), 4 + i);
		for (int i = 1; i <= 9; i++) USAGE.put("key.keyboard." + i, 29 + i);
		USAGE.put("key.keyboard.0", 39);
		String[][] named = {{"enter", "40", "Enter"}, {"escape", "41", "Esc"}, {"backspace", "42", "Backspace"}, {"tab", "43", "Tab"},
				{"space", "44", "Space"}, {"minus", "45", "-"}, {"equal", "46", "="}, {"left.bracket", "47", "["}, {"right.bracket", "48", "]"},
				{"backslash", "49", "\\"}, {"semicolon", "51", ";"}, {"apostrophe", "52", "'"}, {"grave.accent", "53", "`"}, {"comma", "54", ","},
				{"period", "55", "."}, {"slash", "56", "/"}, {"caps.lock", "57", "Caps Lock"}, {"print.screen", "70", "Print"},
				{"scroll.lock", "71", "Scroll Lock"}, {"pause", "72", "Pause"}, {"insert", "73", "Insert"}, {"home", "74", "Home"},
				{"page.up", "75", "Page Up"}, {"delete", "76", "Delete"}, {"end", "77", "End"}, {"page.down", "78", "Page Down"},
				{"right", "79", "Right"}, {"left", "80", "Left"}, {"down", "81", "Down"}, {"up", "82", "Up"}, {"world.2", "100", "<"}};
		for (String[] n : named) {
			USAGE.put("key.keyboard." + n[0], Integer.parseInt(n[1]));
			LABEL.put(Integer.parseInt(n[1]), n[2]);
		}
		for (int i = 1; i <= 12; i++) USAGE.put("key.keyboard.f" + i, 57 + i);
		String[][] mods = {{"left.control", "1"}, {"left.shift", "2"}, {"left.alt", "4"}, {"left.win", "8"}, {"right.control", "16"},
				{"right.shift", "32"}, {"right.alt", "64"}, {"right.win", "128"}};
		for (String[] m : mods) MODIFIER.put("key.keyboard." + m[0], Integer.parseInt(m[1]));
	}

	private HidKeys() {
	}

	/** The HID usage of a Minecraft key name, or -1 if the mouse can't send that key. */
	public static int usage(String keyName) {
		return USAGE.getOrDefault(keyName, -1);
	}

	/** The HID modifier bit of a modifier key's name, or 0. */
	public static int modifier(String keyName) {
		return MODIFIER.getOrDefault(keyName, 0);
	}

	/** "A", "5", "F3", "Page Up"… */
	public static String keyLabel(int usage) {
		if (usage >= 4 && usage <= 29) return String.valueOf((char) ('A' + usage - 4));
		if (usage >= 30 && usage <= 38) return String.valueOf(usage - 29);
		if (usage == 39) return "0";
		if (usage >= 58 && usage <= 69) return "F" + (usage - 57);
		return LABEL.getOrDefault(usage, String.format("Key 0x%02x", usage));
	}

	/** "Ctrl + Shift + F5" (left and right modifiers read the same). */
	public static String label(int modifiers, int usage) {
		StringBuilder b = new StringBuilder();
		int[][] order = {{0x01, 0}, {0x10, 0}, {0x02, 1}, {0x20, 1}, {0x04, 2}, {0x40, 3}, {0x08, 4}, {0x80, 4}};
		String[] names = {"Ctrl", "Shift", "Alt", "AltGr", "Super"};
		boolean[] used = new boolean[names.length];
		for (int[] o : order) {
			if ((modifiers & o[0]) != 0 && !used[o[1]]) {
				used[o[1]] = true;
				b.append(names[o[1]]).append(" + ");
			}
		}
		return b.append(keyLabel(usage)).toString();
	}
}
