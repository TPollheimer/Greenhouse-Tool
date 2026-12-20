package at.tpollheimer.greenhousetool.mixin;

import java.util.UUID;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;

import at.tpollheimer.greenhousetool.packs.KeepServerPacks;

/** Sees every pack status Minecraft reports to the server, so only packs that really loaded count as loaded. */
@Mixin(ServerboundResourcePackPacket.class)
public abstract class PackStatusMixin {
	@Inject(method = "<init>(Ljava/util/UUID;Lnet/minecraft/network/protocol/common/ServerboundResourcePackPacket$Action;)V", at = @At("RETURN"))
	private void greenhouseTool$status(UUID id, ServerboundResourcePackPacket.Action action, CallbackInfo ci) {
		KeepServerPacks.onStatus(id, action.name());
	}
}
