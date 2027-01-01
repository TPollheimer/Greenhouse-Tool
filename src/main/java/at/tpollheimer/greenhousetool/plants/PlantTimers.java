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
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import de.hysky.skyblocker.utils.render.LevelRenderExtractionCallback;
import de.hysky.skyblocker.utils.render.primitive.PrimitiveCollector;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.util.SafeFiles;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;
import at.tpollheimer.greenhousetool.tracker.HarvestTracker;
import at.tpollheimer.greenhousetool.tracker.TrackerData;

/**
 * A small label over every growing mutation in the greenhouse you're on: its growth stage ("37/120"), read from how
 * the plant looks ({@link StageMatcher}, using MagicAddons' stage table). Where a look fits several stages, a reading
 * of the Plant Diagnostics Tool (floating text, menu, chat or action bar) narrows it down and is counted forward with
 * the growth-stage ticks. The plot is read once a second; a frame only hands over the finished labels.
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

	private record Label(Vec3 pos, Component text) {
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Map<String, Known> known = new HashMap<>();
	private static volatile List<Label> labels = List.of();
	private static List<StageMatcher.Found> plants = List.of();
	private static int cornerX = Integer.MIN_VALUE, cornerZ;
	private static long lastScan, nextScan = Long.MAX_VALUE, plannedForTick;
	private static final java.util.TreeSet<Long> pending = new java.util.TreeSet<>();

	private static void scanAt(long when) {
		if (when < nextScan) {
			if (nextScan != Long.MAX_VALUE) pending.add(nextScan);
			nextScan = when;
		} else {
			pending.add(when);
		}
		// Clicking fast asks for many readings: close ones count as one, so later ones aren't pushed out
		Long before = null;
		for (var it = pending.iterator(); it.hasNext();) {
			long t = it.next();
			if (before != null && t - before < 1_000) it.remove();
			else before = t;
		}
		while (pending.size() > 32) pending.pollLast();
	}

	/** You broke, placed or used something: read the plot again shortly (the server needs a moment). */
	/** The greenhouse you're standing on as last read, or null. */
	public static Greenhouses.Snapshot currentPlot() {
		return cornerX == Integer.MIN_VALUE ? null : Greenhouses.get(cornerX, cornerZ);
	}

	/** What's planted on the plot you're on, the way layouts see it (empty if not on one, or not read yet). */
	public static List<at.tpollheimer.greenhousetool.flow.PlotMatch.Plant> onPlot() {
		return cornerX == Integer.MIN_VALUE ? List.of() : at.tpollheimer.greenhousetool.flow.FlowFollow.plants(plants);
	}

	/** The greenhouse you're on ("x,z" of its corner), or null. */
	public static String plotKey() {
		return cornerX == Integer.MIN_VALUE ? null : Greenhouses.keyOf(cornerX, cornerZ);
	}

	/** The ground of the plot you're on, [x][z], or null. */
	public static String[][] soilOnPlot() {
		Minecraft mc = Minecraft.getInstance();
		return cornerX == Integer.MIN_VALUE || mc.level == null ? null : StageMatcher.soils(mc.level, cornerX, cornerZ);
	}

	public static void onAction() {
		if (!SkyblockerBridge.isInGarden()) return;
		long now = System.currentTimeMillis();
		busyUntil = now + 6_000;
		// The plant you just clicked with the Diagnostics Tool is the one its menu is about: hold on to it
		Minecraft mc = Minecraft.getInstance();
		if (holdingTool(mc)) {
			StageMatcher.Found p = plantUnderCrosshair(mc);
			if (p != null) {
				lookedAt = p;
				lookedAtWhen = now;
				clickedUntil = now + 3_000;
			}
		}
	}

	/** All four corners of the greenhouse are in loaded chunks (SkyGarden checks the same). */
	private static boolean plotLoaded(net.minecraft.world.level.Level level) {
		return level.hasChunk(cornerX >> 4, cornerZ >> 4) && level.hasChunk((cornerX + 9) >> 4, cornerZ >> 4)
				&& level.hasChunk(cornerX >> 4, (cornerZ + 9) >> 4) && level.hasChunk((cornerX + 9) >> 4, (cornerZ + 9) >> 4);
	}

	/** Whether the plot you're on has fully loaded (armor stands come late). */
	private static final Settle SETTLE = new Settle();

	/** Until then, looking elsewhere doesn't change which plant the open menu belongs to. */
	private static long clickedUntil;
	private static StageMatcher.Found lookedAt;
	private static long lookedAtWhen;
	private static int tick;
	private static boolean dirty;
	private static final Map<String, Integer> missing = new HashMap<>();

	private PlantTimers() {
	}

	public static void init() {
		StageTable.load();
		load();
		MutationRecipes.load();
		CellLook.load();
		PlotInfo.load();
		PlantUses.load();
		Greenhouses.load();
		try {
			LevelRenderExtractionCallback.EVENT.register(PlantTimers::render);
		} catch (Throwable t) {
			GreenhouseTool.LOGGER.warn("Plant timers unavailable with this Skyblocker version: {}", t.toString());
		}
	}

	/** A coloured box: a plant's water on the soil (filled), or a fully grown plant (outline only). */
	private record Box(AABB box, float[] rgb, boolean fill) {
	}

	private static volatile List<Box> boxes = List.of();
	/** Over the plant you look at. */
	private static volatile List<Label> focus = List.of();
	private static final float[] GROWN_RGB = {0.30f, 0.85f, 0.39f};

	private static void render(PrimitiveCollector collector) {
		for (Box b : boxes) {
			if (b.fill()) collector.submitFilledBox(b.box(), b.rgb(), 0.35f, false);
			collector.submitOutlinedBox(b.box(), b.rgb(), 0.9f, 2f, false);
		}
		for (Label l : focus) collector.submitText(l.text(), l.pos(), 0.6f, false);
		for (Label l : labels) collector.submitText(l.text(), l.pos(), 0.6f, false);
	}

	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		// Nothing until the SkyBlock profile is known, so two profiles' greenhouses never mix
		if (!ModConfig.get().plantTimers || mc.player == null || mc.level == null || !SkyblockerBridge.isInGarden() || !ProfileData.ready()) {
			if (!labels.isEmpty()) labels = List.of();
			focus = List.of();
			if (!boxes.isEmpty()) boxes = List.of();
			plants = List.of();
			if (cornerX != Integer.MIN_VALUE) at.tpollheimer.greenhousetool.flow.FlowFollow.leave();
			cornerX = Integer.MIN_VALUE; // read the plot again when you come back
			NOTICE.leave();
			Greenhouses.saveIfDirty();
			return;
		}
		tick++;
		boolean tool = holdingTool(mc);
		// What you're looking at, for the Diagnostics menu / action bar (kept for a while while a menu is open)
		if (Platform.screen() == null && System.currentTimeMillis() > clickedUntil) {
			StageMatcher.Found p = plantUnderCrosshair(mc);
			if (p != null) {
				lookedAt = p;
				lookedAtWhen = System.currentTimeMillis();
			}
		} else if (tool && Platform.screen() instanceof AbstractContainerScreen<?> screen && lookedAt != null
				&& System.currentTimeMillis() - lookedAtWhen < 20_000 && tick % 5 == 0) {
			readMenu(screen);
		}
		// Reading the plot: once a second (labels are rebuilt every half second for the timers)
		// Reading the plot only when it can have changed: arriving on it, right after you broke/placed/used
		// something, a few seconds after each growth-stage tick, and otherwise once a minute (plants that load late)
		long now = System.currentTimeMillis();
		int cx = plotOrigin(mc.player.getX()) + 43, cz = plotOrigin(mc.player.getZ()) + 43;
		if (cx != cornerX || cz != cornerZ) {
			cornerX = cx;
			cornerZ = cz;
			changed = Greenhouses.canHaveChanged(cx, cz, now);
			SETTLE.arrive(now, !changed);
			plants = List.of(); // not the last plot's
			scanAt(now);
			scanAt(now + 5_000);
		}
		long stageTick = HarvestTracker.nextStageAt(now);
		if (stageTick > 0 && stageTick != plannedForTick) {
			plannedForTick = stageTick;
			scanAt(stageTick + 3_000);
			scanAt(stageTick + 15_000);
		}
		// (once a second until it has fully loaded)
		if (now >= nextScan || now - lastScan > (now < busyUntil ? 700 : SETTLE.done() ? 60_000 : 1_000)) {
			lastScan = now;
			nextScan = pending.isEmpty() ? Long.MAX_VALUE : pending.pollFirst();
			while (nextScan <= now && !pending.isEmpty()) nextScan = pending.pollFirst();
			plants = StageMatcher.scan(mc.level, cornerX, cornerZ);
			forgetRemoved();
			boolean settled = SETTLE.read(look(plants), !plants.isEmpty(), PlantUses.missing(plants, cornerX, cornerZ), plotLoaded(mc.level), now);
			PlotInfo.onScan(plants, cornerX, cornerZ, settled);
			at.tpollheimer.greenhousetool.flow.FlowFollow.onScan(cornerX, cornerZ, plants, settled, now);
			PlantUses.onScan(plants, cornerX, cornerZ, StageMatcher.soils(mc.level, cornerX, cornerZ), settled, now);
			if (settled) at.tpollheimer.greenhousetool.integration.Hologram.onSettled();
			if (dirty) save();
			labels = buildLabels(now);
		}
		notice(now);
		// Holding the Diagnostics Tool: read its floating text once a second (no new scan needed)
		if (tool && tick % 20 == 0) {
			for (StageMatcher.Found p : plants) readFloatingText(mc, p);
			if (dirty) save();
		}
		// After watering: Hypixel shows water bars over the plants for a moment
		if (tick % 5 == 0) {
			PlotInfo.readWaterBars(mc, plants, cornerX, cornerZ);
			PlotInfo.saveIfDirty();
		}
		// Fleshtrap's food bar
		if (tick % 20 == 0) PlotInfo.readHungerBars(mc, plants, cornerX, cornerZ);
		if (tick % 10 == 0) labels = buildLabels(System.currentTimeMillis());
		if (tick % 2 == 0) focus = focusLabels(mc, now);
	}

	private static final PlotNotice NOTICE = new PlotNotice();
	/** Something can have changed on this plot since your last visit (worked out when you arrive). */
	private static boolean changed;
	/** You just broke, placed or used something: keep reading the plot until it has shown. */
	private static long busyUntil;

	/** What's on the plot, as one number: changes when a plant shows up or looks different. */
	private static int look(List<StageMatcher.Found> found) {
		int h = found.size();
		for (StageMatcher.Found p : found) h = h * 31 + java.util.Objects.hash(p.x(), p.z(), p.crop().name(), p.from(), p.to(), p.placed());
		return h;
	}

	/** "Analysing plot 4…" (red) when you arrive on a greenhouse, "Done analysing plot 4" (green) when it's read. */
	private static void notice(long now) {
		PlotNotice.Say say = NOTICE.on(Greenhouses.keyOf(cornerX, cornerZ), !plants.isEmpty(), changed, SETTLE.done(), now);
		if (say == PlotNotice.Say.NOTHING || !ModConfig.get().plotNotice) return;
		String plot = "plot " + Greenhouses.numberOf(cornerX, cornerZ);
		Component text = say == PlotNotice.Say.START
				? Component.literal("Analysing " + plot + "…").withStyle(ChatFormatting.RED)
				: Component.literal("Done analysing " + plot).withStyle(ChatFormatting.GREEN);
		Platform.message(Component.literal("[Greenhouse Tool] ").withStyle(ChatFormatting.DARK_GREEN).append(text));
	}

	/** North-west corner of the 96x96 plot that contains this coordinate. */
	private static int plotOrigin(double coord) {
		return ((int) Math.floor((coord + 240) / 96.0)) * 96 - 240;
	}

	private static StageMatcher.Found plantUnderCrosshair(Minecraft mc) {
		HitResult hit = mc.hitResult;
		if (hit == null || hit.getType() == HitResult.Type.MISS || plants.isEmpty()) return null;
		Vec3 p = hit.getLocation();
		for (StageMatcher.Found f : plants) {
			double x0 = cornerX + f.x(), z0 = cornerZ + f.z();
			if (p.x >= x0 - 0.05 && p.x <= x0 + f.crop().w() + 0.05 && p.z >= z0 - 0.05 && p.z <= z0 + f.crop().h() + 0.05) return f;
		}
		return null;
	}

	private static boolean holdingTool(Minecraft mc) {
		ItemStack held = mc.player.getMainHandItem();
		return !held.isEmpty() && ("PLANT_DIAGNOSTICS_TOOL".equals(SkyblockerBridge.itemId(held)) || held.getHoverName().getString().contains("Diagnostics"));
	}

	// ---- Reading stages ------------------------------------------------------------------------------------------

	private static void readFloatingText(Minecraft mc, StageMatcher.Found p) {
		double x0 = cornerX + p.x(), z0 = cornerZ + p.z();
		AABB box = new AABB(x0 - 0.4, StageMatcher.SOIL_Y, z0 - 0.4, x0 + p.crop().w() + 0.4, StageMatcher.SOIL_Y + 16, z0 + p.crop().h() + 0.4);
		for (Entity e : mc.level.getEntities((Entity) null, box)) {
			Component name = e.getCustomName();
			if (name == null) continue;
			int s = PlantStages.read(ChatFormatting.stripFormatting(name.getString()), p.crop().maxStage());
			if (s >= 0) {
				learn(p, s);
				return;
			}
		}
	}

	private static void readMenu(AbstractContainerScreen<?> screen) {
		int stages = lookedAt.crop().maxStage();
		// Decay info first, from whichever item has it ("Growth Stage"): the stage below may stop early
		for (Slot slot : screen.getMenu().slots) {
			ItemLore lore = slot.getItem().isEmpty() ? null : slot.getItem().get(DataComponents.LORE);
			if (lore == null) continue;
			List<String> loreText = new ArrayList<>();
			for (Component line : lore.lines()) loreText.add(line.getString());
			PlotInfo.decayReading(cornerX, cornerZ, lookedAt.crop(), loreText, (int) plants.stream().filter(p -> p.crop().name().equals(lookedAt.crop().name())).count());
		}
		if (learnFrom(screen.getTitle().getString(), stages)) return;
		for (Slot slot : screen.getMenu().slots) {
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			if (learnFrom(stack.getHoverName().getString(), stages)) return;
			ItemLore lore = stack.get(DataComponents.LORE);
			if (lore == null) continue;
			for (Component line : lore.lines()) {
				// "Water: 45/100" on the water bucket page
				Double w = PlotInfo.waterFromLore(line.getString());
				if (w != null && PlotInfo.usesWater(lookedAt)) {
					PlotInfo.reading(key(lookedAt), lookedAt.crop().name(), w, stageNow(lookedAt));
					PlotInfo.saveIfDirty();
				}
			}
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
		learnFrom(raw, lookedAt.crop().maxStage());
	}

	private static void learn(StageMatcher.Found p, int stage) {
		String key = key(p);
		Known k = known.get(key);
		long now = System.currentTimeMillis();
		if (k != null && k.id.equals(p.crop().name()) && stageAt(k, p.crop().maxStage(), now) == stage) return;
		known.put(key, new Known(p.crop().name(), stage, now));
		dirty = true;
	}

	static String key(StageMatcher.Found p) {
		return (cornerX + p.x()) + "," + StageMatcher.SOIL_Y + "," + (cornerZ + p.z());
	}

	/** Plants that were harvested or replaced (only on the plot you're on). */
	private static void forgetRemoved() {
		if (plants.isEmpty() || !SETTLE.done()) return;
		Map<String, String> here = new HashMap<>();
		for (StageMatcher.Found p : plants) here.put(key(p), p.crop().name());
		var it = known.entrySet().iterator();
		while (it.hasNext()) {
			var e = it.next();
			String[] xyz = e.getKey().split(",");
			int x = Integer.parseInt(xyz[0]), z = Integer.parseInt(xyz[2]);
			if (x < cornerX || x >= cornerX + 10 || z < cornerZ || z >= cornerZ + 10) continue; // another plot
			String crop = here.get(e.getKey());
			if (crop != null && crop.equals(e.getValue().id)) {
				missing.remove(e.getKey());
				continue;
			}
			// Gone (or something else there) for 10 scans in a row: harvested. Not at once: after joining, the plants
			// show up one by one.
			if (missing.merge(e.getKey(), 1, Integer::sum) >= 10) {
				missing.remove(e.getKey());
				it.remove();
				dirty = true;
			}
		}
	}

	// ---- Labels ----------------------------------------------------------------------------------------------------

	/** The plant whose footprint covers this block (soil level up to 16 above), on the plot you're on; or null. */
	/** The crop growing in a cell of the plot you're on (as last read), or null. */
	public static String cropAt(int x, int z) {
		StageMatcher.Found p = plantInCell(x, z);
		return p == null ? null : p.crop().name();
	}

	static StageMatcher.Found plantInCell(int x, int z) {
		return plantAt(x, StageMatcher.SOIL_Y + 1, z);
	}

	static StageMatcher.Found plantAt(int x, int y, int z) {
		if (y <= StageMatcher.SOIL_Y || y > StageMatcher.SOIL_Y + 16 || cornerX == Integer.MIN_VALUE) return null; // the soil itself is yours to change
		int cx = x - cornerX, cz = z - cornerZ;
		for (StageMatcher.Found p : plants) {
			if (cx >= p.x() && cx < p.x() + p.crop().w() && cz >= p.z() && cz < p.z() + p.crop().h()) return p;
		}
		return null;
	}

	/** The best guess of a plant's stage now: the tool's reading counted on, if the look agrees, else the lowest. */
	public static int stageNow(StageMatcher.Found p) {
		if (p.placed()) return p.crop().maxStage();
		Known k = known.get(key(p));
		if (k != null && k.id.equals(p.crop().name())) {
			int seen = stageAt(k, p.crop().maxStage(), System.currentTimeMillis());
			if (seen >= p.from() && seen <= p.to()) return seen;
		}
		return p.from();
	}

	/** The highest stage it can be at, going by its look and the Diagnostics Tool. */
	static int stageAtMost(StageMatcher.Found p) {
		int now = stageNow(p);
		Known k = known.get(key(p));
		boolean exact = k != null && k.id.equals(p.crop().name()) && stageAt(k, p.crop().maxStage(), System.currentTimeMillis()) == now;
		return exact ? now : Math.max(now, p.to());
	}

	/** Whether the plot you're on has fully loaded. */
	public static boolean settled() {
		return SETTLE.done();
	}

	private static int stageAt(Known k, int stages, long now) {
		return PlantStages.stageNow(k.stage, k.at, now, stages, TrackerData.get().stageAnchor, ModConfig.get().cycleMillis());
	}

	/**
	 * One small line per growing mutation: "37/120" when the look gives one stage (or the Diagnostics Tool told us),
	 * "~30–40/120" when the look fits several. Placed and fully grown mutations, and normal crops, get no label.
	 */
	private static List<Label> buildLabels(long now) {
		List<Label> out = new ArrayList<>();
		List<Box> waterBoxes = new ArrayList<>(), grownBoxes = new ArrayList<>();
		PlotInfo.update(plants, now);
		ModConfig cfg = ModConfig.get();
		// The cell the layout switch says to do next gets its own "next" label instead of these
		var switchPlan = at.tpollheimer.greenhousetool.integration.LayoutSwitch.plan();
		var nextStep = switchPlan == null ? null : switchPlan.next();
		for (StageMatcher.Found p : plants) {
			if (covers(p, nextStep)) continue;
			// Water: a line under the stage, and a coloured box on the soil
			PlotInfo.Water w = PlotInfo.water(key(p));
			// Enough to grow fully: nothing to do, so no text and no colour
			if (w != null && !w.enough()) {
				int rgb = WaterModel.colour(w.level());
				if (cfg.waterLabels && !cfg.groupLabels) {
					String text = WaterModel.text(w.level(), w.guess(), w.dryAt() > 0 ? Math.max(0, w.dryAt() - now) : -1);
					out.add(new Label(p.top().add(0, -0.25, 0), Component.literal(text).withColor(WaterModel.TEXT_RGB)));
				}
				if (cfg.waterHighlight) {
					double x0 = cornerX + p.x(), z0 = cornerZ + p.z();
					waterBoxes.add(new Box(new AABB(x0, StageMatcher.SOIL_Y + 0.98, z0, x0 + p.crop().w(), StageMatcher.SOIL_Y + 1.04, z0 + p.crop().h()),
							new float[] {((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f}, true));
				}
			}
			// Drinks, but its water was never read: say so instead of showing nothing (holding a can near it reads it)
			if (w == null && cfg.waterLabels && !cfg.groupLabels && settled() && PlotInfo.waterUnread(p))
				out.add(new Label(p.top().add(0, -0.25, 0), Component.literal("Water ?").withColor(WaterModel.TEXT_RGB)));
			// Chorus break order: "harvest 1" / "break 2" over the chorus to take
			int order = cfg.chorusWarning ? PlotInfo.orderOf(p) : 0;
			if (order > 0) {
				boolean ripe = PlotInfo.breakOrder().get(order - 1).harvestRipe();
				out.add(new Label(p.top().add(0, 0.25, 0), Component.literal((ripe ? "harvest " : "break ") + order).withStyle(ChatFormatting.RED)));
			}
		}
		Map<String, int[]> stages = new HashMap<>();
		long jellyEta = -1;
		long cycle = ModConfig.get().cycleMillis();
		long nextTick = HarvestTracker.nextStageAt(now);
		for (StageMatcher.Found p : plants) {
			StageTable.Crop crop = p.crop();
			if (covers(p, nextStep)) continue;
			// Ready to harvest (not the ones that stay to grow others): a green outline
			if (cfg.highlightGrown && ready(p)) {
				double x0 = cornerX + p.x(), z0 = cornerZ + p.z();
				grownBoxes.add(new Box(new AABB(x0 + 0.02, StageMatcher.SOIL_Y + 1.0, z0 + 0.02, x0 + crop.w() - 0.02,
						Math.max(StageMatcher.SOIL_Y + 2.0, p.top().y), z0 + crop.h() - 0.02), GROWN_RGB, false));
			}
			if (!crop.mutation() || p.placed() || crop.maxStage() <= 1) continue;
			int max = crop.maxStage();
			int from = p.from(), to = p.to();
			Known k = known.get(key(p));
			if (k != null && k.id.equals(crop.name())) {
				int seen = stageAt(k, max, now);
				// The tool's reading counted on, as long as the look still agrees with it
				if (seen >= from && seen <= to) from = to = seen;
			}
			// Fully grown: no stage label, no 108 alert
			if (from >= max) continue;
			// Magic Jellybean: 108/120 is when to switch plots (judged by the lowest stage it can be at, so never early)
			boolean jelly108 = JellyAlert.reached(crop, from);
			if (JellyAlert.CROP.equals(crop.name())) {
				long at = jelly108 ? 0 : nextTick > 0 ? nextTick - now + (long) (JellyAlert.STAGE - from - 1) * cycle : -1;
				if (at >= 0 && (jellyEta < 0 || at < jellyEta)) jellyEta = at;
			}
			if (cfg.groupLabels && !jelly108) {
				stages.put(key(p), new int[] {from, to, max});
				continue;
			}
			String text = from == to ? from + "/" + max : PlantStages.range(from, to, max);
			ChatFormatting colour = jelly108 ? ChatFormatting.LIGHT_PURPLE : from == to ? ChatFormatting.YELLOW : ChatFormatting.GOLD;
			out.add(new Label(p.top(), Component.literal(text).withStyle(colour)));
		}
		// Over one plant of each kind you still need: how many to keep
		for (at.tpollheimer.greenhousetool.flow.KeepList.Item k : at.tpollheimer.greenhousetool.flow.KeepList.now(now)) {
			for (StageMatcher.Found p : plants) {
				if (!p.crop().name().equals(k.name()) || !ready(p) || covers(p, nextStep)) continue;
				out.add(new Label(p.top().add(0, 0.25, 0), Component.literal("keep " + k.missing() + "× " + k.name()).withStyle(ChatFormatting.GOLD)));
				break;
			}
		}
		if (cfg.groupLabels) groupLabels(out, stages, nextStep, now);
		List<Box> all = new ArrayList<>(waterBoxes);
		all.addAll(grownBoxes);
		boxes = all;
		JellyAlert.update(jellyEta);
		if (settled()) countJellybeans(now);
		Greenhouses.update(cornerX, cornerZ, plants, now);
		return out;
	}

	/** How many Magic Jellybeans on this plot are at 108 or more, and how many are done. */
	private static void countJellybeans(long now) {
		int total = 0, reached = 0, done = 0;
		for (StageMatcher.Found p : plants) {
			if (!JellyAlert.CROP.equals(p.crop().name()) || p.placed()) continue;
			int stage = stageNow(p);
			total++;
			if (JellyAlert.reached(p.crop(), stage)) reached++;
			if (stage >= p.crop().maxStage()) done++;
		}
		JellyAlert.onPlot(Greenhouses.keyOf(cornerX, cornerZ), Greenhouses.numberOf(cornerX, cornerZ), total, reached, done, now);
	}

	/** One label per kind of plant: how many, their stages, and what they need. */
	private static void groupLabels(List<Label> out, Map<String, int[]> stages, at.tpollheimer.greenhousetool.integration.LayoutPlan.Step nextStep, long now) {
		List<PlantLabels.Plant> list = new ArrayList<>();
		List<StageMatcher.Found> found = new ArrayList<>();
		for (StageMatcher.Found p : plants) {
			if (covers(p, nextStep)) continue;
			found.add(p);
			list.add(label(p, stages.get(key(p)), now));
		}
		for (PlantLabels.Group g : PlantLabels.groups(list)) {
			Vec3 top = found.get(g.at()).top();
			out.add(new Label(top, Component.literal(g.head()).withStyle(ChatFormatting.YELLOW)));
			if (!g.water().isEmpty()) out.add(new Label(top.add(0, -0.25, 0), Component.literal(g.water()).withColor(WaterModel.TEXT_RGB)));
		}
	}

	private static PlantLabels.Plant label(StageMatcher.Found p, int[] stage, long now) {
		PlotInfo.Water w = PlotInfo.water(key(p));
		boolean water = ModConfig.get().waterLabels;
		long dryIn = !water || w == null || w.enough() ? PlantLabels.ENOUGH : w.dryAt() > 0 ? Math.max(0, w.dryAt() - now) : -1;
		return new PlantLabels.Plant(p.crop().name(), p.x() + p.crop().w() / 2.0, p.z() + p.crop().h() / 2.0, stage == null ? 0 : stage[0], stage == null ? 0 : stage[1],
				stage == null ? 0 : stage[2], w == null ? 0 : w.level(), w != null && w.guess(), dryIn, water && settled() && PlotInfo.waterUnread(p));
	}

	/** Everything about the plant you look at (within 12 blocks), over the grouped label if that's there. */
	private static List<Label> focusLabels(Minecraft mc, long now) {
		if (!ModConfig.get().groupLabels || Platform.screen() != null || plants.isEmpty()) return List.of();
		Vec3 eye = mc.player.getEyePosition(), end = eye.add(mc.player.getViewVector(1f).scale(12));
		StageMatcher.Found best = null;
		double bestD = Double.MAX_VALUE;
		for (StageMatcher.Found p : plants) {
			double x0 = cornerX + p.x(), z0 = cornerZ + p.z();
			var hit = new AABB(x0, StageMatcher.SOIL_Y + 1, z0, x0 + p.crop().w(), Math.max(StageMatcher.SOIL_Y + 2, p.top().y), z0 + p.crop().h()).clip(eye, end);
			if (hit.isEmpty() || hit.get().distanceToSqr(eye) >= bestD) continue;
			best = p;
			bestD = hit.get().distanceToSqr(eye);
		}
		if (best == null || best.placed() || stageNow(best) >= best.crop().maxStage()) return List.of();
		String head = best.crop().name() + " " + PlantLabels.stage(stageNow(best), stageAtMost(best), best.crop().maxStage());
		List<Label> out = new ArrayList<>();
		out.add(new Label(best.top().add(0, 0.6, 0), Component.literal(head).withStyle(ChatFormatting.WHITE)));
		PlotInfo.Water w = PlotInfo.water(key(best));
		String water = w != null ? WaterModel.text(w.level(), w.guess(), w.dryAt() > 0 ? Math.max(0, w.dryAt() - now) : -1) + (w.enough() ? " · enough to grow fully" : "")
				: PlotInfo.waterUnread(best) ? "Water ? · hold a watering can near it" : "";
		if (!water.isEmpty()) out.add(new Label(best.top().add(0, 0.35, 0), Component.literal(water).withColor(WaterModel.TEXT_RGB)));
		return out;
	}

	/** Grown and there to be harvested. */
	private static boolean ready(StageMatcher.Found p) {
		return !p.placed() && Greenhouses.harvestable(p.crop().name(), stageNow(p), p.crop().maxStage()) && !PlantUses.of(key(p)).ingredient();
	}

	/** Whether the plant covers the layout switch's next cell (same corner as Skyblocker's paste: ours + 0). */
	private static boolean covers(StageMatcher.Found p, at.tpollheimer.greenhousetool.integration.LayoutPlan.Step step) {
		if (step == null) return false;
		return step.x() >= p.x() && step.x() < p.x() + p.crop().w() && step.z() >= p.z() && step.z() < p.z() + p.crop().h();
	}

	/** For checking the stage recognition: every plant found, with its crop and stages, written to a file. */
	public static String dump() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return "Not in a world.";
		int cx = plotOrigin(mc.player.getX()) + 43, cz = plotOrigin(mc.player.getZ()) + 43;
		List<StageMatcher.Found> found = StageMatcher.scan(mc.level, cx, cz);
		StringBuilder sb = new StringBuilder("stage table: " + StageTable.source() + "\ncell\tcrop\tstages\tplaced\n");
		for (StageMatcher.Found p : found) {
			sb.append(p.x()).append(',').append(p.z()).append('\t').append(p.crop().name()).append('\t').append(p.from()).append('-').append(p.to())
					.append('/').append(p.crop().maxStage()).append('\t').append(p.placed()).append('\n');
		}
		Path f = GreenhouseTool.configDir().resolve("plants-dump.txt");
		try {
			Files.writeString(f, sb.toString());
		} catch (Exception e) {
			return "Couldn't write " + f + ": " + e;
		}
		return found.size() + " plants recognised, written to config/greenhouse-tool/plants-dump.txt";
	}

	// ---- Saving ----------------------------------------------------------------------------------------------------


	private static Path file() {
		Path dir = ProfileData.dir();
		return dir == null ? null : dir.resolve("plants.json");
	}

	/** The profile changed: its plants instead (and look at the plot again). */
	static void reload() {
		known = new HashMap<>();
		lookedAt = null;
		cornerX = Integer.MIN_VALUE;
		NOTICE.leave();
		load();
	}

	static void saveNow() {
		if (file() != null) save();
	}

	private static void load() {
		Path f = file();
		if (f != null && Files.exists(f)) try (Reader r = Files.newBufferedReader(f)) {
			Map<String, Known> m = GSON.fromJson(r, new TypeToken<LinkedHashMap<String, Known>>() {
			}.getType());
			if (m != null) known = new HashMap<>(m);
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Couldn't read plants.json: {}", e.toString());
		}
	}

	private static void save() {
		dirty = false;
		if (file() == null) return;
		try {
			SafeFiles.write(file(), GSON.toJson(known));
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Couldn't save plants.json: {}", e.toString());
		}
	}
}
