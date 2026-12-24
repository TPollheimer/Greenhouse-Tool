package at.tpollheimer.greenhousetool.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.main.GameConfig;

import at.tpollheimer.greenhousetool.accounts.SessionSwitcher;

/** Keeps the launch config: a new user's services are built from a copy of it. */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	@Inject(method = "<init>", at = @At("RETURN"))
	private void ght$captureGameConfig(GameConfig config, CallbackInfo ci) {
		SessionSwitcher.launchConfig = config;
	}

	/** A new frame: the cursor fix counts frames, not time (see CursorCenter). */
	@Inject(method = "runTick", at = @At("HEAD"), require = 0)
	private void ght$frame(CallbackInfo ci) {
		at.tpollheimer.greenhousetool.util.CursorCenter.frame();
	}
}
