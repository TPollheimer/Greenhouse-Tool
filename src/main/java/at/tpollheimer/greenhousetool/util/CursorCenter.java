package at.tpollheimer.greenhousetool.util;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.Minecraft;

import at.tpollheimer.greenhousetool.config.ModConfig;

/**
 * Menus open with the cursor in the middle, even when you were still turning. When a menu frees the mouse, the game
 * puts the cursor in the middle, but mouse movement from just before (still on its way in) can land right after and
 * drag the cursor off somewhere. For a short moment after the mouse is freed, such movement is dropped and the cursor
 * put back in the middle (the game's own position and the real one). Only the moment a menu opens from playing:
 * moving between menus keeps the cursor where it was.
 */
public final class CursorCenter {
	/** How long after the mouse is freed late movement is held off. */
	public static final long HOLD_MS = 150;
	private static long holdUntil;

	private CursorCenter() {
	}

	/** The mouse was just freed (a menu opened while playing). */
	public static void released(Minecraft mc) {
		if (!ModConfig.get().centerCursor) return;
		holdUntil = System.currentTimeMillis() + HOLD_MS;
		recenter(mc);
	}

	/** Whether movement right now is late movement to drop. */
	public static boolean holding() {
		return ModConfig.get().centerCursor && System.currentTimeMillis() < holdUntil;
	}

	/** Puts the real cursor in the middle of the window (again: after the window has really freed it). */
	public static void recenter(Minecraft mc) {
		var w = mc.getWindow();
		GLFW.glfwSetCursorPos(w.handle(), w.getScreenWidth() / 2.0, w.getScreenHeight() / 2.0);
	}

	public static double centerX(Minecraft mc) {
		return mc.getWindow().getScreenWidth() / 2.0;
	}

	public static double centerY(Minecraft mc) {
		return mc.getWindow().getScreenHeight() / 2.0;
	}
}
