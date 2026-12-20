package at.tpollheimer.greenhousetool.mixin;

import at.tpollheimer.greenhousetool.zoom.EtherwarpZoom;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Etherwarp zoom: narrows the world's field of view (not the hand's) while etherwarp is ready. */
@Mixin(Camera.class)
public class CameraMixin {
	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void greenhousetool$etherwarpZoom(float partialTick, CallbackInfoReturnable<Float> cir) {
		cir.setReturnValue(EtherwarpZoom.apply(cir.getReturnValue()));
	}
}
