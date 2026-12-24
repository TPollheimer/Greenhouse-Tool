package at.tpollheimer.greenhousetool.mouse;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.VarHandle;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * The ROCCAT Kone Aimo (Remastered / 16K, USB 1e7d:2e2c) through Linux's hidraw: HID feature reports on its control
 * interface, sent with {@code ioctl} through Java's foreign function API (no native library to ship). Only the
 * settings (report 6) and button (report 7) reports are ever written, never firmware. Protocol from
 * phiph-s/roccat-kone-aimo-linux (GPL-3.0).
 * <p>
 * Calls block (the mouse needs up to a second after a write): use from a background thread only.
 */
public final class KoneAimo implements AimoDevice {
	public static final int VID = 0x1E7D, PID = 0x2E2C;
	static final int REPORT_STATUS = 0x04, REPORT_PROFILE = 0x05, REPORT_SETTINGS = 0x06, REPORT_BUTTONS = 0x07, REPORT_ACTIVATE = 0x0E;
	static final int SELECT_SETTINGS = 0x80, SELECT_BUTTONS = 0x90;
	private static final int O_RDWR = 2, EACCES = 13, ENOENT = 2;

	/** Why the mouse can't be used. */
	public static final class Problem extends IOException {
		public enum Kind {
			NOT_LINUX, NOT_FOUND, NOT_SUPPORTED, NO_PERMISSION, FAILED
		}

		public final Kind kind;

		Problem(Kind kind, String message) {
			super(message);
			this.kind = kind;
		}
	}

	private static final Linker LINKER = Linker.nativeLinker();
	private static final StructLayout CAPTURE = Linker.Option.captureStateLayout();
	private static final VarHandle ERRNO = CAPTURE.varHandle(MemoryLayout.PathElement.groupElement("errno"));
	private static MethodHandle open, ioctl, close;

	private final String node;
	private final int fd;

	private KoneAimo(String node, int fd) {
		this.node = node;
		this.fd = fd;
	}

	/** Finds and opens the mouse. */
	public static KoneAimo open() throws Problem {
		if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("linux")) throw new Problem(Problem.Kind.NOT_LINUX, "Only on Linux");
		String node = findNode();
		if (node == null) throw new Problem(Problem.Kind.NOT_FOUND, "No ROCCAT Kone Aimo (1e7d:2e2c) plugged in");
		bind();
		try (Arena arena = Arena.ofConfined()) {
			MemorySegment state = arena.allocate(CAPTURE);
			int fd = (int) open.invokeExact(state, arena.allocateFrom(node), O_RDWR, 0);
			if (fd < 0) {
				int errno = (int) ERRNO.get(state, 0L);
				if (errno == EACCES) throw new Problem(Problem.Kind.NO_PERMISSION, "No permission to open " + node);
				if (errno == ENOENT) throw new Problem(Problem.Kind.NOT_FOUND, node + " is gone");
				throw new Problem(Problem.Kind.FAILED, "Couldn't open " + node + " (errno " + errno + ")");
			}
			return new KoneAimo(node, fd);
		} catch (Problem p) {
			throw p;
		} catch (Throwable t) {
			throw new Problem(Problem.Kind.FAILED, "Couldn't open " + node + ": " + t);
		}
	}

	/** /dev/hidrawN of the mouse's control interface (interface 0), or null. */
	static String findNode() {
		String id = String.format("HID_ID=0003:0000%04X:0000%04X", VID, PID);
		List<String> found = new ArrayList<>();
		try (Stream<Path> dirs = Files.list(Path.of("/sys/class/hidraw"))) {
			for (Path p : dirs.sorted().toList()) {
				try {
					String uevent = Files.readString(p.resolve("device/uevent"));
					String real = p.resolve("device").toRealPath().toString() + "/";
					if (uevent.contains(id) && real.contains(":1.0/")) found.add("/dev/" + p.getFileName());
				} catch (IOException ignored) {
				}
			}
		} catch (IOException e) {
			return null;
		}
		return found.isEmpty() ? null : found.getFirst();
	}

	private static synchronized void bind() {
		if (open != null) return;
		var libc = LINKER.defaultLookup();
		Linker.Option errno = Linker.Option.captureCallState("errno");
		open = LINKER.downcallHandle(libc.find("open").orElseThrow(),
				FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT), errno, Linker.Option.firstVariadicArg(2));
		ioctl = LINKER.downcallHandle(libc.find("ioctl").orElseThrow(),
				FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_LONG, ValueLayout.ADDRESS), errno, Linker.Option.firstVariadicArg(2));
		close = LINKER.downcallHandle(libc.find("close").orElseThrow(), FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT));
	}

	/**
	 * Checks the native calls work at all: an HID ioctl on /dev/null has to fail with ENOTTY (25), and that errno has
	 * to come back. Returns the errno (for the tests).
	 */
	public static int selfTest() throws Throwable {
		bind();
		try (Arena arena = Arena.ofConfined()) {
			MemorySegment state = arena.allocate(CAPTURE);
			int fd = (int) open.invokeExact(state, arena.allocateFrom("/dev/null"), O_RDWR, 0);
			if (fd < 0) return -1000 - (int) ERRNO.get(state, 0L);
			MemorySegment buf = arena.allocate(3);
			int n = (int) ioctl.invokeExact(state, fd, ioc(0x07, 3), buf);
			int errno = n < 0 ? (int) ERRNO.get(state, 0L) : 0;
			int ignored = (int) close.invokeExact(fd);
			return errno;
		}
	}

	/** _IOC(_IOC_READ|_IOC_WRITE, 'H', nr, size): 0x06 sets a feature report, 0x07 gets one. */
	public static long ioc(int nr, int size) {
		return ((3L << 30) | ((long) size << 16) | ('H' << 8) | nr) & 0xFFFFFFFFL;
	}

	@Override
	public String node() {
		return node;
	}

	byte[] getFeature(int report, int length) throws IOException {
		try (Arena arena = Arena.ofConfined()) {
			MemorySegment buf = arena.allocate(length);
			buf.set(ValueLayout.JAVA_BYTE, 0, (byte) report);
			MemorySegment state = arena.allocate(CAPTURE);
			int n = (int) ioctl.invokeExact(state, fd, ioc(0x07, length), buf);
			if (n < 0) throw new IOException("Reading report 0x" + Integer.toHexString(report) + " failed (errno " + (int) ERRNO.get(state, 0L) + ")");
			return buf.asSlice(0, n).toArray(ValueLayout.JAVA_BYTE);
		} catch (IOException e) {
			throw e;
		} catch (Throwable t) {
			throw new IOException(t);
		}
	}

	void setFeature(byte[] data) throws IOException {
		try (Arena arena = Arena.ofConfined()) {
			MemorySegment buf = arena.allocateFrom(ValueLayout.JAVA_BYTE, data);
			MemorySegment state = arena.allocate(CAPTURE);
			int n = (int) ioctl.invokeExact(state, fd, ioc(0x06, data.length), buf);
			if (n < 0) throw new IOException("Writing report 0x" + Integer.toHexString(data[0] & 0xFF) + " failed (errno " + (int) ERRNO.get(state, 0L) + ")");
		} catch (IOException e) {
			throw e;
		} catch (Throwable t) {
			throw new IOException(t);
		}
	}

	/** The mouse is busy (status 3) for a moment after a select or a write. */
	void waitReady() throws IOException {
		long end = System.nanoTime() + 1_000_000_000L;
		while (System.nanoTime() < end) {
			if ((getFeature(REPORT_STATUS, 3)[1] & 0xFF) != 3) return;
			try {
				Thread.sleep(100);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				return;
			}
		}
	}

	private void select(int profile, int what) throws IOException {
		setFeature(new byte[] {REPORT_STATUS, (byte) profile, (byte) what});
		waitReady();
	}

	@Override
	public AimoSettings readSettings(int profile) throws IOException {
		select(profile, SELECT_SETTINGS);
		return new AimoSettings(getFeature(REPORT_SETTINGS, AimoSettings.LENGTH));
	}

	@Override
	public AimoButtons readButtons(int profile) throws IOException {
		select(profile, SELECT_BUTTONS);
		return new AimoButtons(getFeature(REPORT_BUTTONS, AimoButtons.LENGTH));
	}

	/** Writes a finished report 6 (checksum included) into its profile and makes the mouse use it. */
	@Override
	public void writeSettings(int profile, byte[] report) throws IOException {
		if (report.length != AimoSettings.LENGTH || report[0] != REPORT_SETTINGS || (report[2] & 0xFF) != profile) throw new IOException("Not a settings report for profile " + profile);
		if (AimoSettings.checksum(report) != ((report[124] & 0xFF) | (report[125] & 0xFF) << 8)) throw new IOException("Bad checksum: not written");
		select(profile, SELECT_SETTINGS);
		setFeature(report);
		waitReady();
		setFeature(new byte[] {REPORT_ACTIVATE, REPORT_SETTINGS, 0x01, 0x00, 0x00, (byte) 0xFF});
		waitReady();
	}

	/** Writes a report 7 into a profile and makes the mouse use it. */
	@Override
	public void writeButtons(int profile, byte[] report) throws IOException {
		if (report.length != AimoButtons.LENGTH || report[0] != REPORT_BUTTONS || (report[2] & 0xFF) != profile) throw new IOException("Not a buttons report for profile " + profile);
		select(profile, SELECT_BUTTONS);
		setFeature(report);
		waitReady();
		setFeature(new byte[] {REPORT_ACTIVATE, REPORT_BUTTONS, 0x01, 0x00, 0x00, (byte) 0xFF});
		waitReady();
	}

	@Override
	public int activeProfile() throws IOException {
		return getFeature(REPORT_PROFILE, 3)[2] & 0xFF;
	}

	@Override
	public void setActiveProfile(int profile) throws IOException {
		setFeature(new byte[] {REPORT_PROFILE, 0x03, (byte) profile});
		waitReady();
	}

	@Override
	public void close() {
		try {
			int ignored = (int) close.invokeExact(fd);
		} catch (Throwable ignored) {
		}
	}
}
