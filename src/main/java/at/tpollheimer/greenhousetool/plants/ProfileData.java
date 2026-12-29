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
	/** Skyblocker's ID and the Minecraft account when you last disconnected (Skyblocker keeps its ID across connections). */
	private static String idAtDisconnect;
	private static java.util.UUID accountAtDisconnect, account;
	/** When you got onto SkyBlock this connection, 0 if not yet. */
	private static long onSkyblockSince;
	/** Long enough on SkyBlock for Skyblocker to have asked for the ID itself (it does 8 s after joining). */
	static final long TRUST_AFTER_MS = 15_000;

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
		String id = SkyblockerBridge.profileId();
		idAtDisconnect = id == null || id.isEmpty() ? idAtDisconnect : id;
		accountAtDisconnect = account;
		current = null;
		fresh = false;
		onSkyblockSince = 0;
	}

	/**
	 * Whether Skyblocker's ID belongs to this connection. The "Profile ID:" line isn't always seen (Skyblocker hides
	 * the answer when it asked for the ID itself), so also: an ID different from the one at the last disconnect is
	 * new; the same one is trusted on the same Minecraft account once you've been on SkyBlock for a bit.
	 */
	public static boolean trusted(String id, boolean freshLine, String idBefore, java.util.UUID accountBefore, java.util.UUID accountNow, long onSkyblockFor) {
		if (freshLine || idBefore == null) return true;
		if (!id.equals(idBefore)) return true;
		return accountNow != null && accountNow.equals(accountBefore) && onSkyblockFor >= TRUST_AFTER_MS;
	}

	/** Every tick: switches the data when the profile changes. */
	public static void tick() {
		var mc = net.minecraft.client.Minecraft.getInstance();
		if (mc.player != null) account = mc.player.getUUID();
		long now = System.currentTimeMillis();
		if (mc.player != null && SkyblockerBridge.isOnSkyblock()) {
			if (onSkyblockSince == 0) onSkyblockSince = now;
		} else if (current == null) {
			onSkyblockSince = 0;
		}
		String raw = SkyblockerBridge.profileId();
		if (raw == null || raw.isEmpty()) return;
		String id = raw.replaceAll("[^A-Za-z0-9-]", "");
		if (id.isEmpty() || id.equals(current)) {
			fresh = false;
			return;
		}
		// Known this connection and the ID changed (profile switched): always this connection's
		if (current == null && !trusted(raw, fresh, idAtDisconnect, accountAtDisconnect, account, onSkyblockSince == 0 ? 0 : now - onSkyblockSince)) return;
		if (current != null) saveAll();
		current = id;
		fresh = false;
		migrateOldFiles();
		PlantTimers.reload();
		PlotInfo.load();
		PlantUses.load();
		Greenhouses.load();
		at.tpollheimer.greenhousetool.flow.FlowFollow.load();
		at.tpollheimer.greenhousetool.traps.Traps.load();
		GreenhouseTool.LOGGER.info("Greenhouse data: profile {}", id);
	}

	static void saveAll() {
		PlantTimers.saveNow();
		PlotInfo.save();
		PlantUses.save();
		Greenhouses.save();
		at.tpollheimer.greenhousetool.flow.FlowFollow.save();
		at.tpollheimer.greenhousetool.traps.Traps.save();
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
