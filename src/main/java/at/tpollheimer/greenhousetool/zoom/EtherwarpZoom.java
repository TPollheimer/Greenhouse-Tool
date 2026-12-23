package at.tpollheimer.greenhousetool.zoom;

import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/**
 * Zooms in while etherwarp is ready: sneaking with an Aspect of the End/Void that has the Etherwarp Merger, or the
 * Etherwarp Conduit. Only the field of view changes on this client; nothing is sent to the server.
 * <p>
 * The held item is checked once per tick (cheap), the zoom itself is eased every frame from real time, so it is
 * equally smooth at 30 or 300 fps and costs a few multiplications per frame.
 */
public final class EtherwarpZoom {
	private static volatile boolean ready;
	private static float progress;
	private static long lastNanos;
	/** For tests: forces "etherwarp ready" on or off; null = read the game. */
	private static Boolean forced;
	/** Other mods' zoom keys (Zoomify, Ok Zoomer, Logical Zoom… all default to C), found once the key list exists. */
	private static net.minecraft.client.KeyMapping[] otherZooms;
	/** Another zoom is in use: this one stays out entirely (field of view and mouse), so the two don't fight. */
	private static volatile boolean yielding;

	private EtherwarpZoom() {
	}

	public static void tick() {
		if (forced != null) {
			ready = forced;
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		ModConfig cfg = ModConfig.get();
		yielding = otherZoomHeld(mc);
		if (yielding) {
			ready = false;
			progress = 0;
			return;
		}
		// Cheapest checks first: most ticks end at "not sneaking"
		boolean armed = cfg.etherZoom && mc.player != null && mc.level != null && mc.player.isShiftKeyDown()
				&& isEtherwarpItem(mc.player.getMainHandItem()) && SkyblockerBridge.isOnSkyblock();
		ready = armed && farEnough(mc, cfg.etherZoomMinDistance, ready);
	}

	/**
	 * Only for far targets: the block you aim at is at least {@code min} blocks away (or none within etherwarp range).
	 * Once zoomed, it stays in until 1 block closer than that, so it doesn't flicker at the edge.
	 */
	private static boolean farEnough(Minecraft mc, int min, boolean zoomed) {
		if (min <= 0) return true;
		net.minecraft.world.phys.Vec3 eye = mc.player.getEyePosition();
		net.minecraft.world.phys.Vec3 to = eye.add(mc.player.getViewVector(1f).scale(64));
		var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, to, net.minecraft.world.level.ClipContext.Block.OUTLINE,
				net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
		if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) return true;
		double d = hit.getLocation().distanceTo(eye);
		return d >= (zoomed ? min - 1 : min);
	}

	/** Whether a key of another mod with "zoom" in its name is held down. */
	private static boolean otherZoomHeld(Minecraft mc) {
		if (mc.options == null) return false;
		if (otherZooms == null) {
			java.util.List<net.minecraft.client.KeyMapping> found = new java.util.ArrayList<>();
			for (net.minecraft.client.KeyMapping k : mc.options.keyMappings) {
				String name = k.getName().toLowerCase(java.util.Locale.ROOT);
				if (isOtherZoomKey(name)) found.add(k);
			}
			otherZooms = found.toArray(new net.minecraft.client.KeyMapping[0]);
		}
		for (net.minecraft.client.KeyMapping k : otherZooms) if (k.isDown()) return true;
		return false;
	}

	/** A key mapping (by its translation key) that zooms and isn't ours. */
	public static boolean isOtherZoomKey(String name) {
		return name.contains("zoom") && !name.contains("greenhouse_tool") && !name.contains("greenhouse-tool");
	}

	static boolean isEtherwarpItem(ItemStack stack) {
		if (stack.isEmpty()) return false;
		return switch (SkyblockerBridge.itemId(stack)) {
			case "ASPECT_OF_THE_END", "ASPECT_OF_THE_VOID" -> SkyblockerBridge.customInt(stack, "ethermerge") == 1;
			case "ETHERWARP_CONDUIT" -> true;
			default -> false;
		};
	}

	/** Called by the camera with the field of view it worked out; returns it zoomed. */
	public static float apply(float fov) {
		long now = System.nanoTime();
		float dt = lastNanos == 0 ? 0 : Math.min(0.1f, (now - lastNanos) / 1e9f);
		lastNanos = now;
		if (yielding) return fov;
		ModConfig cfg = ModConfig.get();
		progress = ZoomMath.step(progress, ready, dt, (float) cfg.etherZoomTime);
		if (progress <= 0) return fov;
		return fov * ZoomMath.factor(progress, cfg.etherZoomPercent);
	}

	/**
	 * The mouse sensitivity to use right now: unchanged when not zoomed, scaled down towards the "mouse while zoomed"
	 * setting as the zoom comes in. Minecraft turns by (0.6·s + 0.2)³, so the scale goes through the cube root.
	 */
	public static Object sensitivity(double s) {
		if (yielding) return s;
		float f = ZoomMath.mouseFactor(progress, ModConfig.get().etherZoomMouse);
		if (f >= 0.999f) return s;
		double base = s * 0.6 + 0.2;
		return (base * Math.cbrt(f) - 0.2) / 0.6;
	}

	/** How far in the zoom is right now (0 = not zoomed, 1 = fully). */
	public static float progress() {
		return progress;
	}

	public static void setForTest(Boolean on) {
		forced = on;
		ready = on != null && on;
	}
}
