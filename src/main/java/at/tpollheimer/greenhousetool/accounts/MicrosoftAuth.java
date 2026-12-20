package at.tpollheimer.greenhousetool.accounts;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.StringJoiner;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Microsoft -> Xbox Live -> Minecraft sign-in, the same chain Prism Launcher uses:
 * <ol>
 *   <li>Microsoft device code (you enter a code at microsoft.com/link), or a saved refresh token</li>
 *   <li>Xbox Live user token, then an XSTS token for {@code rp://api.minecraftservices.com/}</li>
 *   <li>{@code api.minecraftservices.com/launcher/login} for the Minecraft access token (valid ~24 h)</li>
 *   <li>{@code /minecraft/profile} for the name and UUID (fails if the account doesn't own Java Edition)</li>
 * </ol>
 * All calls block; run them off the render thread.
 */
public final class MicrosoftAuth {
	private static final String SCOPE = "XboxLive.SignIn XboxLive.offline_access";
	private static final String MS = "https://login.microsoftonline.com/consumers/oauth2/v2.0/";
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();

	private MicrosoftAuth() {
	}

	public static class AuthException extends Exception {
		public AuthException(String message) {
			super(message);
		}
	}

	public record DeviceCode(String userCode, String deviceCode, String verificationUri, int intervalSeconds, long expiresAt) {
	}

	public record MsaTokens(String accessToken, String refreshToken) {
	}

	public record MinecraftLogin(String accessToken, long expiresAt, UUID uuid, String name) {
	}

	// ---- Microsoft ---------------------------------------------------------------------------------------------

	public static DeviceCode requestDeviceCode(String clientId) throws Exception {
		JsonObject o = postForm(MS + "devicecode", Map.of("client_id", clientId, "scope", SCOPE));
		if (o.has("error")) throw new AuthException(describe(o));
		return new DeviceCode(o.get("user_code").getAsString(), o.get("device_code").getAsString(), o.get("verification_uri").getAsString(),
				o.has("interval") ? Math.max(1, o.get("interval").getAsInt()) : 5,
				System.currentTimeMillis() + o.get("expires_in").getAsLong() * 1000);
	}

	/** Polls until the user has signed in. Returns null if cancelled. */
	public static MsaTokens pollDeviceCode(String clientId, DeviceCode code, java.util.function.BooleanSupplier cancelled) throws Exception {
		int interval = code.intervalSeconds();
		while (!cancelled.getAsBoolean()) {
			if (System.currentTimeMillis() > code.expiresAt()) throw new AuthException("The code expired. Start the sign-in again.");
			Thread.sleep(interval * 1000L);
			if (cancelled.getAsBoolean()) return null;
			JsonObject o = postForm(MS + "token", Map.of(
					"client_id", clientId,
					"grant_type", "urn:ietf:params:oauth:grant-type:device_code",
					"device_code", code.deviceCode()));
			String error = o.has("error") ? o.get("error").getAsString() : null;
			if (error == null) return tokens(o, null);
			switch (error) {
				case "authorization_pending" -> {
				}
				case "slow_down" -> interval += 5;
				case "authorization_declined" -> throw new AuthException("Sign-in was declined.");
				case "expired_token" -> throw new AuthException("The code expired. Start the sign-in again.");
				default -> throw new AuthException(describe(o));
			}
		}
		return null;
	}

	public static MsaTokens refresh(String clientId, String refreshToken) throws Exception {
		JsonObject o = postForm(MS + "token", Map.of(
				"client_id", clientId,
				"grant_type", "refresh_token",
				"refresh_token", refreshToken,
				"scope", SCOPE));
		if (o.has("error")) throw new AuthException("Microsoft didn't accept the saved sign-in (" + describe(o) + "). Remove the account and add it again.");
		return tokens(o, refreshToken);
	}

	private static MsaTokens tokens(JsonObject o, String oldRefresh) {
		String refresh = o.has("refresh_token") ? o.get("refresh_token").getAsString() : oldRefresh;
		return new MsaTokens(o.get("access_token").getAsString(), refresh);
	}

	// ---- Xbox Live + Minecraft ---------------------------------------------------------------------------------

	public static MinecraftLogin minecraftLogin(String msaAccessToken) throws Exception {
		// Xbox Live user token
		JsonObject xblBody = new JsonObject();
		JsonObject xblProps = new JsonObject();
		xblProps.addProperty("AuthMethod", "RPS");
		xblProps.addProperty("SiteName", "user.auth.xboxlive.com");
		xblProps.addProperty("RpsTicket", "d=" + msaAccessToken);
		xblBody.add("Properties", xblProps);
		xblBody.addProperty("RelyingParty", "http://auth.xboxlive.com");
		xblBody.addProperty("TokenType", "JWT");
		JsonObject xbl = postJson("https://user.auth.xboxlive.com/user/authenticate", xblBody, true);
		if (!xbl.has("Token")) throw new AuthException("Xbox Live sign-in failed.");
		String xblToken = xbl.get("Token").getAsString();

		// XSTS token for Minecraft services
		JsonObject xstsBody = new JsonObject();
		JsonObject xstsProps = new JsonObject();
		xstsProps.addProperty("SandboxId", "RETAIL");
		JsonArray userTokens = new JsonArray();
		userTokens.add(xblToken);
		xstsProps.add("UserTokens", userTokens);
		xstsBody.add("Properties", xstsProps);
		xstsBody.addProperty("RelyingParty", "rp://api.minecraftservices.com/");
		xstsBody.addProperty("TokenType", "JWT");
		JsonObject xsts = postJson("https://xsts.auth.xboxlive.com/xsts/authorize", xstsBody, true);
		if (xsts.has("XErr")) throw new AuthException(xstsError(xsts.get("XErr").getAsLong()));
		if (!xsts.has("Token")) throw new AuthException("Xbox Live authorization failed.");
		String xstsToken = xsts.get("Token").getAsString();
		String uhs = xsts.getAsJsonObject("DisplayClaims").getAsJsonArray("xui").get(0).getAsJsonObject().get("uhs").getAsString();

		// Minecraft access token
		JsonObject mcBody = new JsonObject();
		mcBody.addProperty("xtoken", "XBL3.0 x=" + uhs + ";" + xstsToken);
		mcBody.addProperty("platform", "PC_LAUNCHER");
		JsonObject mc = postJson("https://api.minecraftservices.com/launcher/login", mcBody, false);
		if (!mc.has("access_token")) throw new AuthException("Minecraft sign-in failed" + (mc.has("errorMessage") ? ": " + mc.get("errorMessage").getAsString() : "."));
		String mcToken = mc.get("access_token").getAsString();
		long expiresAt = System.currentTimeMillis() + (mc.has("expires_in") ? mc.get("expires_in").getAsLong() : 86_400) * 1000;

		// Profile
		HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.minecraftservices.com/minecraft/profile"))
				.timeout(Duration.ofSeconds(20)).header("Authorization", "Bearer " + mcToken).GET().build();
		HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
		if (res.statusCode() == 404) throw new AuthException("This Microsoft account doesn't own Minecraft: Java Edition.");
		if (res.statusCode() != 200) throw new AuthException("Couldn't read the Minecraft profile (HTTP " + res.statusCode() + ").");
		JsonObject profile = JsonParser.parseString(res.body()).getAsJsonObject();
		return new MinecraftLogin(mcToken, expiresAt, undashed(profile.get("id").getAsString()), profile.get("name").getAsString());
	}

	public static UUID undashed(String id) {
		String s = id.replace("-", "");
		return UUID.fromString(s.substring(0, 8) + "-" + s.substring(8, 12) + "-" + s.substring(12, 16) + "-" + s.substring(16, 20) + "-" + s.substring(20));
	}

	private static String xstsError(long code) {
		if (code == 2148916233L) return "This Microsoft account has no Xbox profile yet. Sign in once at minecraft.net, then try again.";
		if (code == 2148916235L) return "Xbox Live isn't available in this account's country.";
		if (code == 2148916236L || code == 2148916237L) return "This account needs adult verification on xbox.com first.";
		if (code == 2148916238L) return "This is a child account: an adult has to add it to a Microsoft family first.";
		return "Xbox Live refused the sign-in (error " + code + ").";
	}

	private static String describe(JsonObject o) {
		if (o.has("error_description")) {
			String d = o.get("error_description").getAsString();
			int cut = d.indexOf("\r\n");
			return cut > 0 ? d.substring(0, cut) : d;
		}
		return o.has("error") ? o.get("error").getAsString() : "unknown error";
	}

	// ---- HTTP --------------------------------------------------------------------------------------------------

	private static JsonObject postForm(String url, Map<String, String> fields) throws Exception {
		StringJoiner body = new StringJoiner("&");
		fields.forEach((k, v) -> body.add(URLEncoder.encode(k, StandardCharsets.UTF_8) + "=" + URLEncoder.encode(v, StandardCharsets.UTF_8)));
		HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
				.header("Content-Type", "application/x-www-form-urlencoded").header("Accept", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
		return parse(HTTP.send(req, HttpResponse.BodyHandlers.ofString()));
	}

	private static JsonObject postJson(String url, JsonObject body, boolean xbox) throws Exception {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
				.header("Content-Type", "application/json").header("Accept", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body.toString()));
		if (xbox) b.header("x-xbl-contract-version", "1");
		return parse(HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString()));
	}

	private static JsonObject parse(HttpResponse<String> res) throws AuthException {
		String text = res.body();
		if (text == null || text.isBlank()) {
			if (res.statusCode() >= 400) throw new AuthException("Sign-in server answered HTTP " + res.statusCode() + ".");
			return new JsonObject();
		}
		try {
			return JsonParser.parseString(text).getAsJsonObject();
		} catch (Exception e) {
			throw new AuthException("Unexpected answer from the sign-in server (HTTP " + res.statusCode() + ").");
		}
	}
}
