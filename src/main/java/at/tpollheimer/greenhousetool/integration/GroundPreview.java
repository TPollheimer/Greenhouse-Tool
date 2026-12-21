package at.tpollheimer.greenhousetool.integration;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import de.hysky.skyblocker.skyblock.garden.GreenhouseCrops;
import de.hysky.skyblocker.skyblock.garden.GreenhousePaste;
import de.hysky.skyblocker.utils.render.LevelRenderExtractionCallback;
import de.hysky.skyblocker.utils.render.primitive.PrimitiveCollector;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.data.GameData;
import at.tpollheimer.greenhousetool.data.GroundGrid;
import at.tpollheimer.greenhousetool.data.Layout;

/**
 * Skyblocker's paste preview shows the crops but not what they're planted on. This colours every ground block of the
 * pasted layout that isn't the right one yet (farmland, soul sand, sand, end stone, mycelium, netherrack), drawn
 * through Skyblocker's own world renderer so it lines up with its preview, rotation and mirroring included.
 */
public final class GroundPreview {
	public record Ground(String id, String label, float[] rgb) {
		public int argb() {
			return 0xFF000000 | Math.round(rgb[0] * 255) << 16 | Math.round(rgb[1] * 255) << 8 | Math.round(rgb[2] * 255);
		}
	}

	public static final Map<String, Ground> GROUNDS = Map.of(
			// Colours far apart on purpose (sand and dirt used to be two shades of orange), and none of them cyan:
			// that's Skyblocker's paste outline
			"farmland", new Ground("farmland", "dirt", new float[] {0.45f, 0.25f, 0.08f}),
			"soul_sand", new Ground("soul_sand", "soul sand", new float[] {0.2f, 0.25f, 1.0f}),
			"sand", new Ground("sand", "sand", new float[] {1.0f, 0.95f, 0.15f}),
			"end_stone", new Ground("end_stone", "end stone", new float[] {0.55f, 1.0f, 0.35f}),
			"mycelium", new Ground("mycelium", "mycelium", new float[] {0.85f, 0.25f, 0.95f}),
			"netherrack", new Ground("netherrack", "netherrack", new float[] {1.0f, 0.15f, 0.15f}));

	private static Field cornerField, targetField;
	private static boolean unavailable, frozen;
	private static String cachedCode;
	private static GroundGrid cachedGrid;
	private static boolean cachedGridChanged;
	/** Wrong ground blocks in the last frame, per ground id (in a fixed order for the HUD). */
	private static volatile Map<String, Integer> missing = Map.of();

	private GroundPreview() {
	}

	public static void init() {
		try {
			cornerField = GreenhousePaste.class.getDeclaredField("greenhouseCorner");
			targetField = GreenhousePaste.class.getDeclaredField("targetGreenhouse");
			cornerField.setAccessible(true);
			targetField.setAccessible(true);
			LevelRenderExtractionCallback.EVENT.register(GroundPreview::render);
		} catch (Throwable t) {
			unavailable = true;
			GreenhouseTool.LOGGER.warn("Ground preview unavailable with this Skyblocker version: {}", t.toString());
		}
	}

	/** Ground blocks still to place for the current paste, e.g. {soul_sand=3, end_stone=2}. */
	public static Map<String, Integer> missing() {
		return missing;
	}

	/** A box to draw: worked out once per tick, so a frame only hands over the finished boxes. */
	private record Mark(AABB box, float[] rgb, net.minecraft.network.chat.Component label) {
	}

	private static volatile List<Mark> marks = List.of();

	private static void render(PrimitiveCollector collector) {
		for (Mark m : marks) {
			collector.submitFilledBox(m.box(), m.rgb(), 0.45f, false);
			collector.submitOutlinedBox(m.box(), m.rgb(), 1f, 3f, false);
			// The block's name on top, small: colours alone weren't clear enough
			collector.submitText(m.label(), m.box().getCenter().add(0, 0.62, 0), 0.5f, false);
		}
	}

	/** Every 5 ticks: which ground blocks under the paste are wrong. */
	public static void tick() {
		if (frozen || ++tickCount % 5 != 0) return;
		Minecraft mc = Minecraft.getInstance();
		if (unavailable || mc.level == null || mc.player == null || !ModConfig.get().groundPreview || !SkyblockerBridge.isInGarden()) {
			clear();
			return;
		}
		BlockPos corner;
		int[][] target;
		try {
			corner = (BlockPos) cornerField.get(null);
			target = (int[][]) targetField.get(null);
		} catch (Throwable t) {
			unavailable = true;
			clear();
			return;
		}
		if (corner == null || target == null || target.length != GroundGrid.SIZE) {
			clear();
			return;
		}
		double px = mc.player.getX(), pz = mc.player.getZ();
		if (px < corner.getX() - 43 || px > corner.getX() + 53 || pz < corner.getZ() - 43 || pz > corner.getZ() + 53) {
			clear();
			return;
		}

		GroundGrid grid = gridFor(target);
		Map<String, Integer> counts = new LinkedHashMap<>();
		List<Mark> out = new java.util.ArrayList<>();
		for (int x = 0; x < GroundGrid.SIZE; x++) {
			for (int z = 0; z < GroundGrid.SIZE; z++) {
				int t = target[x][z];
				if (t < 0) continue;
				String need = grid != null ? grid.ground[x][z] : t > 0 ? groundOfSkyblockerCrop(t) : null;
				Ground ground = need == null ? null : GROUNDS.get(need);
				if (ground == null) continue;
				BlockPos pos = corner.offset(x, 0, z);
				if (isGround(mc.level.getBlockState(pos), need)) continue;
				counts.merge(need, 1, Integer::sum);
				out.add(new Mark(new AABB(pos).inflate(0.004), ground.rgb(),
						net.minecraft.network.chat.Component.literal(ground.label()).withColor(lighter(ground.rgb()))));
			}
		}
		marks = out;
		missing = counts;
	}

	private static int tickCount;

	/** Text colour: the box colour mixed with some white, so dark ones (dirt) stay readable. */
	private static int lighter(float[] rgb) {
		int r = Math.round((rgb[0] * 0.6f + 0.4f) * 255), g = Math.round((rgb[1] * 0.6f + 0.4f) * 255), b = Math.round((rgb[2] * 0.6f + 0.4f) * 255);
		return r << 16 | g << 8 | b;
	}

	private static void clear() {
		if (!marks.isEmpty()) marks = List.of();
		if (!missing.isEmpty()) missing = Map.of();
	}

	private static int[][] matchedFor;
	private static int matchedHash, matchedTurns = -1;
	private static boolean matchedMirror;
	private static GroundGrid matched;

	private static GroundGrid gridFor(int[][] target) {
		String code = Hologram.currentCode();
		if (code == null) return null;
		if (!code.equals(cachedCode)) {
			cachedCode = code;
			cachedGridChanged = true;
			try {
				cachedGrid = GroundGrid.of(Layout.decode(code));
			} catch (RuntimeException e) {
				cachedGrid = null;
			}
		}
		if (cachedGrid == null) return null;
		// Matching the layout against Skyblocker's grid only when something changed
		int hash = java.util.Arrays.deepHashCode(target);
		if (matchedFor != target || hash != matchedHash || matchedTurns != Hologram.turns() || matchedMirror != Hologram.mirrored() || cachedGridChanged) {
			matchedFor = target;
			matchedHash = hash;
			matchedTurns = Hologram.turns();
			matchedMirror = Hologram.mirrored();
			cachedGridChanged = false;
			matched = cachedGrid.matching(target, matchedTurns, matchedMirror);
		}
		return matched;
	}

	/** For layouts pasted some other way: planted crops still tell their ground; mutation spots don't. */
	private static String groundOfSkyblockerCrop(int cropId) {
		try {
			GreenhouseCrops.Crop crop = GreenhouseCrops.CROP_BY_INT.get(cropId);
			if (crop == null) return null;
			String id = GameData.idForName(crop.name());
			return id == null ? null : GameData.ground(id);
		} catch (Throwable t) {
			return null;
		}
	}

	private static boolean isGround(BlockState state, String ground) {
		Block b = state.getBlock();
		return switch (ground) {
			// Crops grow on dirt in the greenhouse: any soil counts
			case "farmland" -> b == Blocks.FARMLAND || b == Blocks.DIRT || b == Blocks.COARSE_DIRT || b == Blocks.ROOTED_DIRT || b == Blocks.GRASS_BLOCK;
			case "soul_sand" -> b == Blocks.SOUL_SAND;
			case "sand" -> b == Blocks.SAND || b == Blocks.RED_SAND;
			case "end_stone" -> b == Blocks.END_STONE;
			case "mycelium" -> b == Blocks.MYCELIUM;
			case "netherrack" -> b == Blocks.NETHERRACK;
			default -> true;
		};
	}

	/** For the in-game test (no greenhouse there). */
	public static void setMissingForTest(Map<String, Integer> counts) {
		missing = counts;
		frozen = true;
	}
}
