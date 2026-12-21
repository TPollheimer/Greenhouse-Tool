package at.tpollheimer.greenhousetool.plants;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import de.hysky.skyblocker.utils.render.LevelRenderExtractionCallback;
import de.hysky.skyblocker.utils.render.primitive.PrimitiveCollector;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.data.GameData;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;
import at.tpollheimer.greenhousetool.tracker.TrackerData;

/**
 * A small label over every mutation in the greenhouse you're standing in: its growth stage ("37/120") and how long
 * until the next stage and until it's fully grown.
 * <p>
 * Stages are learnt from the Plant Diagnostics Tool (its floating text, the menu, or chat/action bar while you look
 * at a plant) and then counted forward with the greenhouse's growth-stage ticks, so they stay right while you're
 * away. Everything is worked out twice a second; a frame only hands over the finished labels.
 */
public final class PlantTimers {
	/** A stage seen with the Diagnostics Tool. Saved per plant position. */
	public static final class Known {
		public String id;
		public int stage;
		public long at;

		Known(String id, int stage, long at) {
			this.id = id;
			this.stage = stage;
			this.at = at;
		}
	}

	/** {@code look}: what the plant looks like (head name, skin, size), to guess stages of plants with the same look. */
	private record Plant(String id, BlockPos cell, Vec3 top, ArmorStand stand, String headName, String look) {
	}

	private record Label(Vec3 pos, Component text) {
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Map<String, Known> known = new HashMap<>();
	/** look → lowest and highest stage seen with that look (from the Diagnostics Tool). */
	private static Map<String, int[]> looks = new HashMap<>();
	private static volatile List<Label> labels = List.of();
	private static List<Plant> plants = List.of();
	private static Plant lookedAt;
	private static long lookedAtWhen;
	private static int tick;
	private static boolean dirty;
	private static final Map<String, Integer> missing = new HashMap<>();

	private PlantTimers() {
	}

	public static void init() {
		load();
		try {
			LevelRenderExtractionCallback.EVENT.register(PlantTimers::render);
		} catch (Throwable t) {
			GreenhouseTool.LOGGER.warn("Plant timers unavailable with this Skyblocker version: {}", t.toString());
		}
	}

	private static void render(PrimitiveCollector collector) {
		for (Label l : labels) collector.submitText(l.text(), l.pos(), 0.6f, false);
	}

	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		if (!ModConfig.get().plantTimers || mc.player == null || mc.level == null || !SkyblockerBridge.isInGarden()) {
			if (!labels.isEmpty()) labels = List.of();
			plants = List.of();
			return;
		}
		boolean tool = holdingTool(mc);
		// What you're looking at, for the Diagnostics menu / action bar (kept for a few seconds while a menu is open)
		if (Platform.screen() == null) {
			Plant p = plantUnderCrosshair(mc);
			if (p != null) {
				lookedAt = p;
				lookedAtWhen = System.currentTimeMillis();
			}
		} else if (tool && Platform.screen() instanceof AbstractContainerScreen<?> screen && lookedAt != null
				&& System.currentTimeMillis() - lookedAtWhen < 20_000 && tick % 5 == 0) {
			readMenu(screen);
		}
		if (++tick % 10 != 0) return;

		plants = findPlants(mc);
		if (tool) for (Plant p : plants) readFloatingText(mc, p);
		forgetRemoved();
		if (dirty) save();
		labels = buildLabels(System.currentTimeMillis());
	}

	// ---- Finding plants ------------------------------------------------------------------------------------------

	/** North-west corner of the 96x96 plot that contains this coordinate (same maths as the harvest tracker). */
	private static int plotOrigin(double coord) {
		return ((int) Math.floor((coord + 240) / 96.0)) * 96 - 240;
	}

	/** Mutations in the 10x10 greenhouse grid of the plot you're on. */
	private static List<Plant> findPlants(Minecraft mc) {
		int ox = plotOrigin(mc.player.getX()), oz = plotOrigin(mc.player.getZ());
		AABB grid = new AABB(ox + 42.5, 64, oz + 42.5, ox + 53.5, 92, oz + 53.5);
		List<Plant> out = new ArrayList<>();
		for (Entity e : mc.level.getEntities((Entity) null, grid)) {
			if (!(e instanceof ArmorStand stand)) continue;
			ItemStack head = stand.getItemBySlot(EquipmentSlot.HEAD);
			if (head.isEmpty()) continue;
			String crop = SkyblockerBridge.greenhouseCrop(head);
			String id = crop == null ? null : GameData.idForName(crop);
			if (id == null || GameData.stages(id) <= 0) continue;
			BlockPos cell = BlockPos.containing(stand.getX(), stand.getY(), stand.getZ());
			// Big plants can be several stands: one label per plant
			boolean dup = false;
			int size = GameData.size(id);
			for (Plant p : out) {
				if (p.id().equals(id) && Math.abs(p.cell().getX() - cell.getX()) < size && Math.abs(p.cell().getZ() - cell.getZ()) < size) {
					dup = true;
					break;
				}
			}
			if (dup) continue;
			String headName = head.getHoverName().getString();
			String skin = SkyblockerBridge.headTexture(head);
			String look = id + "|" + headName + "|" + Integer.toHexString(skin.hashCode()) + "|" + (stand.isSmall() ? "small" : "big") + "|"
					+ Math.round(stand.getScale() * 100);
			out.add(new Plant(id, cell, new Vec3(stand.getX(), stand.getY() + stand.getBbHeight() + 0.5, stand.getZ()), stand, headName, look));
		}
		return out;
	}

	private static Plant plantUnderCrosshair(Minecraft mc) {
		HitResult hit = mc.hitResult;
		if (hit == null || hit.getType() == HitResult.Type.MISS || plants.isEmpty()) return null;
		Vec3 p = hit.getLocation();
		Plant best = null;
		double bestDist = 2.5 * 2.5;
		for (Plant plant : plants) {
			double dx = plant.stand().getX() - p.x, dz = plant.stand().getZ() - p.z, d = dx * dx + dz * dz;
			if (d < bestDist) {
				bestDist = d;
				best = plant;
			}
		}
		return best;
	}

	private static boolean holdingTool(Minecraft mc) {
		ItemStack held = mc.player.getMainHandItem();
		return !held.isEmpty() && ("PLANT_DIAGNOSTICS_TOOL".equals(SkyblockerBridge.itemId(held)) || held.getHoverName().getString().contains("Diagnostics"));
	}

	// ---- Reading stages ------------------------------------------------------------------------------------------

	private static void readFloatingText(Minecraft mc, Plant p) {
		int stages = GameData.stages(p.id());
		double r = GameData.size(p.id()) / 2.0 + 0.4;
		AABB box = new AABB(p.stand().getX() - r, p.stand().getY() - 1, p.stand().getZ() - r, p.stand().getX() + r, p.stand().getY() + 5, p.stand().getZ() + r);
		for (Entity e : mc.level.getEntities((Entity) null, box)) {
			Component name = e.getCustomName();
			if (name == null) continue;
			int s = PlantStages.read(ChatFormatting.stripFormatting(name.getString()), stages);
			if (s >= 0) {
				learn(p, s);
				return;
			}
		}
	}

	private static void readMenu(AbstractContainerScreen<?> screen) {
		int stages = GameData.stages(lookedAt.id());
		if (learnFrom(screen.getTitle().getString(), stages)) return;
		for (Slot slot : screen.getMenu().slots) {
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			if (learnFrom(stack.getHoverName().getString(), stages)) return;
			ItemLore lore = stack.get(DataComponents.LORE);
			if (lore == null) continue;
			for (Component line : lore.lines()) if (learnFrom(line.getString(), stages)) return;
		}
	}

	private static boolean learnFrom(String raw, int stages) {
		int s = PlantStages.read(ChatFormatting.stripFormatting(raw), stages);
		if (s < 0) return false;
		learn(lookedAt, s);
		return true;
	}

	/** Chat or action bar while you hold the tool and look at a plant. */
	public static void onText(String raw) {
		Minecraft mc = Minecraft.getInstance();
		if (lookedAt == null || mc.player == null || System.currentTimeMillis() - lookedAtWhen > 3000 || !holdingTool(mc)) return;
		learnFrom(raw, GameData.stages(lookedAt.id()));
	}

	private static void learn(Plant p, int stage) {
		String key = key(p.cell());
		Known k = known.get(key);
		long now = System.currentTimeMillis();
		if (k != null && k.id.equals(p.id()) && stageAt(k, now) == stage) return;
		known.put(key, new Known(p.id(), stage, now));
		// Remember: this look goes with this stage, for plants that look the same
		looks.merge(p.look(), new int[] {stage, stage}, (a, b) -> new int[] {Math.min(a[0], b[0]), Math.max(a[1], b[1])});
		dirty = true;
	}

	/** Plants that were harvested or replaced (only for cells we can see right now). */
	private static void forgetRemoved() {
		if (plants.isEmpty()) return;
		Map<String, String> here = new HashMap<>();
		int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
		for (Plant p : plants) {
			here.put(key(p.cell()), p.id());
			minX = Math.min(minX, p.cell().getX());
			maxX = Math.max(maxX, p.cell().getX());
			minZ = Math.min(minZ, p.cell().getZ());
			maxZ = Math.max(maxZ, p.cell().getZ());
		}
		Minecraft mc = Minecraft.getInstance();
		int ox = plotOrigin(mc.player.getX()), oz = plotOrigin(mc.player.getZ());
		var it = known.entrySet().iterator();
		while (it.hasNext()) {
			var e = it.next();
			String[] xyz = e.getKey().split(",");
			int x = Integer.parseInt(xyz[0]), z = Integer.parseInt(xyz[2]);
			if (plotOrigin(x) != ox || plotOrigin(z) != oz) continue; // another plot: can't see it from here
			String id = here.get(e.getKey());
			if (id != null && id.equals(e.getValue().id)) {
				missing.remove(e.getKey());
				continue;
			}
			// Gone (or something else there) for 5 seconds in a row: harvested. Not at once: after joining, the
			// plants show up one by one.
			if (missing.merge(e.getKey(), 1, Integer::sum) >= 10) {
				missing.remove(e.getKey());
				it.remove();
				dirty = true;
			}
		}
	}

	// ---- Labels ----------------------------------------------------------------------------------------------------

	private static int stageAt(Known k, long now) {
		return PlantStages.stageNow(k.stage, k.at, now, GameData.stages(k.id), TrackerData.get().stageAnchor, ModConfig.get().cycleMillis());
	}

	/**
	 * One small line per growing mutation: "37/120" (seen with the tool, counted on), "~37/120" (guessed from its look)
	 * or "?/120". Fully grown and placed mutations get no label.
	 */
	private static List<Label> buildLabels(long now) {
		List<Label> out = new ArrayList<>();
		for (Plant p : plants) {
			int stages = GameData.stages(p.id());
			Known k = known.get(key(p.cell()));
			String text;
			ChatFormatting colour = ChatFormatting.YELLOW;
			int fromName = PlantStages.fromHeadName(p.headName(), stages);
			int[] seen = looks.get(p.look());
			if (k != null && k.id.equals(p.id())) {
				int stage = stageAt(k, now);
				if (stage >= stages) continue;
				text = stage + "/" + stages;
			} else if (fromName >= 0) {
				if (fromName >= stages) continue;
				text = fromName + "/" + stages;
			} else if (seen != null) {
				if (seen[0] >= stages) continue;
				text = PlantStages.range(seen[0], seen[1], stages);
				colour = ChatFormatting.GOLD;
			} else {
				text = "?/" + stages;
				colour = ChatFormatting.GRAY;
			}
			out.add(new Label(p.top(), Component.literal(text).withStyle(colour)));
		}
		return out;
	}

	/** For working out how Hypixel shows growth: every plant's head name, skin and size, written to a file. */
	public static String dump() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return "Not in a world.";
		List<Plant> found = findPlants(mc);
		StringBuilder sb = new StringBuilder("cell\tcrop\tstage(known)\thead name\tlook\tnames nearby\n");
		for (Plant p : found) {
			Known k = known.get(key(p.cell()));
			StringBuilder names = new StringBuilder();
			AABB box = new AABB(p.cell()).inflate(0.6, 3, 0.6);
			for (Entity e : mc.level.getEntities((Entity) null, box)) {
				if (e.getCustomName() != null) names.append(ChatFormatting.stripFormatting(e.getCustomName().getString())).append(" | ");
			}
			sb.append(key(p.cell())).append('\t').append(p.id()).append('\t').append(k == null ? "-" : stageAt(k, System.currentTimeMillis()))
					.append('\t').append(p.headName()).append('\t').append(p.look()).append('\t').append(names).append('\n');
		}
		Path f = GreenhouseTool.configDir().resolve("plants-dump.txt");
		try {
			Files.writeString(f, sb.toString());
		} catch (Exception e) {
			return "Couldn't write " + f + ": " + e;
		}
		return found.size() + " plants written to config/greenhouse-tool/plants-dump.txt";
	}

	// ---- Saving ----------------------------------------------------------------------------------------------------

	private static String key(BlockPos p) {
		return p.getX() + "," + p.getY() + "," + p.getZ();
	}

	private static Path file() {
		return GreenhouseTool.configDir().resolve("plants.json");
	}

	private static void load() {
		Path f = file();
		if (Files.exists(f)) try (Reader r = Files.newBufferedReader(f)) {
			Map<String, Known> m = GSON.fromJson(r, new TypeToken<LinkedHashMap<String, Known>>() {
			}.getType());
			if (m != null) known = new HashMap<>(m);
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Couldn't read plants.json: {}", e.toString());
		}
		Path lf = GreenhouseTool.configDir().resolve("plant-looks.json");
		if (Files.exists(lf)) {
			try (Reader r = Files.newBufferedReader(lf)) {
				Map<String, int[]> m = GSON.fromJson(r, new TypeToken<HashMap<String, int[]>>() {
				}.getType());
				if (m != null) looks = new HashMap<>(m);
			} catch (Exception e) {
				GreenhouseTool.LOGGER.warn("Couldn't read plant-looks.json: {}", e.toString());
			}
		}
	}

	private static void save() {
		dirty = false;
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), GSON.toJson(known));
			Files.writeString(GreenhouseTool.configDir().resolve("plant-looks.json"), GSON.toJson(looks));
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Couldn't save plants.json: {}", e.toString());
		}
	}
}
