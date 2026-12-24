package at.tpollheimer.greenhousetool.util;

import net.minecraft.client.Minecraft;

import at.tpollheimer.greenhousetool.config.ModConfig;

/**
 * Menus open with the cursor in the middle, even when you were still turning. When a menu frees the mouse, the game
 * puts the cursor in the middle, but mouse movement from just before (still on its way in) can land right after and
 * drag the cursor off somewhere. That movement comes in with the next frame's input, so until that frame is over
 * (about 7–17 ms at 144–60 FPS, never more than {@link #MAX_HOLD_MS}) movement is dropped and the cursor put back in
 * the middle (the game's own position and the real one). Only the moment a menu opens from playing: moving between
 * menus keeps the cursor where it was.
 */
public final class CursorCenter {
	/** Never longer than this, even if the game stalls right after the menu opens. */
	public static final long MAX_HOLD_MS = 50;
	/** Frames to hold: the rest of the one the menu opened in, and the next (its input brings the late movement). */
	static final int HOLD_FRAMES = 2;
	private static long holdUntil;
	private static int framesLeft;
	/** Frames seen (for the in-game test: proves the frame hook is in). */
	private static long frames;

	private CursorCenter() {
	}

	/** The mouse was just freed (a menu opened while playing). */
	public static void released(Minecraft mc) {
		if (!ModConfig.get().centerCursor) return;
		holdUntil = System.currentTimeMillis() + MAX_HOLD_MS;
		framesLeft = HOLD_FRAMES;
		recenter(mc);
	}

	/** Whether movement right now is late movement to drop. */
	public static boolean holding() {
		return framesLeft > 0 && ModConfig.get().centerCursor && System.currentTimeMillis() < holdUntil;
	}

	/** A new frame starts. */
	public static void frame() {
		frames++;
		if (framesLeft > 0) framesLeft--;
	}

	public static long framesSeen() {
		return frames;
	}

	/** Puts the real cursor in the middle of the window (again: after the window has really freed it). */
	public static void recenter(Minecraft mc) {
		var w = mc.getWindow();
		at.tpollheimer.greenhousetool.compat.Platform.warpCursor(w.getScreenWidth() / 2.0, w.getScreenHeight() / 2.0);
	}

	public static double centerX(Minecraft mc) {
		return mc.getWindow().getScreenWidth() / 2.0;
	}

	public static double centerY(Minecraft mc) {
		return mc.getWindow().getScreenHeight() / 2.0;
	}
}
