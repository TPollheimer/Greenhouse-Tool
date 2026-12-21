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

	private EtherwarpZoom() {
	}

	public static void tick() {
		if (forced != null) {
			ready = forced;
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		ModConfig cfg = ModConfig.get();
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
		ModConfig cfg = ModConfig.get();
		progress = step(progress, ready, dt, (float) cfg.etherZoomTime);
		if (progress <= 0) return fov;
		return fov * factor(progress, cfg.etherZoomPercent);
	}

	/** Moves the zoom towards in (1) or out (0) by dt seconds of a transition that takes {@code seconds}. */
	public static float step(float progress, boolean in, float dt, float seconds) {
		if (seconds <= 0.001f) return in ? 1 : 0;
		float p = progress + (in ? dt : -dt) / seconds;
		return Math.max(0, Math.min(1, p));
	}

	/** Field-of-view multiplier at a point of the transition: eased (slow start, slow stop). */
	public static float factor(float progress, int percent) {
		float e = progress * progress * (3 - 2 * progress);
		float amount = Math.max(0, Math.min(90, percent)) / 100f;
		return 1 - amount * e;
	}

	/**
	 * The mouse sensitivity to use right now: unchanged when not zoomed, scaled down towards the "mouse while zoomed"
	 * setting as the zoom comes in. Minecraft turns by (0.6·s + 0.2)³, so the scale goes through the cube root.
	 */
	public static Object sensitivity(double s) {
		float f = mouseFactor(progress, ModConfig.get().etherZoomMouse);
		if (f >= 0.999f) return s;
		double base = s * 0.6 + 0.2;
		return (base * Math.cbrt(f) - 0.2) / 0.6;
	}

	/** Turning speed multiplier at a point of the zoom (1 = normal). */
	public static float mouseFactor(float progress, int percent) {
		float e = progress * progress * (3 - 2 * progress);
		float target = Math.max(10, Math.min(100, percent)) / 100f;
		return 1 - (1 - target) * e;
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
