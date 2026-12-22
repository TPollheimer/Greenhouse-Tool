package at.tpollheimer.greenhousetool.mixin;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.plants.BreakProtection;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Break protection while you keep the button held (starting to break is stopped through Fabric's attack event).
 * Holding back your own click: no packet is sent for it.
 */
@Mixin(MultiPlayerGameMode.class)
public class BreakMixin {
	@Inject(method = "continueDestroyBlock", at = @At("HEAD"), cancellable = true)
	private void greenhousetool$protect(BlockPos pos, Direction face, CallbackInfoReturnable<Boolean> cir) {
		if (GreenhouseTool.isSkyblockerLoaded() && BreakProtection.refuses(pos)) cir.setReturnValue(false);
	}
}
