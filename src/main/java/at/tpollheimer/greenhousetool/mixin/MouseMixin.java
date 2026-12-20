package at.tpollheimer.greenhousetool.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import at.tpollheimer.greenhousetool.zoom.EtherwarpZoom;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Slower turning while the etherwarp zoom is in: lowers the mouse sensitivity the camera turn reads (the same spot Skyblocker's farming mouse lock uses). */
@Mixin(MouseHandler.class)
public class MouseMixin {
	@ModifyExpressionValue(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/OptionInstance;get()Ljava/lang/Object;", ordinal = 0))
	private Object greenhousetool$slowerWhileZoomed(Object original) {
		if (!(original instanceof Double sensitivity)) return original;
		return EtherwarpZoom.sensitivity(sensitivity);
	}
}
