package at.tpollheimer.greenhousetool.integration;

import java.lang.reflect.Field;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import de.hysky.skyblocker.skyblock.garden.GreenhouseCrops;
import de.hysky.skyblocker.skyblock.garden.GreenhousePaste;
import de.hysky.skyblocker.utils.render.LevelRenderExtractionCallback;
import de.hysky.skyblocker.utils.render.primitive.PrimitiveCollector;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.config.ModConfig;

/**
 * Switching a plot to the pasted layout, step by step: what to take out, which soil to change, what to plant. It reads
 * the same two grids Skyblocker's paste draws from (what's on the plot, what the layout wants), so the steps always
 * agree with Skyblocker's red frames and green crop previews. It draws nothing on top of them, only a small "next"
 * over the one cell to do next, and the checklist in the hologram panel. The steps tick themselves off as the plot
 * changes.
 */
public final class LayoutSwitch {
	private static Field currentField, targetField, cornerField;
	private static boolean unavailable;
	private static volatile LayoutPlan.Plan plan;
	private static volatile BlockPos corner;
	private static volatile double labelY;
	private static int tick;

	private LayoutSwitch() {
	}

	public static void init() {
		try {
			currentField = GreenhousePaste.class.getDeclaredField("greenhouse");
			targetField = GreenhousePaste.class.getDeclaredField("targetGreenhouse");
			cornerField = GreenhousePaste.class.getDeclaredField("greenhouseCorner");
			currentField.setAccessible(true);
			targetField.setAccessible(true);
			cornerField.setAccessible(true);
			LevelRenderExtractionCallback.EVENT.register(LayoutSwitch::render);
		} catch (Throwable t) {
			unavailable = true;
			GreenhouseTool.LOGGER.warn("Layout switch steps unavailable with this Skyblocker version: {}", t.toString());
		}
	}

	/** The current plan, or null if there's no pasted layout or you aren't on its plot. */
	public static LayoutPlan.Plan plan() {
		return plan;
	}

	public static void tick() {
		if (unavailable || ++tick % 10 != 0) return;
		Minecraft mc = Minecraft.getInstance();
		if (!ModConfig.get().layoutSteps || mc.player == null || !SkyblockerBridge.isInGarden()) {
			plan = null;
			return;
		}
		try {
			BlockPos c = (BlockPos) cornerField.get(null);
			int[][] current = (int[][]) currentField.get(null);
			int[][] target = (int[][]) targetField.get(null);
			if (c == null || current == null || target == null || !hasTarget(target)) {
				plan = null;
				return;
			}
			double px = mc.player.getX(), pz = mc.player.getZ();
			if (px < c.getX() - 43 || px > c.getX() + 53 || pz < c.getZ() - 43 || pz > c.getZ() + 53) {
				plan = null;
				return;
			}
			corner = c;
			int soil = 0;
			for (int n : GroundPreview.missing().values()) soil += n;
			LayoutPlan.Plan p = LayoutPlan.of(current, target, soil, LayoutSwitch::cropName, LayoutSwitch::cellsOf);
			// Over whatever is in that cell (a tall plant to take out), not inside it
			if (p.next() != null) {
				int top = c.getY() + 1;
				BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(c.getX() + p.next().x(), top, c.getZ() + p.next().z());
				while (top < c.getY() + 16 && !mc.level.getBlockState(at.setY(top)).isAir()) top++;
				labelY = top + 0.35;
			}
			plan = p;
		} catch (Throwable t) {
			unavailable = true;
			plan = null;
		}
	}

	private static boolean hasTarget(int[][] target) {
		for (int[] col : target) for (int v : col) if (v != -1) return true;
		return false;
	}

	/** Footprint of a crop (2x2 mutations fill four cells in Skyblocker's grids), from the stage table; 1 if unknown. */
	private static int cellsOf(int id) {
		at.tpollheimer.greenhousetool.plants.StageTable.Crop crop = at.tpollheimer.greenhousetool.plants.StageTable.named(cropName(id));
		return crop == null ? 1 : crop.w() * crop.h();
	}

	private static String cropName(int id) {
		try {
			GreenhouseCrops.Crop crop = GreenhouseCrops.CROP_BY_INT.get(id);
			return crop == null ? "crop " + id : crop.name();
		} catch (Throwable t) {
			return "crop " + id;
		}
	}

	/** Only a small white "next" (and what to do) over the one cell to do next: Skyblocker draws the rest. */
	private static void render(PrimitiveCollector collector) {
		LayoutPlan.Plan p = plan;
		BlockPos c = corner;
		if (p == null || c == null || p.next() == null) return;
		LayoutPlan.Step s = p.next();
		Vec3 pos = new Vec3(c.getX() + s.x() + 0.5, labelY, c.getZ() + s.z() + 0.5);
		String text = "next: " + (s.remove() ? "take out " : "plant ") + s.crop();
		collector.submitText(Component.literal(text).withStyle(ChatFormatting.WHITE), pos, 0.6f, false);
	}
}
