package at.tpollheimer.greenhousetool.mouse;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Report 6 of the ROCCAT Kone Aimo (Remastered / 16K, 1e7d:2e2c): one profile's DPI stages, polling rate and
 * lighting, 126 bytes ending in a 16-bit byte-sum checksum. Bytes the mod doesn't know are written back unchanged.
 * Layout from phiph-s/roccat-kone-aimo-linux (GPL-3.0), verified there against a real mouse.
 */
public final class AimoSettings {
	public static final int LENGTH = 126;
	public static final int[] POLLING_HZ = {125, 250, 500, 1000};
	/** Effect codes as the mouse stores them, with names. */
	public static final Map<Integer, String> EFFECTS = new LinkedHashMap<>();
	/** Colour zones -> offsets of their {intensity, R, G, B, 0} slots. */
	public static final Map<String, int[]> ZONES = new LinkedHashMap<>();

	static {
		EFFECTS.put(0, "Off");
		EFFECTS.put(1, "Static");
		EFFECTS.put(2, "Blinking");
		EFFECTS.put(3, "Breathing");
		EFFECTS.put(4, "Heartbeat");
		EFFECTS.put(7, "Wave");
		ZONES.put("Wheel", new int[] {61});
		ZONES.put("Left side", new int[] {66, 71, 76, 81});
		ZONES.put("Right side", new int[] {86, 91, 96, 101});
		ZONES.put("Underglow", new int[] {106, 111});
	}

	private final byte[] raw;

	public AimoSettings(byte[] raw) {
		if (raw.length != LENGTH) throw new IllegalArgumentException("Report 6 must be " + LENGTH + " bytes, got " + raw.length);
		this.raw = raw.clone();
	}

	public byte[] raw() {
		return raw.clone();
	}

	/** The profile (0–4) this report belongs to. */
	public int profile() {
		return u8(2);
	}

	public int activeStage() {
		return u8(5);
	}

	public void setActiveStage(int stage) {
		raw[5] = (byte) Math.max(0, Math.min(4, stage));
	}

	/** The 5 DPI stages of one axis (x or y), in DPI (stored in steps of 50). */
	public int[] dpi(boolean x) {
		int base = x ? 6 : 16;
		int[] out = new int[5];
		for (int i = 0; i < 5; i++) out[i] = (u8(base + 2 * i) | u8(base + 2 * i + 1) << 8) * 50;
		return out;
	}

	/** Sets the 5 stages (100–16000 DPI, rounded down to steps of 50) on x, y or both. */
	public void setDpi(int[] stages, boolean x, boolean y) {
		for (int axis = 0; axis < 2; axis++) {
			if (axis == 0 ? !x : !y) continue;
			int base = axis == 0 ? 6 : 16;
			for (int i = 0; i < 5 && i < stages.length; i++) {
				int v = Math.max(100, Math.min(16000, stages[i])) / 50;
				raw[base + 2 * i] = (byte) v;
				raw[base + 2 * i + 1] = (byte) (v >> 8);
			}
		}
	}

	public int pollingHz() {
		int i = u8(26);
		return i < POLLING_HZ.length ? POLLING_HZ[i] : -1;
	}

	public void setPollingHz(int hz) {
		int i = Arrays.binarySearch(POLLING_HZ, hz);
		if (i < 0) throw new IllegalArgumentException("Polling rate must be 125, 250, 500 or 1000 Hz");
		raw[26] = (byte) i;
	}

	public int effect() {
		return u8(33);
	}

	public void setEffect(int code) {
		if (!EFFECTS.containsKey(code)) throw new IllegalArgumentException("Unknown effect " + code);
		raw[33] = (byte) code;
	}

	public int effectSpeed() {
		return u8(34);
	}

	public void setEffectSpeed(int v) {
		raw[34] = (byte) Math.max(1, Math.min(11, v));
	}

	public int brightness() {
		return u8(35);
	}

	public void setBrightness(int v) {
		raw[35] = (byte) Math.max(0, Math.min(255, v));
	}

	/** A zone's colour as 0xRRGGBB (from its first LED). */
	public int color(String zone) {
		int o = ZONES.get(zone)[0];
		return u8(o + 1) << 16 | u8(o + 2) << 8 | u8(o + 3);
	}

	public void setColor(String zone, int rgb) {
		for (int o : ZONES.get(zone)) {
			raw[o] = (byte) 0xFF;
			raw[o + 1] = (byte) (rgb >> 16);
			raw[o + 2] = (byte) (rgb >> 8);
			raw[o + 3] = (byte) rgb;
			raw[o + 4] = 0;
		}
	}

	/** Whether the stored checksum matches (a report read from the mouse should). */
	public boolean checksumOk() {
		return checksum(raw) == (u8(LENGTH - 2) | u8(LENGTH - 1) << 8);
	}

	/** The report to write: with the checksum filled in. */
	public byte[] finish() {
		byte[] out = raw.clone();
		int sum = checksum(out);
		out[LENGTH - 2] = (byte) sum;
		out[LENGTH - 1] = (byte) (sum >> 8);
		return out;
	}

	/** 16-bit sum of every byte but the last two. */
	public static int checksum(byte[] data) {
		int sum = 0;
		for (int i = 0; i < data.length - 2; i++) sum += data[i] & 0xFF;
		return sum & 0xFFFF;
	}

	private int u8(int i) {
		return raw[i] & 0xFF;
	}
}
