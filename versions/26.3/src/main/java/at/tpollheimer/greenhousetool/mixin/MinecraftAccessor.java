package at.tpollheimer.greenhousetool.mixin;

import java.util.concurrent.CompletableFuture;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.services.MinecraftServicesDiscoveryService;
import com.mojang.authlib.services.ProfileResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.gui.screens.social.RemoteFriendListUpdateHandler;
import net.minecraft.client.main.GameConfig;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;
import net.minecraft.client.telemetry.ClientTelemetryManager;
import net.minecraft.server.Services;

/** Lets the account switcher replace the signed-in user and everything Minecraft builds from it at startup (26.3). */
@Mixin(Minecraft.class)
public interface MinecraftAccessor {
	@Accessor("services")
	@Mutable
	void ght$setServices(Services services);

	@Accessor("user")
	@Mutable
	void ght$setUser(User user);

	@Accessor("profileFuture")
	@Mutable
	void ght$setProfileFuture(CompletableFuture<ProfileResult> future);

	@Accessor("userApiService")
	@Mutable
	void ght$setUserApiService(UserApiService service);

	@Accessor("userPropertiesFuture")
	@Mutable
	void ght$setUserPropertiesFuture(CompletableFuture<UserApiService.UserProperties> future);

	@Accessor("remoteFriendListUpdateHandler")
	RemoteFriendListUpdateHandler ght$getRemoteFriendListUpdateHandler();

	@Accessor("remoteFriendListUpdateHandler")
	@Mutable
	void ght$setRemoteFriendListUpdateHandler(RemoteFriendListUpdateHandler handler);

	@Accessor("playerSocialManager")
	@Mutable
	void ght$setPlayerSocialManager(PlayerSocialManager manager);

	@Accessor("telemetryManager")
	@Mutable
	void ght$setTelemetryManager(ClientTelemetryManager manager);

	@Accessor("profileKeyPairManager")
	@Mutable
	void ght$setProfileKeyPairManager(ProfileKeyPairManager manager);

	@Accessor("reportingContext")
	@Mutable
	void ght$setReportingContext(ReportingContext context);

	@Invoker("createUserApiService")
	static UserApiService ght$createUserApiService(MinecraftServicesDiscoveryService service, GameConfig config) {
		throw new AssertionError();
	}
}
