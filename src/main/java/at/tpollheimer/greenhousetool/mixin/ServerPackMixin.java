package at.tpollheimer.greenhousetool.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.ClientboundResourcePackPopPacket;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;

import at.tpollheimer.greenhousetool.packs.KeepServerPacks;

/** See {@link KeepServerPacks}. Both handlers run twice (network thread, then game thread); the first decides. */
@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class ServerPackMixin {
	@Shadow
	@Final
	protected Connection connection;

	@Inject(method = "handleResourcePackPush", at = @At("HEAD"), cancellable = true)
	private void greenhouseTool$skipReload(ClientboundResourcePackPushPacket packet, CallbackInfo ci) {
		if (!KeepServerPacks.alreadyLoaded(packet.id(), packet.url(), packet.hash())) return;
		// The pack is loaded: answer like Minecraft does after loading it, and skip the reload
		connection.send(new ServerboundResourcePackPacket(packet.id(), ServerboundResourcePackPacket.Action.ACCEPTED));
		connection.send(new ServerboundResourcePackPacket(packet.id(), ServerboundResourcePackPacket.Action.DOWNLOADED));
		connection.send(new ServerboundResourcePackPacket(packet.id(), ServerboundResourcePackPacket.Action.SUCCESSFULLY_LOADED));
		ci.cancel();
	}

	@Inject(method = "handleResourcePackPop", at = @At("HEAD"), cancellable = true)
	private void greenhouseTool$keepLoaded(ClientboundResourcePackPopPacket packet, CallbackInfo ci) {
		if (KeepServerPacks.enabled()) ci.cancel();
		else KeepServerPacks.forgetAll();
	}
}
