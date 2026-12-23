package at.tpollheimer.greenhousetool.plants;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;

/**
 * Greenhouse data per SkyBlock profile ({@code config/greenhouse-tool/profiles/<profile id>/}): plants, water and
 * decay, all greenhouses. The profile ID is the one Hypixel prints on joining SkyBlock (Skyblocker reads it); co-op
 * members share it, and their Garden. Until it's known nothing is read or saved, so profiles never mix. The files
 * from before (in the config folder itself) move to the first profile seen.
 */
public final class ProfileData {
	static final String[] FILES = {"plants.json", "water.json", "greenhouses.json"};
	private static volatile String current;
	/** A fresh "Profile ID:" line came in since the last connect: Skyblocker's ID is this connection's. */
	private static volatile boolean fresh;

	private ProfileData() {
	}

	/** Whether the profile is known (and its data loaded). */
	public static boolean ready() {
		return current != null;
	}

	/** This profile's folder, or null while it isn't known. */
	public static Path dir() {
		String id = current;
		return id == null ? null : GreenhouseTool.configDir().resolve("profiles").resolve(id);
	}

	/** Chat: Hypixel's "Profile ID: …" on joining SkyBlock (Skyblocker reads the ID from the same line). */
	public static void onChat(String plain) {
		if (plain.startsWith("Profile ID: ")) fresh = true;
	}

	/**
	 * Disconnected (or quitting): save, and forget the profile until the next "Profile ID:" line, since Skyblocker
	 * keeps the old ID across connections (another account would get this one's data).
	 */
	public static void onDisconnect() {
		if (current != null) saveAll();
		current = null;
		fresh = false;
	}

	/** Every tick: switches the data when the profile changes. */
	public static void tick() {
		if (!fresh) return;
		String id = SkyblockerBridge.profileId();
		if (id == null || id.isEmpty()) return;
		if (id.equals(current)) {
			fresh = false;
			return;
		}
		id = id.replaceAll("[^A-Za-z0-9-]", "");
		if (id.isEmpty() || id.equals(current)) return;
		if (current != null) saveAll();
		current = id;
		fresh = false;
		migrateOldFiles();
		PlantTimers.reload();
		PlotInfo.load();
		Greenhouses.load();
		at.tpollheimer.greenhousetool.flow.FlowFollow.load();
		GreenhouseTool.LOGGER.info("Greenhouse data: profile {}", id);
	}

	static void saveAll() {
		PlantTimers.saveNow();
		PlotInfo.save();
		Greenhouses.save();
		at.tpollheimer.greenhousetool.flow.FlowFollow.save();
	}

	/** Files from before profiles go to the first profile seen (only if it has none yet). */
	private static void migrateOldFiles() {
		Path to = dir();
		try {
			for (String name : FILES) {
				Path old = GreenhouseTool.configDir().resolve(name);
				if (!Files.exists(old)) continue;
				Files.createDirectories(to);
				if (!Files.exists(to.resolve(name))) Files.move(old, to.resolve(name), StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Couldn't move old greenhouse data: {}", e.toString());
		}
	}
}
