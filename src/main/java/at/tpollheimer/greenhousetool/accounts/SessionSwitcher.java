package at.tpollheimer.greenhousetool.accounts;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.yggdrasil.FriendsService;
import com.mojang.authlib.yggdrasil.ProfileResult;
import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;

import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.gui.screens.social.RemoteFriendListUpdateHandler;
import net.minecraft.client.main.GameConfig;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.chat.report.ReportEnvironment;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;
import net.minecraft.client.telemetry.ClientTelemetryManager;
import net.minecraft.server.Services;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.mixin.MinecraftAccessor;

/**
 * Switches the signed-in Minecraft account without restarting: makes sure the account has a valid Minecraft token
 * (refreshing it through Microsoft when needed), then swaps the game's user and rebuilds the services tied to it
 * (session service, chat signing keys, friends, telemetry, reporting). Only works outside of a world or server.
 */
public final class SessionSwitcher {
	/** Set by MinecraftMixin when the game starts. */
	public static GameConfig launchConfig;
	/** The account Prism started the game with, kept so you can switch back to it this session. */
	private static User launchUser;
	public static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Greenhouse Tool accounts");
		t.setDaemon(true);
		return t;
	});

	private SessionSwitcher() {
	}

	public static void rememberLaunchUser() {
		if (launchUser == null) launchUser = Minecraft.getInstance().getUser();
	}

	public static User launchUser() {
		return launchUser;
	}

	public static boolean inWorld() {
		Minecraft mc = Minecraft.getInstance();
		return mc.level != null || mc.player != null || mc.getConnection() != null || mc.getSingleplayerServer() != null;
	}

	public static String clientId() {
		String id = ModConfig.get().msaClientId;
		return id == null || id.isBlank() ? PrismImport.PRISM_CLIENT_ID : id.strip();
	}

	/** Makes sure the account has a Minecraft token valid for at least 10 more minutes. Blocking. */
	public static AccountStore.Account freshen(AccountStore.Account account) throws Exception {
		if (account.accessToken != null && account.accessExpiresAt - System.currentTimeMillis() > 10 * 60_000) return account;
		if (account.refreshToken == null) throw new MicrosoftAuth.AuthException("This account's sign-in expired. Remove it and add it again.");
		String client = account.clientId == null ? clientId() : account.clientId;
		MicrosoftAuth.MsaTokens tokens = MicrosoftAuth.refresh(client, account.refreshToken);
		MicrosoftAuth.MinecraftLogin login = MicrosoftAuth.minecraftLogin(tokens.accessToken());
		account.refreshToken = tokens.refreshToken();
		account.clientId = client;
		account.accessToken = login.accessToken();
		account.accessExpiresAt = login.expiresAt();
		account.name = login.name();
		account.uuid = login.uuid().toString();
		AccountStore.put(account);
		return account;
	}

	/** Switches to a saved account. Completes on the render thread once the game uses the new account. */
	public static CompletableFuture<String> switchTo(AccountStore.Account account) {
		if (inWorld()) return CompletableFuture.failedFuture(new MicrosoftAuth.AuthException("Leave the world or server first."));
		return CompletableFuture.supplyAsync(() -> {
			try {
				AccountStore.Account fresh = freshen(account);
				fresh.lastUsed = System.currentTimeMillis();
				AccountStore.put(fresh);
				return apply(fresh.name, fresh.uuid(), fresh.accessToken);
			} catch (RuntimeException e) {
				throw e;
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		}, EXECUTOR).thenCompose(f -> f);
	}

	/** Switches back to the account the launcher started the game with (its token lasts about a day). */
	public static CompletableFuture<String> switchToLaunchUser() {
		if (launchUser == null) return CompletableFuture.failedFuture(new IllegalStateException("No launch account"));
		if (inWorld()) return CompletableFuture.failedFuture(new MicrosoftAuth.AuthException("Leave the world or server first."));
		User u = launchUser;
		return CompletableFuture.supplyAsync(() -> apply(u.getName(), u.getProfileId(), u.getAccessToken()), EXECUTOR).thenCompose(f -> f);
	}

	/** Builds the new services off-thread, then swaps them in on the render thread. */
	private static CompletableFuture<String> apply(String name, UUID uuid, String token) {
		Minecraft mc = Minecraft.getInstance();
		if (launchConfig == null) throw new IllegalStateException("Game config wasn't captured at startup");
		User user = new User(name, uuid, token, Optional.empty(), Optional.empty());

		YggdrasilAuthenticationService auth = new YggdrasilAuthenticationService(mc.getProxy());
		Services services = Services.create(auth, mc.gameDirectory);
		ProfileResult profile = null;
		try {
			profile = services.sessionService().fetchProfile(uuid, true);
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Couldn't fetch the profile of {}", name, e);
		}
		GameConfig config = new GameConfig(new GameConfig.UserData(user, mc.getProxy()), launchConfig.display, launchConfig.location, launchConfig.game, launchConfig.quickPlay);
		UserApiService api = MinecraftAccessor.ght$createUserApiService(auth, config);
		UserApiService.UserProperties properties;
		try {
			properties = api.fetchProperties();
		} catch (Throwable t) {
			properties = UserApiService.OFFLINE_PROPERTIES;
		}
		FriendsService friends = auth.createFriendsService(token);
		RemoteFriendListUpdateHandler friendList = new RemoteFriendListUpdateHandler(friends, mc);
		PlayerSocialManager social = new PlayerSocialManager(mc, api, friends, friendList);
		ClientTelemetryManager telemetry = new ClientTelemetryManager(mc, api, user);
		ProfileKeyPairManager keys = ProfileKeyPairManager.create(api, user, mc.gameDirectory.toPath());
		ReportingContext reporting = ReportingContext.create(ReportEnvironment.local(), api);

		CompletableFuture<ProfileResult> profileFuture = CompletableFuture.completedFuture(profile);
		CompletableFuture<UserApiService.UserProperties> propertiesFuture = CompletableFuture.completedFuture(properties);
		CompletableFuture<String> done = new CompletableFuture<>();
		mc.execute(() -> {
			try {
				MinecraftAccessor acc = (MinecraftAccessor) mc;
				acc.ght$setServices(services);
				acc.ght$setUser(user);
				acc.ght$setProfileFuture(profileFuture);
				acc.ght$setUserApiService(api);
				acc.ght$setUserPropertiesFuture(propertiesFuture);
				acc.ght$setPlayerSocialManager(social);
				RemoteFriendListUpdateHandler old = acc.ght$getRemoteFriendListUpdateHandler();
				if (old != null) old.close();
				acc.ght$setRemoteFriendListUpdateHandler(friendList);
				if (social.isFriendListEnabled()) friendList.start();
				acc.ght$setTelemetryManager(telemetry);
				acc.ght$setProfileKeyPairManager(keys);
				acc.ght$setReportingContext(reporting);
				mc.updateTitle();
				GreenhouseTool.LOGGER.info("Switched account to {}", name);
				done.complete(name);
			} catch (Throwable t) {
				done.completeExceptionally(t);
			}
		});
		return done;
	}
}
