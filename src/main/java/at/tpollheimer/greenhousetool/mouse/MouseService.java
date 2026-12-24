package at.tpollheimer.greenhousetool.mouse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.util.SafeFiles;

/**
 * Talks to the mouse for the Mouse screen, off the game thread (the mouse takes up to a second per write). Before the
 * first write ever, every profile is backed up (same JSON as phiph-s/roccat-kone-aimo-linux's tools/backup.py);
 * after each write the report is read back and compared, so a change that didn't stick is reported.
 */
public final class MouseService {
	public enum State {
		IDLE, WORKING, READY, PROBLEM
	}

	/** One profile as read from the mouse. */
	public record Profile(AimoSettings settings, AimoButtons buttons) {
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final HexFormat HEX = HexFormat.of();
	private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Greenhouse Tool mouse");
		t.setDaemon(true);
		return t;
	});

	private static volatile State state = State.IDLE;
	private static volatile String message = "";
	private static volatile KoneAimo.Problem.Kind problem;
	private static volatile Profile[] profiles = new Profile[AimoDevice.PROFILES];
	private static volatile int active = -1;
	/** ROCCAT / Turtle Beach mice found that the mod can't change (yet). */
	private static volatile List<MouseFinder.Found> unsupported = List.of();
	private static Session session;
	private static Supplier<AimoDevice> testDevice;
	private static MouseFinder.Found testUnsupported;

	private MouseService() {
	}

	public static State state() {
		return state;
	}

	/** What just happened or went wrong, for the screen. */
	public static String message() {
		return message;
	}

	public static KoneAimo.Problem.Kind problem() {
		return problem;
	}

	public static List<MouseFinder.Found> unsupported() {
		return unsupported;
	}

	public static Profile profile(int p) {
		return profiles[p];
	}

	public static int activeProfile() {
		return active;
	}

	/** For the in-game test: a stand-in mouse instead of the real one (a supplier giving null: no permission). */
	public static void useForTest(Supplier<AimoDevice> device) {
		testDevice = device;
		state = State.IDLE;
	}

	/** For the in-game test: as if only this unsupported mouse were plugged in (null: back to normal). */
	public static void unsupportedForTest(MouseFinder.Found found) {
		testUnsupported = found;
		state = State.IDLE;
	}

	/** Opens the mouse and reads every profile (backing them up first if there's no backup yet). */
	public static void connect() {
		if (state == State.WORKING) return;
		// Forget the last connection's profiles first: if this one fails, nothing stale is shown or saved
		profiles = new Profile[AimoDevice.PROFILES];
		active = -1;
		run("Reading the mouse…", () -> {
			if (session != null) session.dev.close();
			session = null;
			AimoDevice dev;
			try {
				if (testUnsupported != null) throw new KoneAimo.Problem(KoneAimo.Problem.Kind.NOT_FOUND, "test");
				dev = testDevice != null ? testDevice.get() : KoneAimo.open();
			} catch (KoneAimo.Problem e) {
				if (e.kind != KoneAimo.Problem.Kind.NOT_FOUND) throw e;
				// Not the Kone Aimo: is another ROCCAT / Turtle Beach mouse plugged in? Name it
				List<MouseFinder.Found> others = testUnsupported != null ? List.of(testUnsupported)
						: MouseFinder.find().stream().filter(f -> !f.supported()).toList();
				unsupported = others;
				if (others.isEmpty()) throw e;
				throw new KoneAimo.Problem(KoneAimo.Problem.Kind.NOT_SUPPORTED, "Found " + others.getFirst().name() + " (USB " + others.getFirst().usbId() + "): not supported yet");
			}
			if (dev == null) throw new KoneAimo.Problem(KoneAimo.Problem.Kind.NO_PERMISSION, "No permission to open /dev/hidraw-test");
			session = new Session(dev, backupDir());
			Path made = session.ensureBackup();
			reload();
			return made != null ? "Connected. Backed up all 5 profiles first: " + made.getFileName() : "Connected (" + dev.node() + ")";
		});
	}

	/** Saves a profile's changes (only the reports that changed), then reads them back. */
	public static void save(int p, AimoSettings settings, AimoButtons buttons) {
		run("Saving to the mouse…", () -> {
			String result = session.save(p, settings, buttons, profiles[p]);
			reload();
			return result;
		});
	}

	public static void setActive(int p) {
		run("Switching profile…", () -> {
			session.dev.setActiveProfile(p);
			active = session.dev.activeProfile();
			return active == p ? "Profile " + (p + 1) + " is in use now" : "The mouse stayed on profile " + (active + 1);
		});
	}

	public static void backupNow() {
		run("Backing up…", () -> "Backed up all 5 profiles: " + session.backup().getFileName());
	}

	/** Writes the newest backup back into every profile. */
	public static void restoreLatest() {
		run("Restoring the backup…", () -> {
			Path latest = session.latestBackup();
			if (latest == null) return "There's no backup yet";
			session.restore(latest);
			reload();
			return "Restored " + latest.getFileName();
		});
	}

	public static Path backupDir() {
		return GreenhouseTool.configDir().resolve("mouse-backups");
	}

	private static void reload() throws IOException {
		Profile[] fresh = new Profile[AimoDevice.PROFILES];
		for (int p = 0; p < fresh.length; p++) fresh[p] = session.load(p);
		profiles = fresh;
		active = session.dev.activeProfile();
	}

	private interface Job {
		String run() throws Exception;
	}

	private static void run(String working, Job job) {
		state = State.WORKING;
		message = working;
		WORKER.execute(() -> {
			try {
				message = job.run();
				state = State.READY;
				problem = null;
			} catch (KoneAimo.Problem e) {
				problem = e.kind;
				message = e.getMessage();
				state = State.PROBLEM;
			} catch (Exception e) {
				GreenhouseTool.LOGGER.warn("Mouse: {}", e.toString());
				message = "Didn't work: " + e.getMessage();
				state = session == null ? State.PROBLEM : State.READY;
				if (session == null) problem = KoneAimo.Problem.Kind.FAILED;
			}
		});
	}

	/** The work itself, without threads (the unit tests use it directly). */
	public static final class Session {
		final AimoDevice dev;
		private final Path backups;

		public Session(AimoDevice dev, Path backups) {
			this.dev = dev;
			this.backups = backups;
		}

		public Profile load(int p) throws IOException {
			return new Profile(dev.readSettings(p), dev.readButtons(p));
		}

		/**
		 * Writes what changed and checks it by reading it back. Returns what to tell the player. Refuses a button
		 * layout with a disabled scroll-wheel slot (the wheel would stop working).
		 */
		public String save(int p, AimoSettings settings, AimoButtons buttons, Profile before) throws IOException {
			for (int s = 0; s < 2 * AimoButtons.SLOTS; s++) {
				if (AimoButtons.isWheel(s % AimoButtons.SLOTS) && buttons.action(s) == 0) throw new IOException("a scroll-wheel slot is disabled: not saved");
			}
			byte[] newSettings = settings.finish();
			byte[] newButtons = buttons.forProfile(p);
			newSettings[2] = (byte) p;
			newSettings = new AimoSettings(newSettings).finish();
			boolean settingsChanged = before == null || !Arrays.equals(newSettings, before.settings().finish());
			boolean buttonsChanged = before == null || !Arrays.equals(newButtons, before.buttons().forProfile(p));
			if (!settingsChanged && !buttonsChanged) return "Nothing changed";
			if (settingsChanged) dev.writeSettings(p, newSettings);
			if (buttonsChanged) dev.writeButtons(p, newButtons);
			// Read back: did the mouse keep it?
			Profile now = load(p);
			if (settingsChanged && !Arrays.equals(now.settings().raw(), newSettings)) return "Saved, but the mouse's settings read back different. Check them, or restore the backup";
			if (buttonsChanged && !Arrays.equals(now.buttons().raw(), newButtons)) return "Saved, but the buttons read back different. Check them, or restore the backup";
			return "Saved to profile " + (p + 1) + " ✔ (read back and checked)";
		}

		/** Backs every profile up if no backup exists yet; the file made, or null. */
		public Path ensureBackup() throws IOException {
			return latestBackup() == null ? backup() : null;
		}

		public Path backup() throws IOException {
			JsonObject out = new JsonObject();
			out.addProperty("device", "1e7d:2e2c");
			out.addProperty("created", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
			out.addProperty("active_profile", dev.activeProfile());
			JsonObject ps = new JsonObject();
			for (int p = 0; p < AimoDevice.PROFILES; p++) {
				Profile pr = load(p);
				JsonObject o = new JsonObject();
				o.addProperty("report6", HEX.formatHex(pr.settings().raw()));
				o.addProperty("report7", HEX.formatHex(pr.buttons().raw()));
				ps.add(String.valueOf(p), o);
			}
			out.add("profiles", ps);
			Files.createDirectories(backups);
			Path file = backups.resolve("profiles-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".json");
			SafeFiles.write(file, GSON.toJson(out));
			return file;
		}

		public Path latestBackup() throws IOException {
			if (!Files.isDirectory(backups)) return null;
			try (Stream<Path> files = Files.list(backups)) {
				List<Path> list = files.filter(f -> f.getFileName().toString().matches("profiles-\\d{8}-\\d{6}\\.json")).sorted().toList();
				return list.isEmpty() ? null : list.getLast();
			}
		}

		/** Writes a backup back into all 5 profiles (each report checked before anything is written). */
		public void restore(Path file) throws IOException {
			JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
			JsonObject ps = root.getAsJsonObject("profiles");
			byte[][] s = new byte[AimoDevice.PROFILES][], b = new byte[AimoDevice.PROFILES][];
			for (int p = 0; p < AimoDevice.PROFILES; p++) {
				JsonObject o = ps.getAsJsonObject(String.valueOf(p));
				if (o == null) throw new IOException("profile " + (p + 1) + " missing in the backup");
				s[p] = HEX.parseHex(o.get("report6").getAsString());
				b[p] = HEX.parseHex(o.get("report7").getAsString());
				if (s[p].length != AimoSettings.LENGTH || s[p][0] != 6 || !new AimoSettings(s[p]).checksumOk()) throw new IOException("profile " + (p + 1) + "'s settings in the backup are damaged");
				if (b[p].length != AimoButtons.LENGTH || b[p][0] != 7) throw new IOException("profile " + (p + 1) + "'s buttons in the backup are damaged");
				s[p][2] = (byte) p;
				s[p] = new AimoSettings(s[p]).finish();
				b[p][2] = (byte) p;
			}
			for (int p = 0; p < AimoDevice.PROFILES; p++) {
				dev.writeSettings(p, s[p]);
				dev.writeButtons(p, b[p]);
			}
			if (root.has("active_profile")) dev.setActiveProfile(root.get("active_profile").getAsInt());
		}
	}
}
