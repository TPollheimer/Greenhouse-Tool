package at.tpollheimer.greenhousetool.accounts;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import at.tpollheimer.greenhousetool.GreenhouseTool;

/**
 * Saved accounts, in config/greenhouse-tool/accounts.dat, AES-GCM encrypted with a key derived from a random
 * per-install salt plus your OS user and computer name. That stops the file from working if it's copied to another
 * computer or uploaded by accident, but anything running as you on this computer could still read it, the same as
 * Prism's own accounts.json. Never share your config folder.
 */
public final class AccountStore {
	private static final Gson GSON = new Gson();
	private static final List<Account> ACCOUNTS = new ArrayList<>();
	private static boolean loaded;

	public static final class Account {
		public String uuid;
		public String name;
		/** Microsoft refresh token; lets us sign in again without asking. */
		public String refreshToken;
		/** The Microsoft app the refresh token belongs to. */
		public String clientId;
		/** Cached Minecraft access token and when it expires. */
		public String accessToken;
		public long accessExpiresAt;
		public long lastUsed;

		public UUID uuid() {
			return UUID.fromString(uuid);
		}
	}

	private AccountStore() {
	}

	public static synchronized List<Account> accounts() {
		if (!loaded) load();
		return new ArrayList<>(ACCOUNTS);
	}

	public static synchronized void put(Account account) {
		if (!loaded) load();
		ACCOUNTS.removeIf(a -> a.uuid.equalsIgnoreCase(account.uuid));
		ACCOUNTS.add(account);
		save();
	}

	public static synchronized void remove(String uuid) {
		if (!loaded) load();
		ACCOUNTS.removeIf(a -> a.uuid.equalsIgnoreCase(uuid));
		save();
	}

	private static Path file() {
		return GreenhouseTool.configDir().resolve("accounts.dat");
	}

	private static Path saltFile() {
		return GreenhouseTool.configDir().resolve("accounts.key");
	}

	private static synchronized void load() {
		loaded = true;
		ACCOUNTS.clear();
		try {
			if (!Files.exists(file())) return;
			byte[] all = Base64.getDecoder().decode(Files.readString(file()).strip());
			byte[] iv = java.util.Arrays.copyOfRange(all, 0, 12);
			Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
			cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, iv));
			String json = new String(cipher.doFinal(all, 12, all.length - 12), StandardCharsets.UTF_8);
			List<Account> list = GSON.fromJson(json, new TypeToken<List<Account>>() {}.getType());
			if (list != null) ACCOUNTS.addAll(list);
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Couldn't read saved accounts (moved to another computer or user?). Add them again.", e);
		}
	}

	private static synchronized void save() {
		try {
			Files.createDirectories(file().getParent());
			byte[] iv = new byte[12];
			new SecureRandom().nextBytes(iv);
			Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
			cipher.init(Cipher.ENCRYPT_MODE, key(), new GCMParameterSpec(128, iv));
			byte[] data = cipher.doFinal(GSON.toJson(ACCOUNTS).getBytes(StandardCharsets.UTF_8));
			byte[] all = new byte[iv.length + data.length];
			System.arraycopy(iv, 0, all, 0, iv.length);
			System.arraycopy(data, 0, all, iv.length, data.length);
			Files.writeString(file(), Base64.getEncoder().encodeToString(all));
			restrict(file());
		} catch (Exception e) {
			GreenhouseTool.LOGGER.error("Couldn't save accounts", e);
		}
	}

	private static SecretKeySpec key() throws Exception {
		Path salt = saltFile();
		if (!Files.exists(salt)) {
			byte[] bytes = new byte[32];
			new SecureRandom().nextBytes(bytes);
			Files.createDirectories(salt.getParent());
			Files.writeString(salt, Base64.getEncoder().encodeToString(bytes));
			restrict(salt);
		}
		String host = System.getenv("COMPUTERNAME");
		if (host == null) host = System.getenv("HOSTNAME");
		if (host == null) host = "";
		String material = Files.readString(salt).strip() + "|" + System.getProperty("user.name", "") + "|" + host.toLowerCase(Locale.ROOT) + "|" + System.getProperty("os.name", "");
		byte[] k = MessageDigest.getInstance("SHA-256").digest(material.getBytes(StandardCharsets.UTF_8));
		return new SecretKeySpec(k, "AES");
	}

	/** Owner-only permissions where the OS supports it. */
	private static void restrict(Path p) {
		try {
			Files.setPosixFilePermissions(p, PosixFilePermissions.fromString("rw-------"));
		} catch (Exception ignored) {
			// Windows: the file stays in your user profile
		}
	}
}
