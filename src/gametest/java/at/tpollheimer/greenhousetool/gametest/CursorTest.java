package at.tpollheimer.greenhousetool.gametest;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

import at.tpollheimer.greenhousetool.config.ModConfig;

/**
 * The cursor when a menu opens while the mouse is still moving. Opens the inventory from playing (mouse captured),
 * then hands the game one more movement event from before, the kind that is still on its way in when you open a menu
 * mid-flick. First without the fix (does the cursor get dragged off? that's the bug), then with it (it has to stay in
 * the middle). Then checks the mouse works normally right after, and that moving between menus keeps the cursor.
 */
public class CursorTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			context.waitTicks(20);
			boolean before = context.computeOnClient(mc -> ModConfig.get().centerCursor);

			// 1. Without the fix
			context.runOnClient(mc -> ModConfig.get().centerCursor = false);
			double[] off = context.computeOnClient(CursorTest::openWhileMoving);
			log("without the fix: cursor " + fmt(off) + " from the middle");
			boolean reproduced = Math.hypot(off[0], off[1]) > 50;
			log(reproduced ? "REPRODUCED: late movement drags the cursor off when a menu opens" : "not reproduced");
			context.takeScreenshot("cursor-without-fix");
			context.runOnClient(mc -> at.tpollheimer.greenhousetool.compat.Platform.setScreen(null));
			context.waitTicks(10);

			// 2. With the fix
			context.runOnClient(mc -> ModConfig.get().centerCursor = true);
			double[] on = context.computeOnClient(CursorTest::openWhileMoving);
			log("with the fix: cursor " + fmt(on) + " from the middle");
			check(Math.hypot(on[0], on[1]) < 1, "with the fix the cursor still moved off: " + fmt(on));
			double[] real = context.computeOnClient(CursorTest::realCursorFromCenter);
			if (real == null) log("real cursor: not readable here (no GLFW on this version)");
			else {
				log("real (GLFW) cursor " + fmt(real) + " from the middle");
				check(Math.hypot(real[0], real[1]) < 2, "the real cursor isn't in the middle: " + fmt(real));
			}
			context.takeScreenshot("cursor-with-fix");

			// 3. Right after, the mouse works normally
			context.waitTicks(2); // 100 ms: past the next frame and the 50 ms cap
			double[] center = context.computeOnClient(mc -> new double[] {mc.getWindow().getScreenWidth() / 2.0, mc.getWindow().getScreenHeight() / 2.0});
			context.getInput().setCursorPos(center[0] + 120, center[1] + 40);
			double[] moved = context.computeOnClient(CursorTest::fromCenter);
			check(Math.abs(moved[0] - 120) < 1 && Math.abs(moved[1] - 40) < 1, "the mouse doesn't move normally after the menu opened: " + fmt(moved));

			// 3b. The frame hook is in (the pause ends after the next frame, not only at the 50 ms cap)
			long f0 = context.computeOnClient(mc -> at.tpollheimer.greenhousetool.util.CursorCenter.framesSeen());
			context.waitTicks(2);
			long f1 = context.computeOnClient(mc -> at.tpollheimer.greenhousetool.util.CursorCenter.framesSeen());
			log("frames counted over 2 ticks: " + (f1 - f0));
			check(f1 - f0 >= 1, "the frame hook isn't running");
			context.runOnClient(mc -> at.tpollheimer.greenhousetool.compat.Platform.setScreen(null));
			context.waitTicks(3);

			// 3c. Many opens in a row, each with a burst of late movement of random size and direction
			java.util.Random rnd = new java.util.Random(1224);
			double worst = 0;
			for (int run = 0; run < 20; run++) {
				int burst = 1 + rnd.nextInt(5);
				double[][] moves = new double[burst][];
				for (int i = 0; i < burst; i++) moves[i] = new double[] {rnd.nextDouble() * center[0] * 2, rnd.nextDouble() * center[1] * 2};
				double[] landed = context.computeOnClient(mc -> openWithBurst(mc, moves));
				worst = Math.max(worst, Math.hypot(landed[0], landed[1]));
				context.runOnClient(mc -> at.tpollheimer.greenhousetool.compat.Platform.setScreen(null));
				context.waitTicks(1);
			}
			log("20 opens with bursts of late movement: worst " + String.format(java.util.Locale.ROOT, "%.1f", worst) + " px from the middle");
			check(worst < 1, "a menu opened off-centre: " + worst + " px");

			// 3d. Moving on right after: smooth from the middle, never a jump bigger than the step
			context.computeOnClient(mc -> openWithBurst(mc, new double[][] {{5, 5}}));
			context.waitTicks(2);
			double biggest = 0;
			double[] prev = context.computeOnClient(CursorTest::fromCenter);
			for (int i = 1; i <= 15; i++) {
				context.getInput().setCursorPos(center[0] + i * 3, center[1] + i * 2);
				double[] now = context.computeOnClient(CursorTest::fromCenter);
				biggest = Math.max(biggest, Math.hypot(now[0] - prev[0], now[1] - prev[1]));
				prev = now;
			}
			log("moving on after the menu opened: biggest step " + String.format(java.util.Locale.ROOT, "%.1f", biggest) + " px (each move is 3.6 px)");
			check(biggest < 4, "the cursor jumped after the menu opened: " + biggest + " px");

			// 3e. Close and reopen at once: still in the middle
			context.runOnClient(mc -> at.tpollheimer.greenhousetool.compat.Platform.setScreen(null));
			double[] reopened = context.computeOnClient(mc -> openWithBurst(mc, new double[][] {{10, 10}, {900, 500}}));
			log("closed and reopened at once: " + fmt(reopened));
			check(Math.hypot(reopened[0], reopened[1]) < 1, "reopening at once put the cursor off-centre: " + fmt(reopened));
			context.waitTicks(2);

			// 4. Moving from one menu to another keeps the cursor where it is
			context.runOnClient(mc -> at.tpollheimer.greenhousetool.compat.Platform.setScreen(new InventoryScreen(mc.player)));
			context.getInput().setCursorPos(center[0] + 60, center[1] + 30);
			double[] kept = context.computeOnClient(CursorTest::fromCenter);
			check(Math.abs(kept[0] - 60) < 1 && Math.abs(kept[1] - 30) < 1, "moving between menus doesn't keep the cursor: " + fmt(kept));

			context.runOnClient(mc -> {
				at.tpollheimer.greenhousetool.compat.Platform.setScreen(null);
				ModConfig.get().centerCursor = before;
			});
			context.waitTicks(5);
		}
	}

	/**
	 * Opens the inventory from playing (the mouse captured) and then delivers a movement event from before: one that
	 * would put the cursor near the top-left corner. Returns where the game's cursor ends up, from the middle.
	 */
	private static double[] openWhileMoving(Minecraft mc) {
		try {
			MouseHandler mouse = mc.mouseHandler;
			Field grabbed = MouseHandler.class.getDeclaredField("mouseGrabbed");
			grabbed.setAccessible(true);
			grabbed.setBoolean(mouse, true); // as when playing (the test window may not have focus to really capture it)
			at.tpollheimer.greenhousetool.compat.Platform.setScreen(new InventoryScreen(mc.player));
			double cx = mc.getWindow().getScreenWidth() / 2.0, cy = mc.getWindow().getScreenHeight() / 2.0;
			Method onMove = null;
			for (Method m : MouseHandler.class.getDeclaredMethods()) if (m.getName().equals("onMove") && (m.getParameterCount() == 5 || m.getParameterCount() == 3)) onMove = m;
			if (onMove == null) throw new AssertionError("MouseHandler.onMove not found");
			onMove.setAccessible(true);
			// 26.3: (window, x, y, dx, dy); 26.2: (window, x, y)
			if (onMove.getParameterCount() == 5) onMove.invoke(mouse, mc.getWindow().handle(), 20.0, 15.0, 20.0 - cx, 15.0 - cy);
			else onMove.invoke(mouse, mc.getWindow().handle(), 20.0, 15.0);
			return fromCenter(mc);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Cursor test setup failed", e);
		}
	}

	/** Opens the inventory from playing, then delivers these late movements (absolute positions). */
	private static double[] openWithBurst(Minecraft mc, double[][] moves) {
		try {
			MouseHandler mouse = mc.mouseHandler;
			Field grabbed = MouseHandler.class.getDeclaredField("mouseGrabbed");
			grabbed.setAccessible(true);
			grabbed.setBoolean(mouse, true);
			at.tpollheimer.greenhousetool.compat.Platform.setScreen(new InventoryScreen(mc.player));
			Method onMove = null;
			for (Method m : MouseHandler.class.getDeclaredMethods()) if (m.getName().equals("onMove") && (m.getParameterCount() == 5 || m.getParameterCount() == 3)) onMove = m;
			onMove.setAccessible(true);
			for (double[] p : moves) {
				Field x = MouseHandler.class.getDeclaredField("xpos"), y = MouseHandler.class.getDeclaredField("ypos");
				x.setAccessible(true);
				y.setAccessible(true);
				if (onMove.getParameterCount() == 5) onMove.invoke(mouse, mc.getWindow().handle(), p[0], p[1], p[0] - x.getDouble(mouse), p[1] - y.getDouble(mouse));
				else onMove.invoke(mouse, mc.getWindow().handle(), p[0], p[1]);
			}
			return fromCenter(mc);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Cursor test setup failed", e);
		}
	}

	private static double[] fromCenter(Minecraft mc) {
		try {
			Field x = MouseHandler.class.getDeclaredField("xpos"), y = MouseHandler.class.getDeclaredField("ypos");
			x.setAccessible(true);
			y.setAccessible(true);
			return new double[] {x.getDouble(mc.mouseHandler) - mc.getWindow().getScreenWidth() / 2.0, y.getDouble(mc.mouseHandler) - mc.getWindow().getScreenHeight() / 2.0};
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	/** The system cursor from the middle (GLFW, 26.2), or null where there's no GLFW (26.3 uses SDL3). */
	private static double[] realCursorFromCenter(Minecraft mc) {
		try {
			Class<?> glfw = Class.forName("org.lwjgl.glfw.GLFW");
			double[] x = new double[1], y = new double[1];
			glfw.getMethod("glfwGetCursorPos", long.class, double[].class, double[].class).invoke(null, mc.getWindow().handle(), x, y);
			return new double[] {x[0] - mc.getWindow().getScreenWidth() / 2.0, y[0] - mc.getWindow().getScreenHeight() / 2.0};
		} catch (ReflectiveOperationException | LinkageError e) {
			return null;
		}
	}

	private static String fmt(double[] v) {
		return String.format(java.util.Locale.ROOT, "(%.0f, %.0f)", v[0], v[1]);
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError("Cursor test: " + what);
	}

	private static void log(String s) {
		System.out.println("[CursorTest] " + s);
	}
}
