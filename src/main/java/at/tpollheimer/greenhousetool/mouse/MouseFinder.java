package at.tpollheimer.greenhousetool.mouse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Finds ROCCAT and Turtle Beach mice, supported or not, read-only: it only reads what Linux publishes about each HID
 * device under /sys (name, USB ids, the report descriptor). Nothing is sent to the mouse and no permission is needed.
 * For a mouse the mod can't change yet, {@link Found#details()} is what it would take to look into supporting it.
 */
public final class MouseFinder {
	/** ROCCAT and Turtle Beach. */
	static final int[] VENDORS = {0x1E7D, 0x10F5};

	/** One HID interface of a found device. */
	public record Interface(String node, int number, String descriptorSummary, String descriptorHex) {
	}

	/** One device (all its interfaces). */
	public record Found(String name, int vendor, int product, List<Interface> interfaces) {
		public String usbId() {
			return String.format("%04x:%04x", vendor, product);
		}

		public boolean supported() {
			return vendor == KoneAimo.VID && product == KoneAimo.PID;
		}

		/** Everything for a support request, as plain text. */
		public String details() {
			StringBuilder b = new StringBuilder();
			b.append(name).append(" (USB ").append(usbId()).append(")\n");
			for (Interface i : interfaces) {
				b.append("interface ").append(i.number()).append(" ").append(i.node()).append(":\n");
				b.append(i.descriptorSummary().indent(2));
				b.append("  descriptor: ").append(i.descriptorHex()).append('\n');
			}
			return b.toString();
		}
	}

	private MouseFinder() {
	}

	/** Every ROCCAT / Turtle Beach HID device plugged in. */
	public static List<Found> find() {
		Map<String, Found> devices = new LinkedHashMap<>();
		try (Stream<Path> dirs = Files.list(Path.of("/sys/class/hidraw"))) {
			for (Path p : dirs.sorted().toList()) {
				try {
					Map<String, String> ev = uevent(Files.readString(p.resolve("device/uevent")));
					int[] id = hidId(ev.get("HID_ID"));
					if (id == null || !knownVendor(id[0])) continue;
					byte[] desc = Files.readAllBytes(p.resolve("device/report_descriptor"));
					String phys = ev.getOrDefault("HID_PHYS", "");
					int iface = interfaceNumber(phys);
					String key = id[0] + ":" + id[1] + "@" + phys.replaceAll("/input\\d+$", "");
					Found f = devices.computeIfAbsent(key, k -> new Found(cleanName(ev.getOrDefault("HID_NAME", "Unknown")), id[0], id[1], new ArrayList<>()));
					f.interfaces().add(new Interface("/dev/" + p.getFileName(), iface, summarize(desc), HexFormat.of().formatHex(desc)));
				} catch (IOException ignored) {
				}
			}
		} catch (IOException e) {
			return List.of();
		}
		return new ArrayList<>(devices.values());
	}

	static boolean knownVendor(int vendor) {
		for (int v : VENDORS) if (v == vendor) return true;
		return false;
	}

	/** KEY=value lines. */
	static Map<String, String> uevent(String text) {
		Map<String, String> m = new LinkedHashMap<>();
		for (String line : text.split("\n")) {
			int eq = line.indexOf('=');
			if (eq > 0) m.put(line.substring(0, eq), line.substring(eq + 1).trim());
		}
		return m;
	}

	/** "0003:00001E7D:00002E2C" -> {vendor, product}, or null. */
	static int[] hidId(String s) {
		if (s == null) return null;
		String[] parts = s.split(":");
		if (parts.length != 3) return null;
		try {
			return new int[] {Integer.parseInt(parts[1], 16), Integer.parseInt(parts[2], 16)};
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** "usb-0000:00:14.0-2/input1" -> 1 (-1 if not given). */
	static int interfaceNumber(String phys) {
		int i = phys.lastIndexOf("/input");
		if (i < 0) return -1;
		try {
			return Integer.parseInt(phys.substring(i + 6));
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	/** "ROCCAT ROCCAT Kone Aimo 16K" -> "ROCCAT Kone Aimo 16K". */
	static String cleanName(String name) {
		String[] w = name.trim().split("\\s+");
		if (w.length >= 2 && w[0].equalsIgnoreCase(w[1])) return name.trim().substring(w[0].length()).trim();
		return name.trim();
	}

	/**
	 * What a HID report descriptor declares, one line per report: its kind (input / output / feature), id and size in
	 * bytes, plus the usage pages (0xFF00 and up are vendor channels, where settings usually travel).
	 */
	static String summarize(byte[] d) {
		Map<String, Integer> bits = new TreeMap<>();
		List<String> pages = new ArrayList<>();
		int reportSize = 0, reportCount = 0, reportId = 0, page = 0;
		ArrayList<int[]> stack = new ArrayList<>();
		for (int i = 0; i < d.length;) {
			int prefix = d[i] & 0xFF;
			if (prefix == 0xFE) { // long item: skip
				int len = i + 1 < d.length ? d[i + 1] & 0xFF : 0;
				i += 3 + len;
				continue;
			}
			int size = new int[] {0, 1, 2, 4}[prefix & 0x03];
			int value = 0;
			for (int k = 0; k < size && i + 1 + k < d.length; k++) value |= (d[i + 1 + k] & 0xFF) << (8 * k);
			int tag = prefix & 0xFC;
			switch (tag) {
				case 0x04 -> {
					page = value;
					String s = String.format("0x%04x", value);
					if (!pages.contains(s)) pages.add(s);
				}
				case 0x74 -> reportSize = value;
				case 0x94 -> reportCount = value;
				case 0x84 -> reportId = value;
				case 0xA4 -> stack.add(new int[] {reportSize, reportCount, reportId, page});
				case 0xB4 -> {
					if (!stack.isEmpty()) {
						int[] s = stack.removeLast();
						reportSize = s[0];
						reportCount = s[1];
						reportId = s[2];
						page = s[3];
					}
				}
				case 0x80, 0x90, 0xB0 -> {
					String kind = tag == 0x80 ? "input" : tag == 0x90 ? "output" : "feature";
					bits.merge(String.format("%s 0x%02x", kind, reportId), reportSize * reportCount, Integer::sum);
				}
				default -> {
				}
			}
			i += 1 + size;
		}
		StringBuilder b = new StringBuilder("usage pages: ").append(String.join(", ", pages)).append('\n');
		for (Map.Entry<String, Integer> e : bits.entrySet()) b.append(e.getKey()).append(": ").append((e.getValue() + 7) / 8).append(" bytes\n");
		return b.toString();
	}
}
