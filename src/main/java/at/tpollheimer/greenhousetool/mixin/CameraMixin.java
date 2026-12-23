package at.tpollheimer.greenhousetool.mixin;

import at.tpollheimer.greenhousetool.zoom.EtherwarpZoom;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Etherwarp zoom: narrows the world's field of view (not the hand's) while etherwarp is ready. A return-value
 * modifier, not a cancelling inject, so it stacks with other zoom mods (Zoomify uses the same kind on this method):
 * a cancelling inject at RETURN would hand back its own value and drop their zoom.
 */
@Mixin(Camera.class)
public class CameraMixin {
	@ModifyReturnValue(method = "calculateFov", at = @At("RETURN"))
	private float greenhousetool$etherwarpZoom(float fov) {
		return EtherwarpZoom.apply(fov);
	}
}
