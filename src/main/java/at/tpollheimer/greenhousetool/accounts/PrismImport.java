package at.tpollheimer.greenhousetool.accounts;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;

/**
 * Reads the Microsoft accounts you already signed in to in Prism Launcher ({@code accounts.json} in Prism's data
 * folder), so you don't have to sign in to each one again. Only reads the file; never changes it.
 */
public final class PrismImport {
	/** Prism Launcher's Microsoft app id: used when an account doesn't say which app it signed in with. */
	public static final String PRISM_CLIENT_ID = "c36a9fb6-4f2a-41ff-90bd-ae7cc92031eb";

	private PrismImport() {
	}

	public record Found(Path file, List<AccountStore.Account> accounts) {
	}

	public static Found find() throws Exception {
		for (Path candidate : candidates()) {
			if (Files.isRegularFile(candidate)) return new Found(candidate, read(candidate));
		}
		return null;
	}

	private static Set<Path> candidates() {
		Set<Path> out = new LinkedHashSet<>();
		// Prism runs the game from <prism>/instances/<instance>/minecraft (or .minecraft)
		Path dir = Minecraft.getInstance().gameDirectory.toPath().toAbsolutePath();
		for (int i = 0; i < 5 && dir != null; i++) {
			out.add(dir.resolve("accounts.json"));
			dir = dir.getParent();
		}
		String home = System.getProperty("user.home", "");
		String appData = System.getenv("APPDATA");
		if (appData != null) out.add(Path.of(appData, "PrismLauncher", "accounts.json"));
		out.add(Path.of(home, "Library", "Application Support", "PrismLauncher", "accounts.json"));
		String xdg = System.getenv("XDG_DATA_HOME");
		out.add((xdg != null ? Path.of(xdg) : Path.of(home, ".local", "share")).resolve("PrismLauncher").resolve("accounts.json"));
		out.add(Path.of(home, ".var", "app", "org.prismlauncher.PrismLauncher", "data", "PrismLauncher", "accounts.json"));
		return out;
	}

	private static List<AccountStore.Account> read(Path file) throws Exception {
		List<AccountStore.Account> out = new ArrayList<>();
		JsonObject root;
		try (Reader r = Files.newBufferedReader(file)) {
			root = JsonParser.parseReader(r).getAsJsonObject();
		}
		if (!root.has("accounts") || !root.get("accounts").isJsonArray()) return out;
		for (JsonElement e : root.getAsJsonArray("accounts")) {
			if (!e.isJsonObject()) continue;
			JsonObject a = e.getAsJsonObject();
			if (!"MSA".equals(str(a, "type"))) continue;
			JsonObject profile = obj(a, "profile");
			JsonObject msa = obj(a, "msa");
			if (profile == null || msa == null || str(profile, "id") == null || str(msa, "refresh_token") == null) continue;
			AccountStore.Account acc = new AccountStore.Account();
			acc.uuid = MicrosoftAuth.undashed(str(profile, "id")).toString();
			acc.name = str(profile, "name");
			acc.refreshToken = str(msa, "refresh_token");
			acc.clientId = str(a, "msa-client-id") != null ? str(a, "msa-client-id") : PRISM_CLIENT_ID;
			JsonObject ygg = obj(a, "ygg");
			if (ygg != null && str(ygg, "token") != null && ygg.has("exp")) {
				acc.accessToken = str(ygg, "token");
				acc.accessExpiresAt = ygg.get("exp").getAsLong() * 1000;
			}
			out.add(acc);
		}
		return out;
	}

	private static JsonObject obj(JsonObject o, String key) {
		return o.has(key) && o.get(key).isJsonObject() ? o.getAsJsonObject(key) : null;
	}

	private static String str(JsonObject o, String key) {
		return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : null;
	}
}
