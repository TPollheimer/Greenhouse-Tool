package at.tpollheimer.greenhousetool.mixin;

import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.meme.GemstoneMeme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While the montage plays it gets the whole screen: no hotbar, chat, scoreboard or other mods' HUDs. */
@Mixin(Hud.class)
public class HudMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void greenhousetool$memeOnly(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
		if (GemstoneMeme.hidesHud()) {
			GemstoneMeme.render(new Gfx(graphics));
			ci.cancel();
		}
	}
}
