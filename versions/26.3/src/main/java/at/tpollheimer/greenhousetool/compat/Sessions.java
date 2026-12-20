package at.tpollheimer.greenhousetool.compat;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.services.FriendsService;
import com.mojang.authlib.services.MinecraftServicesDiscoveryService;
import com.mojang.authlib.services.ProfileResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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

import at.tpollheimer.greenhousetool.mixin.MinecraftAccessor;

/**
 * Swaps the signed-in account (Minecraft 26.3, authlib with MinecraftServicesDiscoveryService): builds the new user's
 * services off the render thread, then replaces them in {@link Minecraft} on it.
 */
public final class Sessions {
	private static final Logger LOGGER = LoggerFactory.getLogger("Greenhouse Tool");

	private Sessions() {
	}

	/** Call off the render thread. Completes on the render thread with the new name. */
	public static CompletableFuture<String> apply(String name, UUID uuid, String token, GameConfig launchConfig) {
		Minecraft mc = Minecraft.getInstance();
		if (launchConfig == null) throw new IllegalStateException("Game config wasn't captured at startup");
		User user = new User(name, uuid, token, Optional.empty(), Optional.empty());

		MinecraftServicesDiscoveryService auth = MinecraftServicesDiscoveryService.create(mc.getProxy(), true);
		Services services = Services.create(auth, mc.gameDirectory);
		ProfileResult profile = null;
		try {
			profile = services.sessionService().fetchProfile(uuid, true);
		} catch (Exception e) {
			LOGGER.warn("Couldn't fetch the profile of {}", name, e);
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
				LOGGER.info("Switched account to {}", name);
				done.complete(name);
			} catch (Throwable t) {
				done.completeExceptionally(t);
			}
		});
		return done;
	}
}
