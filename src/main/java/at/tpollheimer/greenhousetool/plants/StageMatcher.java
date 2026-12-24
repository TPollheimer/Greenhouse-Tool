package at.tpollheimer.greenhousetool.plants;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonParser;

import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Rotations;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;

/**
 * Reads a greenhouse plot: for every cell, which crop stands there and which growth stages it can be at, by
 * comparing the blocks and armor stands in the world with {@link StageTable}. Same rules as MagicAddons' scan:
 * every required block must match exactly, every stand must be within 0.01 blocks of where the table puts it with the
 * right head skin, name and item; the best score wins (blocks 1, stands 2), ties go to the one with more matching
 * head poses. Placed mutations have their own looks.
 */
public final class StageMatcher {
	public static final int SOIL_Y = 73;
	private static final double OFFSET_TOLERANCE = 0.01;
	private static final float POSE_TOLERANCE = 1f;

	/** One plant found: its corner cell, the crop, the stages it can be at, and whether it was placed (not growing). */
	public record Found(int x, int z, StageTable.Crop crop, int from, int to, boolean placed, Vec3 top) {
	}

	/** A stand with what the table compares, read once per scan. */
	private static final class S {
		final ArmorStand stand;
		final Vec3 pos;
		final String hash, name;
		private final Map<EquipmentSlot, String> items = new HashMap<>();

		S(ArmorStand stand) {
			this.stand = stand;
			this.pos = stand.position();
			this.hash = skullHash(stand);
			this.name = stand.getCustomName() == null ? null : stand.getCustomName().getString();
		}

		String itemIn(EquipmentSlot slot) {
			return items.computeIfAbsent(slot, k -> {
				ItemStack s = stand.getItemBySlot(k);
				if (s.isEmpty() || skinHash(s) != null) return null;
				return BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
			});
		}
	}

	private record Match(StageTable.Crop crop, int score, int poses, List<S> used, StageTable.Stage stage) {
	}

	private StageMatcher() {
	}

	/** The soil under a cell as the stage table names it (crops on dirt count as on farmland: it only knows farmland). */
	private static String soilAt(Level level, BlockPos pos) {
		String soil = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString();
		return switch (soil) {
			case "minecraft:dirt", "minecraft:coarse_dirt", "minecraft:rooted_dirt", "minecraft:grass_block" -> "minecraft:farmland";
			default -> soil;
		};
	}

	/** The soil of all 100 cells, [x][z]. */
	static String[][] soils(Level level, int cornerX, int cornerZ) {
		String[][] out = new String[10][10];
		for (int x = 0; x < 10; x++) for (int z = 0; z < 10; z++) out[x][z] = soilAt(level, new BlockPos(cornerX + x, SOIL_Y, cornerZ + z));
		return out;
	}

	/** All plants in the 10x10 greenhouse whose north-west soil block is (cornerX, 73, cornerZ). */
	public static List<Found> scan(Level level, int cornerX, int cornerZ) {
		List<Found> out = new ArrayList<>();
		if (StageTable.crops().isEmpty()) return out;
		AABB area = new AABB(cornerX - 1, SOIL_Y - 2, cornerZ - 1, cornerX + 11, SOIL_Y + 16, cornerZ + 11);
		// Stands by block column, so a stage only looks at the few stands near where it expects them
		Map<Long, List<S>> byColumn = new HashMap<>();
		for (ArmorStand a : level.getEntitiesOfClass(ArmorStand.class, area, a -> !a.isMarker())) {
			S s = new S(a);
			byColumn.computeIfAbsent(column(Mth.floor(s.pos.x), Mth.floor(s.pos.z)), k -> new ArrayList<>()).add(s);
		}
		Set<S> used = new HashSet<>();
		Map<BlockPos, String> states = new HashMap<>();
		boolean[][] visited = new boolean[10][10];

		for (int x = 0; x < 10; x++) {
			for (int z = 0; z < 10; z++) {
				if (visited[x][z]) continue;
				BlockPos origin = new BlockPos(cornerX + x, SOIL_Y, cornerZ + z);
				String soil = soilAt(level, origin);
				Match best = null;
				for (StageTable.Crop crop : StageTable.forSoil(soil)) {
					for (StageTable.Stage stage : crop.growing()) best = better(best, match(level, origin, crop, stage, byColumn, used, states));
				}
				// A placed look only wins if it fits better than every growing look (same look as the best growing
				// stage of the same crop: it's growing)
				Match bestGrowing = best;
				for (StageTable.Crop crop : StageTable.forSoil(soil)) {
					for (StageTable.Stage stage : crop.placed()) {
						Match m = match(level, origin, crop, stage, byColumn, used, states);
						if (m == null) continue;
						if (bestGrowing != null && bestGrowing.crop() == crop && m.score() == bestGrowing.score() && m.poses() == bestGrowing.poses()) continue;
						best = better(best, m);
					}
				}
				if (best == null) continue;
				StageTable.Crop crop = best.crop();
				used.addAll(best.used());
				for (int dx = 0; dx < crop.w(); dx++) for (int dz = 0; dz < crop.h(); dz++) if (x + dx < 10 && z + dz < 10) visited[x + dx][z + dz] = true;
				double topY = SOIL_Y + 1.6;
				for (S s : best.used()) topY = Math.max(topY, s.pos.y + 2.2);
				for (StageTable.Block b : best.stage().blocks()) topY = Math.max(topY, SOIL_Y + b.dy() + 1.4);
				Vec3 top = new Vec3(origin.getX() + crop.w() / 2.0, topY, origin.getZ() + crop.h() / 2.0);
				boolean placed = best.stage().placed();
				int from = placed ? crop.placedAt() : best.stage().from(), to = placed ? crop.placedAt() : best.stage().to();
				out.add(new Found(x, z, crop, from, to, placed, top));
			}
		}
		return readInGame(level, cornerX, cornerZ, out);
	}

	// ---- Stages read in game (Greenhouse Companion's table, Jellybean shape, Aloe hologram) ---------------------------

	/**
	 * Narrows each growing plant's stage with what's known from the game: the look table (stages read with Crop
	 * Diagnostics, per cell), a Magic Jellybean's shape, All-in Aloe's "Stage N". Where the table and our match
	 * overlap, the overlap; where they don't, the table wins (it was read in game).
	 */
	private static List<Found> readInGame(Level level, int cornerX, int cornerZ, List<Found> found) {
		if (found.isEmpty()) return found;
		List<CellLook.Stand>[] stands = cellStands(level, cornerX, cornerZ);
		List<Found> out = new ArrayList<>(found.size());
		for (Found f : found) {
			if (f.placed() || f.crop().maxStage() <= 1) {
				out.add(f);
				continue;
			}
			CellLook.Range ours = new CellLook.Range(f.from(), f.to()), known = null;
			String name = f.crop().name();
			if (name.equals("Magic Jellybean")) {
				known = CellLook.jellybean(blocksUp(level, cornerX + f.x(), cornerZ + f.z()), stands[f.x() * 10 + f.z()]);
			} else if (name.equals("All-in Aloe")) {
				for (int dx = 0; dx < f.crop().w() && known == null; dx++) {
					for (int dz = 0; dz < f.crop().h(); dz++) {
						int x = f.x() + dx, z = f.z() + dz;
						if (x > 9 || z > 9) continue;
						int n = CellLook.hologramStage(stands[x * 10 + z]);
						if (n > 0) {
							known = new CellLook.Range(n, n);
							break;
						}
					}
				}
			}
			if (known == null) {
				// Every cell of the plant that the table knows narrows it
				for (int dx = 0; dx < f.crop().w(); dx++) {
					for (int dz = 0; dz < f.crop().h(); dz++) {
						int x = f.x() + dx, z = f.z() + dz;
						if (x > 9 || z > 9) continue;
						CellLook.Range r = CellLook.read(name, CellLook.key(stands[x * 10 + z], blocksUp(level, cornerX + x, cornerZ + z)));
						if (r == null) continue;
						CellLook.Range both = known == null ? r : known.intersect(r);
						if (both != null) known = both;
					}
				}
			}
			if (known == null) {
				out.add(f);
				continue;
			}
			CellLook.Range both = ours.intersect(known);
			CellLook.Range use = both != null ? both : known;
			int lo = Math.max(1, Math.min(use.lo(), f.crop().maxStage())), hi = Math.max(lo, Math.min(use.hi(), f.crop().maxStage()));
			out.add(new Found(f.x(), f.z(), f.crop(), lo, hi, false, f.top()));
		}
		return out;
	}

	/** Blocks from the soil up to the first air (at most 13), as "minecraft:wheat[age=5]". */
	private static List<String> blocksUp(Level level, int x, int z) {
		List<String> out = new ArrayList<>();
		for (int dy = 1; dy <= 13; dy++) {
			var state = level.getBlockState(new BlockPos(x, SOIL_Y + dy, z));
			if (state.isAir()) break;
			out.add(BlockStateParser.serialize(state));
		}
		return out;
	}

	/**
	 * The armor stands of each cell (index x * 10 + z), without pests' name tags. A young Jellybean holds a full-size
	 * melon head out over the next cell; that one belongs to the neighbour whose column is a Jellybean, about 1.14
	 * blocks from its centre (Greenhouse Companion's GardenGrid.plantCellOf).
	 */
	@SuppressWarnings("unchecked")
	private static List<CellLook.Stand>[] cellStands(Level level, int cornerX, int cornerZ) {
		List<CellLook.Stand>[] out = new List[100];
		for (int i = 0; i < 100; i++) out[i] = new ArrayList<>();
		AABB area = new AABB(cornerX - 1, SOIL_Y - 4, cornerZ - 1, cornerX + 11, SOIL_Y + 16, cornerZ + 11);
		for (ArmorStand a : level.getEntitiesOfClass(ArmorStand.class, area, a -> true)) {
			String name = a.getCustomName() == null ? "" : a.getCustomName().getString().replaceAll("§.", "").strip();
			if (name.contains("❤")) continue; // a pest's name tag
			ItemStack head = a.getItemBySlot(EquipmentSlot.HEAD);
			boolean holds = false;
			for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
				if (!a.getItemBySlot(slot).isEmpty()) holds = true;
			}
			if (head.isEmpty() && (holds || name.isEmpty())) continue;
			int x = Mth.floor(a.getX()) - cornerX, z = Mth.floor(a.getZ()) - cornerZ;
			if (x < 0 || x > 9 || z < 0 || z > 9 || a.getY() < SOIL_Y - 2 || a.getY() >= SOIL_Y + 15) continue;
			String tex = head.isEmpty() ? null : skinHash(head);
			CellLook.Stand s = new CellLook.Stand(CellLook.round16(a.getY() - SOIL_Y), head.isEmpty() ? "" : head.getHoverName().getString(), tex,
					a.isSmall(), a.isInvisible(), a.isMarker(), name, holds);
			int cell = x * 10 + z;
			if (!a.isSmall() && !head.isEmpty() && (CellLook.MELON_TEXTURE.equals(tex) || (tex == null && s.head().equalsIgnoreCase("magicjellybean0")))) {
				cell = heldBeanCell(level, cornerX, cornerZ, x, z, a.getX() - cornerX, a.getZ() - cornerZ, cell);
			}
			out[cell].add(s);
		}
		return out;
	}

	private static int heldBeanCell(Level level, int cornerX, int cornerZ, int x, int z, double sideX, double sideZ, int cell) {
		int best = cell;
		double bestMiss = 0.3;
		for (int[] step : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
			int nx = x + step[0], nz = z + step[1];
			if (nx < 0 || nx > 9 || nz < 0 || nz > 9) continue;
			var bottom = level.getBlockState(new BlockPos(cornerX + nx, SOIL_Y + 1, cornerZ + nz)).getBlock();
			if (bottom != net.minecraft.world.level.block.Blocks.SUGAR_CANE && bottom != net.minecraft.world.level.block.Blocks.MELON_STEM
					&& bottom != net.minecraft.world.level.block.Blocks.ATTACHED_MELON_STEM) continue;
			double miss = Math.abs(Math.hypot(sideX - (nx + 0.5), sideZ - (nz + 0.5)) - 1.14);
			if (miss < bestMiss) {
				bestMiss = miss;
				best = nx * 10 + nz;
			}
		}
		return best;
	}

	private static Match better(Match a, Match b) {
		if (b == null) return a;
		if (a == null) return b;
		if (b.score() > a.score()) return b;
		if (b.score() == a.score() && b.poses() > a.poses()) return b;
		return a;
	}

	private static long column(int x, int z) {
		return ((long) x << 32) ^ (z & 0xffffffffL);
	}

	private static Match match(Level level, BlockPos origin, StageTable.Crop crop, StageTable.Stage stage, Map<Long, List<S>> byColumn,
			Set<S> used, Map<BlockPos, String> states) {
		int score = 0;
		for (StageTable.Block b : stage.blocks()) {
			if (b.optional()) continue;
			BlockPos p = origin.offset(b.dx(), b.dy(), b.dz());
			String world = states.computeIfAbsent(p, k -> BlockStateParser.serialize(level.getBlockState(k)));
			if (!blocksMatch(world, b.state(), crop.stemAgeVaries())) return null;
			score++;
		}
		double cx = origin.getX() + crop.w() / 2.0, cy = origin.getY(), cz = origin.getZ() + crop.h() / 2.0;
		int turns = crop.rotates() ? StageTable.quarterTurnsAt(origin.getX(), origin.getZ()) : 0;
		List<S> matched = new ArrayList<>();
		int poses = 0;
		for (StageTable.Stand st : stage.stands()) {
			double[] off = StageTable.turned(st.ox(), st.oy(), st.oz(), turns);
			double ex = cx + off[0], ey = cy + off[1], ez = cz + off[2];
			S found = null;
			List<S> near = byColumn.get(column(Mth.floor(ex), Mth.floor(ez)));
			if (near == null) near = List.of();
			for (S s : near) {
				if (used.contains(s) || matched.contains(s)) continue;
				if (Math.abs(s.pos.x - ex) >= OFFSET_TOLERANCE || Math.abs(s.pos.y - ey) >= OFFSET_TOLERANCE || Math.abs(s.pos.z - ez) >= OFFSET_TOLERANCE) continue;
				if (st.hash() != null && !st.hash().equals(s.hash)) continue;
				if (st.name() != null && (s.name == null || !s.name.contains(st.name()))) continue;
				if (st.item() != null && !st.item().equals(s.itemIn(slot(st.slot())))) continue;
				found = s;
				break;
			}
			if (found == null) return null;
			matched.add(found);
			score += 2;
			float[] pose = crop.headPose(st, origin.getX(), origin.getZ());
			if (pose != null && posesMatch(found.stand.getHeadPose(), pose)) poses++;
		}
		return new Match(crop, score, poses, matched, stage);
	}

	private static boolean blocksMatch(String world, String recorded, boolean ignoreStemAge) {
		if (world.equals(recorded)) return true;
		if (!ignoreStemAge) return false;
		String rb = blockOf(recorded);
		return (rb.equals("minecraft:melon_stem") || rb.equals("minecraft:pumpkin_stem")) && rb.equals(blockOf(world));
	}

	private static String blockOf(String state) {
		int i = state.indexOf('[');
		return i < 0 ? state : state.substring(0, i);
	}

	private static EquipmentSlot slot(String name) {
		try {
			return name == null ? EquipmentSlot.HEAD : EquipmentSlot.valueOf(name);
		} catch (IllegalArgumentException e) {
			return EquipmentSlot.HEAD;
		}
	}

	private static boolean posesMatch(Rotations world, float[] recorded) {
		return Math.abs(Mth.wrapDegrees(world.x() - recorded[0])) < POSE_TOLERANCE && Math.abs(Mth.wrapDegrees(world.y() - recorded[1])) < POSE_TOLERANCE
				&& Math.abs(Mth.wrapDegrees(world.z() - recorded[2])) < POSE_TOLERANCE;
	}

	/** The skin hash (end of the texture URL) of the first head the stand wears or holds. */
	private static String skullHash(ArmorStand stand) {
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			String h = skinHash(stand.getItemBySlot(slot));
			if (h != null) return h;
		}
		return null;
	}

	static String skinHash(ItemStack stack) {
		if (stack.isEmpty() || !stack.is(Items.PLAYER_HEAD)) return null;
		String value = SkyblockerBridge.headTexture(stack);
		if (value.isEmpty()) return null;
		try {
			String json = new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
			String url = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("textures").getAsJsonObject("SKIN").get("url").getAsString();
			return url.substring(url.lastIndexOf('/') + 1);
		} catch (Exception e) {
			return null;
		}
	}
}
