package at.tpollheimer.greenhousetool.mouse;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Naming ROCCAT / Turtle Beach mice and reading what their report descriptors declare (read-only, from /sys). */
class MouseFinderTest {
	@Test
	void ueventAndIds() {
		Map<String, String> ev = MouseFinder.uevent("DRIVER=hid-generic\nHID_ID=0003:00001E7D:00002E2C\nHID_NAME=ROCCAT ROCCAT Kone Aimo 16K\nHID_PHYS=usb-0000:00:14.0-2/input1\n");
		assertArrayEquals(new int[] {0x1E7D, 0x2E2C}, MouseFinder.hidId(ev.get("HID_ID")));
		assertEquals(1, MouseFinder.interfaceNumber(ev.get("HID_PHYS")));
		assertEquals("ROCCAT Kone Aimo 16K", MouseFinder.cleanName(ev.get("HID_NAME")));
		assertEquals("Turtle Beach Kone II Air", MouseFinder.cleanName("Turtle Beach Kone II Air"));
		assertNull(MouseFinder.hidId("garbage"));
		assertEquals(-1, MouseFinder.interfaceNumber("usb-0000:00:14.0-2"));
		assertTrue(MouseFinder.knownVendor(0x1E7D));
		assertTrue(MouseFinder.knownVendor(0x10F5));
		assertFalse(MouseFinder.knownVendor(0x046D)); // Logitech
	}

	@Test
	void descriptorSummary() {
		byte[] d = HexFormat.of().parseHex(String.join("",
				"0600ff", "0901", "a101", // vendor page 0xFF00
				"8504", "7508", "9502", "b102", // feature 4: 2 bytes
				"8506", "957d", "b102", // feature 6: 125 bytes
				"a4", "8507", "954a", "b102", "b4", // push / feature 7: 74 bytes / pop
				"8508", "b102", // after pop: count is 125 again -> feature 8: 125 bytes
				"fe0200aabb", // a long item: skipped
				"c0", "0501", "8501", "7501", "9508", "8102")); // input 1: 1 byte
		String s = MouseFinder.summarize(d);
		assertTrue(s.startsWith("usage pages: 0xff00, 0x0001"), s);
		assertTrue(s.contains("feature 0x04: 2 bytes"), s);
		assertTrue(s.contains("feature 0x06: 125 bytes"), s);
		assertTrue(s.contains("feature 0x07: 74 bytes"), s);
		assertTrue(s.contains("feature 0x08: 125 bytes"), s);
		assertTrue(s.contains("input 0x01: 1 bytes"), s);
	}

	@Test
	void onlyTheKoneAimoIsSupported() {
		var aimo = new MouseFinder.Found("ROCCAT Kone Aimo 16K", 0x1E7D, 0x2E2C, List.of());
		var air = new MouseFinder.Found("Turtle Beach Kone II Air", 0x1E7D, 0x2C00,
				List.of(new MouseFinder.Interface("/dev/hidraw3", 2, "usage pages: 0xff00\nfeature 0x00: 64 bytes\n", "0600ff")));
		assertTrue(aimo.supported());
		assertFalse(air.supported());
		assertEquals("1e7d:2c00", air.usbId());
		String details = air.details();
		assertTrue(details.startsWith("Turtle Beach Kone II Air (USB 1e7d:2c00)"), details);
		assertTrue(details.contains("interface 2 /dev/hidraw3"), details);
		assertTrue(details.contains("descriptor: 0600ff"), details);
	}
}
