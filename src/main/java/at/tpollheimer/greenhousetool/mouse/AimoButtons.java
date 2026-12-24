package at.tpollheimer.greenhousetool.mouse;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Report 7 of the ROCCAT Kone Aimo (Remastered / 16K): 24 button slots of {action u8, modifiers u8, key u8} (12 normal,
 * 12 Easy-Shift), 75 bytes, no checksum. Layout from phiph-s/roccat-kone-aimo-linux (GPL-3.0).
 * <p>
 * Only single actions: a click, scrolling, DPI or profile switching, media keys, or one keyboard shortcut. No macros
 * (one press doing several things), so nothing here can automate gameplay.
 */
public final class AimoButtons {
	public static final int LENGTH = 75;
	public static final int SLOTS = 12;
	public static final int SHORTCUT = 0x05;
	public static final int EASY_SHIFT = 65;
	public static final int LEFT_CLICK = 1;
	/** Action code -> name, in menu order. */
	public static final Map<Integer, String> ACTIONS = new LinkedHashMap<>();
	public static final String[] SLOT_NAMES = {"Left button", "Right button", "Wheel click", "Wheel tilt left", "Wheel tilt right", "Wheel up",
			"Wheel down", "Side button forward", "Side button back", "Easy-Shift button", "Top button up", "Top button down"};
	/** Wheel slots: never "Disabled", or the scroll wheel stops working. */
	public static final int[] WHEEL_SLOTS = {3, 4, 5, 6};

	static {
		Object[][] list = {{0, "Disabled"}, {1, "Left click"}, {2, "Right click"}, {3, "Middle click"}, {4, "Double click"}, {7, "Browser forward"},
				{8, "Browser back"}, {13, "Scroll up"}, {14, "Scroll down"}, {9, "Scroll left"}, {10, "Scroll right"}, {20, "DPI cycle"}, {21, "DPI up"},
				{22, "DPI down"}, {16, "Profile cycle"}, {17, "Profile up"}, {18, "Profile down"}, {35, "Play / pause"}, {33, "Previous track"},
				{34, "Next track"}, {36, "Stop"}, {37, "Mute"}, {38, "Volume up"}, {39, "Volume down"}, {EASY_SHIFT, "Easy-Shift"},
				{SHORTCUT, "Keyboard shortcut"}};
		for (Object[] a : list) ACTIONS.put((Integer) a[0], (String) a[1]);
	}

	private final byte[] raw;

	public AimoButtons(byte[] raw) {
		if (raw.length != LENGTH) throw new IllegalArgumentException("Report 7 must be " + LENGTH + " bytes, got " + raw.length);
		this.raw = raw.clone();
	}

	public byte[] raw() {
		return raw.clone();
	}

	/** Slot 0–11: the normal layer; 12–23: the same buttons while Easy-Shift is held. */
	public int action(int slot) {
		return raw[3 + 3 * slot] & 0xFF;
	}

	/** A shortcut slot's {HID modifier bits, HID key usage}. */
	public int[] shortcut(int slot) {
		return new int[] {raw[4 + 3 * slot] & 0xFF, raw[5 + 3 * slot] & 0xFF};
	}

	public void setAction(int slot, int action, int modifiers, int usage) {
		if (!ACTIONS.containsKey(action)) throw new IllegalArgumentException("Unknown action " + action);
		if (isWheel(slot % SLOTS) && action == 0) throw new IllegalArgumentException("The scroll wheel's slots can't be disabled");
		raw[3 + 3 * slot] = (byte) action;
		raw[4 + 3 * slot] = (byte) (action == SHORTCUT ? modifiers : 0);
		raw[5 + 3 * slot] = (byte) (action == SHORTCUT ? usage : 0);
	}

	/** The report to write for this profile. */
	public byte[] forProfile(int profile) {
		byte[] out = raw.clone();
		out[2] = (byte) profile;
		return out;
	}

	/** Whether some button still does a left click (without one, the mouse can't click in menus). */
	public boolean hasLeftClick() {
		for (int s = 0; s < SLOTS; s++) if (action(s) == LEFT_CLICK) return true;
		return false;
	}

	public static boolean isWheel(int slot) {
		for (int w : WHEEL_SLOTS) if (w == slot) return true;
		return false;
	}

	/** What a slot does, for the screen: "Right click", "Ctrl + Shift + F5"… */
	public String describe(int slot) {
		int a = action(slot);
		if (a == SHORTCUT) {
			int[] s = shortcut(slot);
			return HidKeys.label(s[0], s[1]);
		}
		return ACTIONS.getOrDefault(a, "Unknown (" + a + ")");
	}
}
