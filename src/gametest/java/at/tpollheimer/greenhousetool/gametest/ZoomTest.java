package at.tpollheimer.greenhousetool.gametest;

import java.lang.reflect.Method;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import at.tpollheimer.greenhousetool.zoom.EtherwarpZoom;

/**
 * The etherwarp zoom next to the real Zoomify (loaded in these tests): Zoomify's zoom has to reach the camera, the
 * etherwarp zoom has to work on its own, and while Zoomify's key is held the etherwarp zoom stays out of it (field of
 * view and mouse). Measures the field of view the camera actually works out, with Zoomify's key held through real
 * key input.
 */
public class ZoomTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		check(FabricLoader.getInstance().isModLoaded("zoomify"), "Zoomify isn't loaded in the test client");
		KeyMapping zoomify = context.computeOnClient(mc -> {
			for (KeyMapping k : mc.options.keyMappings) if (k.getName().equals("zoomify.key.zoom")) return k;
			return null;
		});
		check(zoomify != null, "Zoomify's zoom key not found");

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			context.waitTicks(40);
			float base = fov(context);
			log("normal field of view: " + base);

			// 1. Zoomify alone
			context.getInput().holdKey(zoomify);
			context.waitTicks(60);
			float zoomed = fov(context);
			log("Zoomify held: " + zoomed);
			context.takeScreenshot("zoom-zoomify");
			check(zoomed < base * 0.7f, "Zoomify's zoom doesn't reach the camera: " + zoomed + " vs " + base);
			check(context.computeOnClient(mc -> EtherwarpZoom.yielding()), "the etherwarp zoom didn't notice Zoomify's key");
			context.getInput().releaseKey(zoomify);
			context.waitTicks(60);
			float back = fov(context);
			check(Math.abs(back - base) < 1f, "field of view didn't come back after Zoomify: " + back + " vs " + base);

			// 2. Etherwarp zoom alone
			context.runOnClient(mc -> EtherwarpZoom.setForTest(true));
			context.waitTicks(60);
			float ether = fov(context);
			log("etherwarp zoom: " + ether);
			context.takeScreenshot("zoom-etherwarp");
			check(ether < base * 0.9f, "the etherwarp zoom doesn't zoom: " + ether + " vs " + base);
			check(context.computeOnClient(mc -> (double) EtherwarpZoom.sensitivity(0.5)) < 0.5, "the etherwarp zoom doesn't slow the mouse");

			// 3. Both: Zoomify wins, the etherwarp zoom stays out (field of view and mouse)
			context.getInput().holdKey(zoomify);
			context.waitTicks(60);
			float both = fov(context);
			log("both: " + both);
			context.takeScreenshot("zoom-both");
			check(Math.abs(both - zoomed) < 1.5f, "with Zoomify held the etherwarp zoom still changes the view: " + both + " vs " + zoomed);
			check(context.computeOnClient(mc -> (double) EtherwarpZoom.sensitivity(0.5)) == 0.5, "the etherwarp zoom still slows the mouse under Zoomify");
			context.getInput().releaseKey(zoomify);
			context.runOnClient(mc -> EtherwarpZoom.setForTest(null));
			context.waitTicks(60);
			float end = fov(context);
			check(Math.abs(end - base) < 1f, "field of view didn't come back at the end: " + end + " vs " + base);
		}
	}

	/** The field of view the camera works out right now (what the world is drawn with). */
	private static float fov(ClientGameTestContext context) {
		return context.computeOnClient(mc -> {
			try {
				Camera camera = camera(mc);
				for (Method m : Camera.class.getDeclaredMethods()) {
					if (m.getName().equals("calculateFov") && m.getParameterCount() == 1) {
						m.setAccessible(true);
						return ((Number) m.invoke(camera, 1.0f)).floatValue();
					}
				}
				throw new AssertionError("Camera.calculateFov not found");
			} catch (ReflectiveOperationException e) {
				throw new AssertionError("Couldn't read the field of view", e);
			}
		});
	}

	/** The camera the world is drawn from, found by type (its getter's name differs between versions). */
	private static Camera camera(Minecraft mc) throws ReflectiveOperationException {
		for (Object owner : new Object[] {mc.gameRenderer, mc}) {
			for (Class<?> c = owner.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
				for (java.lang.reflect.Field f : c.getDeclaredFields()) {
					if (Camera.class.isAssignableFrom(f.getType()) && !java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
						f.setAccessible(true);
						Object v = f.get(owner);
						if (v != null) return (Camera) v;
					}
				}
			}
		}
		throw new AssertionError("No camera found");
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError("Zoom test: " + what);
	}

	private static void log(String s) {
		System.out.println("[ZoomTest] " + s);
	}
}
