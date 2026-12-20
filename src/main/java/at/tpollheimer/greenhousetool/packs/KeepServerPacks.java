package at.tpollheimer.greenhousetool.packs;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import at.tpollheimer.greenhousetool.config.ModConfig;

/**
 * Keeps server resource packs (like Hypixel's SkyBlock textures) loaded once they are, instead of unloading them when
 * you leave SkyBlock or get kicked and loading them again when you come back.
 * <ul>
 * <li>The server's "remove pack" and the cleanup on disconnect are ignored, so the pack stays active.</li>
 * <li>When the server sends a pack that is already loaded (same file hash, or same address if it gives none), the mod
 * answers exactly what Minecraft would after loading it (accepted, downloaded, loaded) without reloading. That's
 * true: the pack is loaded. Same three replies vanilla sends, nothing extra.</li>
 * </ul>
 */
public final class KeepServerPacks {
	/** Packs loaded this game session, by hash (or address). */
	private static final Set<String> LOADED = ConcurrentHashMap.newKeySet();

	private KeepServerPacks() {
	}

	public static boolean enabled() {
		return ModConfig.get().keepServerPacks;
	}

	private static String key(String url, String hash) {
		return hash != null && !hash.isBlank() ? "hash:" + hash.toLowerCase(java.util.Locale.ROOT) : "url:" + url;
	}

	/** Packs the server sent that haven't finished loading yet: id → key. */
	private static final java.util.Map<java.util.UUID, String> PENDING = new ConcurrentHashMap<>();

	/**
	 * Called for every pack the server sends. True if that exact pack is loaded right now, so it needs no reload.
	 * Otherwise it's loaded normally and remembered once Minecraft reports it loaded.
	 */
	public static boolean alreadyLoaded(java.util.UUID id, String url, String hash) {
		String key = key(url, hash);
		if (enabled() && LOADED.contains(key)) return true;
		PENDING.put(id, key);
		return false;
	}

	/** Every pack status Minecraft sends the server: remember the packs that really loaded. */
	public static void onStatus(java.util.UUID id, String action) {
		switch (action) {
			case "SUCCESSFULLY_LOADED" -> {
				String key = PENDING.remove(id);
				if (key != null) LOADED.add(key);
			}
			case "DECLINED", "FAILED_DOWNLOAD", "INVALID_URL", "FAILED_RELOAD", "DISCARDED" -> {
				String key = PENDING.remove(id);
				if (key != null) LOADED.remove(key);
			}
			default -> {
				// ACCEPTED, DOWNLOADED: still loading
			}
		}
	}

	/** Unloaded for real (option off, or Minecraft dropped it): load normally next time. */
	public static void forgetAll() {
		LOADED.clear();
		PENDING.clear();
	}

	public static int loadedCount() {
		return LOADED.size();
	}
}
