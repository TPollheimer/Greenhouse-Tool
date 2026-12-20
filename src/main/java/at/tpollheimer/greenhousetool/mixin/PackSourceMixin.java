package at.tpollheimer.greenhousetool.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.resources.server.DownloadedPackSource;

import at.tpollheimer.greenhousetool.packs.KeepServerPacks;

/** Leaving the server (or a kick) unloads all server packs; with "keep server packs" on, they stay. */
@Mixin(DownloadedPackSource.class)
public abstract class PackSourceMixin {
	@Inject(method = "cleanupAfterDisconnect", at = @At("HEAD"), cancellable = true, require = 0)
	private void greenhouseTool$keepAfterDisconnect(CallbackInfo ci) {
		if (KeepServerPacks.enabled()) ci.cancel();
	}
}
