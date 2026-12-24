package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Random;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import at.tpollheimer.greenhousetool.mouse.AimoButtons;
import at.tpollheimer.greenhousetool.mouse.AimoSettings;
import at.tpollheimer.greenhousetool.mouse.FakeAimo;
import at.tpollheimer.greenhousetool.mouse.HidKeys;
import at.tpollheimer.greenhousetool.mouse.KoneAimo;
import at.tpollheimer.greenhousetool.mouse.MouseService;

/**
 * The Kone Aimo protocol, byte by byte as phiph-s/roccat-kone-aimo-linux lays it out (src/aimo/device.py and
 * buttons.py), and the save / backup / restore steps on a stand-in mouse.
 */
class KoneAimoTest {
	// ---- Report 6 ----------------------------------------------------------------------------------------------------

	@Test
	void dpiStagesAreLittleEndianStepsOf50() {
		AimoSettings s = settings(new byte[126]);
		s.setDpi(new int[] {400, 800, 1600, 3200, 16000}, true, false);
		byte[] r = s.raw();
		assertEquals(8, r[6]);
		assertEquals(0, r[7]);
		assertEquals(64, r[12] & 0xFF); // 3200 / 50 = 64
		assertEquals(0x40, r[14] & 0xFF); // 16000 / 50 = 320 = 0x0140
		assertEquals(0x01, r[15] & 0xFF);
		assertArrayEquals(new int[] {400, 800, 1600, 3200, 16000}, s.dpi(true));
		assertArrayEquals(new int[] {0, 0, 0, 0, 0}, s.dpi(false)); // y untouched
		s.setDpi(new int[] {50, 20000, 1234, 800, 800}, false, true);
		assertArrayEquals(new int[] {100, 16000, 1200, 800, 800}, s.dpi(false)); // clamped, rounded down
		assertEquals(400, s.dpi(true)[0]);
	}

	@Test
	void pollingEffectBrightness() {
		AimoSettings s = settings(new byte[126]);
		s.setPollingHz(500);
		assertEquals(2, s.raw()[26]);
		assertEquals(500, s.pollingHz());
		assertThrows(IllegalArgumentException.class, () -> s.setPollingHz(300));
		s.setEffect(7);
		assertEquals(7, s.raw()[33]);
		assertThrows(IllegalArgumentException.class, () -> s.setEffect(5));
		s.setEffectSpeed(99);
		assertEquals(11, s.effectSpeed());
		s.setBrightness(300);
		assertEquals(255, s.brightness());
		s.setActiveStage(3);
		assertEquals(3, s.raw()[5]);
	}

	@Test
	void zoneColoursFillEveryLedOfTheZone() {
		AimoSettings s = settings(new byte[126]);
		s.setColor("Left side", 0x112233);
		byte[] r = s.raw();
		for (int o : new int[] {66, 71, 76, 81}) {
			assertEquals(0xFF, r[o] & 0xFF);
			assertEquals(0x11, r[o + 1]);
			assertEquals(0x22, r[o + 2]);
			assertEquals(0x33, r[o + 3]);
			assertEquals(0, r[o + 4]);
		}
		assertEquals(0, r[86]); // right side untouched
		assertEquals(0x112233, s.color("Left side"));
		s.setColor("Wheel", 0xABCDEF);
		assertEquals(0xAB, s.raw()[62] & 0xFF);
	}

	@Test
	void checksumIsTheByteSumOfAllButTheLastTwo() {
		byte[] r = new byte[126];
		new Random(7).nextBytes(r);
		r[0] = 6;
		int sum = 0;
		for (int i = 0; i < 124; i++) sum += r[i] & 0xFF;
		byte[] done = settings(r).finish();
		assertEquals(sum & 0xFF, done[124] & 0xFF);
		assertEquals((sum >> 8) & 0xFF, done[125] & 0xFF);
		assertTrue(new AimoSettings(done).checksumOk());
		// Unknown bytes are kept as they were
		for (int i = 0; i < 124; i++) assertEquals(r[i], done[i]);
	}

	// ---- Report 7 ----------------------------------------------------------------------------------------------------

	@Test
	void buttonSlotsAreThreeBytes() {
		AimoButtons b = new AimoButtons(new byte[75]);
		b.setAction(7, AimoButtons.SHORTCUT, 0x03, 0x3B); // Ctrl + Shift + F2 on the forward side button
		byte[] r = b.raw();
		assertEquals(5, r[24]);
		assertEquals(0x03, r[25]);
		assertEquals(0x3B, r[26]);
		assertArrayEquals(new int[] {3, 0x3B}, b.shortcut(7));
		assertEquals("Ctrl + Shift + F2", b.describe(7));
		b.setAction(7, 2, 0x03, 0x3B); // not a shortcut: the key bytes are cleared
		assertArrayEquals(new int[] {0, 0}, b.shortcut(7));
		assertEquals("Right click", b.describe(7));
		b.setAction(12 + 7, 35, 0, 0); // the Easy-Shift layer
		assertEquals(35, b.raw()[3 + 3 * 19]);
		assertEquals(2, b.forProfile(2)[2]);
	}

	@Test
	void theScrollWheelCantBeDisabled() {
		AimoButtons b = new AimoButtons(new byte[75]);
		for (int slot : new int[] {3, 4, 5, 6, 15, 16, 17, 18}) assertThrows(IllegalArgumentException.class, () -> b.setAction(slot, 0, 0, 0));
		b.setAction(9, 0, 0, 0); // other buttons can
		assertFalse(b.hasLeftClick());
		b.setAction(1, AimoButtons.LEFT_CLICK, 0, 0);
		assertTrue(b.hasLeftClick());
	}

	@Test
	void keysAndLabels() {
		assertEquals(4, HidKeys.usage("key.keyboard.a"));
		assertEquals(29, HidKeys.usage("key.keyboard.z"));
		assertEquals(30, HidKeys.usage("key.keyboard.1"));
		assertEquals(39, HidKeys.usage("key.keyboard.0"));
		assertEquals(58, HidKeys.usage("key.keyboard.f1"));
		assertEquals(69, HidKeys.usage("key.keyboard.f12"));
		assertEquals(44, HidKeys.usage("key.keyboard.space"));
		assertEquals(-1, HidKeys.usage("key.mouse.left"));
		assertEquals(0x02, HidKeys.modifier("key.keyboard.left.shift"));
		assertEquals(0x40, HidKeys.modifier("key.keyboard.right.alt"));
		assertEquals("A", HidKeys.label(0, 4));
		assertEquals("AltGr + <", HidKeys.label(0x40, 100));
		assertEquals("Ctrl + Up", HidKeys.label(0x11, 82)); // left and right Ctrl: once
		assertEquals("Super + Space", HidKeys.label(0x08, 44));
		assertEquals("Key 0x99", HidKeys.label(0, 0x99));
	}

	// ---- Talking to the mouse ------------------------------------------------------------------------------------------

	@Test
	void ioctlNumbersAreTheKernels() {
		// _IOC(_IOC_READ | _IOC_WRITE, 'H', 0x06 / 0x07, len): HIDIOCSFEATURE / HIDIOCGFEATURE
		assertEquals(0xC07E4806L, KoneAimo.ioc(0x06, 126));
		assertEquals(0xC0034807L, KoneAimo.ioc(0x07, 3));
		assertEquals(0xC04B4807L, KoneAimo.ioc(0x07, 75));
	}

	@Test
	void nativeCallsWork() throws Throwable {
		Assumptions.assumeTrue(System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("linux"));
		// An HID ioctl on /dev/null fails with ENOTTY: proves open/ioctl/close and errno all reach libc and back
		assertEquals(25, KoneAimo.selfTest());
	}

	@Test
	void saveBackupRestore(@TempDir Path dir) throws Exception {
		FakeAimo mouse = new FakeAimo();
		MouseService.Session s = new MouseService.Session(mouse, dir);
		Path first = s.ensureBackup();
		assertNotNull(first);
		assertNull(s.ensureBackup()); // only once
		assertTrue(Files.readString(first).contains("\"report6\""));

		MouseService.Profile before = s.load(2);
		AimoSettings changed = new AimoSettings(before.settings().raw());
		changed.setDpi(new int[] {500, 1000, 1500, 2000, 2500}, true, true);
		assertEquals("Nothing changed", s.save(2, before.settings(), before.buttons(), before));
		assertTrue(s.save(2, changed, before.buttons(), before).contains("✔"));
		assertEquals(1, mouse.writes); // the buttons didn't change: not written
		assertArrayEquals(new int[] {500, 1000, 1500, 2000, 2500}, s.load(2).settings().dpi(true));
		assertTrue(s.load(2).settings().checksumOk());

		// A write that doesn't stick is caught
		AimoButtons buttons = new AimoButtons(before.buttons().raw());
		buttons.setAction(7, 21, 0, 0);
		mouse.mangleNextWrite = true;
		assertTrue(s.save(2, s.load(2).settings(), buttons, s.load(2)).contains("read back different"));

		// A disabled wheel slot is refused before anything is written
		byte[] raw = before.buttons().raw();
		raw[3 + 3 * 5] = 0;
		int writes = mouse.writes;
		assertThrows(java.io.IOException.class, () -> s.save(2, before.settings(), new AimoButtons(raw), before));
		assertEquals(writes, mouse.writes);

		// Restoring the first backup brings profile 3 back
		s.restore(first);
		assertArrayEquals(before.settings().raw(), s.load(2).settings().raw());
		assertArrayEquals(before.buttons().raw(), s.load(2).buttons().raw());
	}

	private static AimoSettings settings(byte[] r) {
		r[0] = 6;
		return new AimoSettings(r);
	}
}
