package at.tpollheimer.greenhousetool.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import at.tpollheimer.greenhousetool.util.CursorCenter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;

/** Menus open with the cursor in the middle: see {@link CursorCenter}. */
@Mixin(MouseHandler.class)
public abstract class CursorMixin {
	@Shadow
	private double xpos;
	@Shadow
	private double ypos;
	@Shadow
	private boolean mouseGrabbed;
	@Shadow
	@Final
	private Minecraft minecraft;
	@Unique
	private boolean greenhousetool$wasGrabbed;

	@Inject(method = "releaseMouse", at = @At("HEAD"))
	private void greenhousetool$beforeRelease(CallbackInfo ci) {
		greenhousetool$wasGrabbed = mouseGrabbed;
	}

	@Inject(method = "releaseMouse", at = @At("RETURN"))
	private void greenhousetool$afterRelease(CallbackInfo ci) {
		if (greenhousetool$wasGrabbed && !mouseGrabbed) CursorCenter.released(minecraft);
	}

	/** Movement that lands right after a menu opened is from before it: keep the cursor in the middle. 26.3: onMove(window, x, y, dx, dy). */
	@Inject(method = "onMove(JDDDD)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void greenhousetool$dropLateMovement(long window, double x, double y, double dx, double dy, CallbackInfo ci) {
		greenhousetool$drop(ci);
	}

	/** The same on 26.2: onMove(window, x, y). */
	@Inject(method = "onMove(JDD)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void greenhousetool$dropLateMovementOld(long window, double x, double y, CallbackInfo ci) {
		greenhousetool$drop(ci);
	}

	@Unique
	private void greenhousetool$drop(CallbackInfo ci) {
		if (mouseGrabbed || !CursorCenter.holding()) return;
		xpos = CursorCenter.centerX(minecraft);
		ypos = CursorCenter.centerY(minecraft);
		CursorCenter.recenter(minecraft);
		ci.cancel();
	}
}
