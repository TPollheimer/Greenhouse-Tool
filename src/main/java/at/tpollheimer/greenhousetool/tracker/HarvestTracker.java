package at.tpollheimer.greenhousetool.tracker;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.AABB;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.data.GameData;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;
import at.tpollheimer.greenhousetool.util.Fmt;
import at.tpollheimer.greenhousetool.util.StageText;

/**
 * Tracks greenhouse harvests:
 * <ol>
 *   <li>Breaking a crop or mutation inside a greenhouse (the 10x10 grid of a plot with the Carpenter on it) starts a
 *   harvest session.</li>
 *   <li>While the session is open, items that land in your inventory and the {@code [Sacks] +N Item} chat summaries are
 *   added to it. Sack summaries come every 30 seconds, so a session closes 40 seconds after your last break.</li>
 *   <li>Items are valued at NPC prices (the same table the SkyShards Ironman board uses).</li>
 * </ol>
 * The growth-stage timer is read from the Plant Diagnostics menu ("Crop Diagnostics", "Next Stage: 1h 40m 20s").
 */
public final class HarvestTracker {
	private static final Minecraft CLIENT = Minecraft.getInstance();
	private static final long SESSION_TIMEOUT_MS = 40_000;
	/** Sack summaries come every 30 s, so one can arrive after a harvest was logged; it still belongs to it. */
	private static final long LATE_SACKS_MS = 35_000;
	private static final Set<String> loggedStageTexts = new HashSet<>();

	private static TrackerData.Session open;
	private static TrackerData.Session lastClosed;
	private static long lastClosedAt;
	private static long lastAction;
	private static final Set<Long> cellsThisSession = new HashSet<>();
	/** Item words of the crops broken this session (see {@link HarvestFamilies}); everything counts if one is unknown. */
	private static final Set<String> wordsThisSession = new HashSet<>();
	private static boolean countEverything;
	private static Map<String, Integer> inventorySnapshot;
	private static final Map<Long, Long> greenhousePlotCache = new HashMap<>();
	private static int tickCounter;

	private HarvestTracker() {
	}

	// ---- Greenhouse geometry (same maths as Skyblocker's greenhouse paste) -------------------------------------

	/** North-west corner (x, z) of the plot that contains x/z. Plots are 96x96 on a 5x5 grid centred on 0,0. */
	private static int plotOrigin(double coord) {
		return ((int) ((coord + 240) / 96.0)) * 96 - 240;
	}

	/** True when the position is inside the 10x10 greenhouse grid of its plot, and that plot is a greenhouse. */
	private static boolean inGreenhouseGrid(double x, double y, double z) {
		if (y < 66 || y > 90) return false;
		int ox = plotOrigin(x), oz = plotOrigin(z);
		double gx = x - (ox + 43), gz = z - (oz + 43);
		if (gx < -0.5 || gx >= 10.5 || gz < -0.5 || gz >= 10.5) return false;
		return isGreenhousePlot(ox, oz);
	}

	/** A greenhouse plot has the Carpenter NPC on it. Cached for a minute per plot. */
	private static boolean isGreenhousePlot(int ox, int oz) {
		if (CLIENT.level == null) return false;
		long key = ((long) ox << 32) ^ (oz & 0xffffffffL);
		long now = System.currentTimeMillis();
		Long checked = greenhousePlotCache.get(key);
		if (checked != null && now - Math.abs(checked) < 60_000) return checked > 0;
		AABB box = new AABB(ox, 60, oz, ox + 96, 100, oz + 96);
		boolean found = false;
		for (Entity e : CLIENT.level.getEntities((Entity) null, box)) {
			Component name = e.getCustomName();
			if (name != null && name.getString().contains("Carpenter")) {
				found = true;
				break;
			}
		}
		if (greenhousePlotCache.size() > 64) greenhousePlotCache.clear(); // other islands, other plots: keep it small
		greenhousePlotCache.put(key, found ? now : -now);
		return found;
	}

	// ---- Events ------------------------------------------------------------------------------------------------

	/** The greenhouse's ground blocks sit at this height; plants grow above it. */
	private static final int GROUND_Y = 73;

	public static void onBlockAction(BlockPos pos) {
		if (pos == null || !SkyblockerBridge.isInGarden()) return;
		if (!inGreenhouseGrid(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5)) return;
		// The ground layer (y 73 and below: sand, dirt, soul sand …) is building, not harvesting
		if (pos.getY() <= GROUND_Y) return;
		markAction(pos.getX(), pos.getZ());
	}

	public static void onEntityAction(Entity entity) {
		if (entity == null || !SkyblockerBridge.isInGarden()) return;
		if (!inGreenhouseGrid(entity.getX(), entity.getY(), entity.getZ())) return;
		markAction((int) Math.floor(entity.getX()), (int) Math.floor(entity.getZ()));
	}

	private static void markAction(int x, int z) {
		long now = System.currentTimeMillis();
		if (open == null) {
			open = new TrackerData.Session();
			open.start = now;
			open.flowId = ModConfig.get().activeFlowId;
			cellsThisSession.clear();
			wordsThisSession.clear();
			countEverything = false;
			inventorySnapshot = inventoryCounts();
			TrackerData data = TrackerData.get();
			if (data.trackingSince == 0) data.trackingSince = now;
		}
		lastAction = now;
		// What can this crop give? (Unknown crop, or Skyblocker missing: count everything, as before.)
		String crop = at.tpollheimer.greenhousetool.GreenhouseTool.isSkyblockerLoaded() ? at.tpollheimer.greenhousetool.plants.PlantTimers.cropAt(x, z) : null;
		java.util.List<String> words = crop == null ? null : HarvestFamilies.of(crop);
		if (words == null) countEverything = true;
		else wordsThisSession.addAll(words);
		cellsThisSession.add(((long) x << 32) ^ (z & 0xffffffffL));
		open.cells = cellsThisSession.size();
	}

	/** Reads "[Sacks] +1,234 items" hover text: "+64 Wheat (Agronomy Sack)" lines. */
	public static void onChat(Component message) {
		boolean late = open == null && lastClosed != null && System.currentTimeMillis() - lastClosedAt < LATE_SACKS_MS;
		if (open == null && !late) return;
		String plain = ChatFormatting.stripFormatting(message.getString());
		if (plain == null || !plain.startsWith("[Sacks]")) return;
		StringBuilder hovers = new StringBuilder();
		collectHoverText(message, hovers, 0);
		Map<String, Double> added = SackParser.added(hovers.toString());
		if (added.isEmpty()) return;
		TrackerData.Session target = late ? lastClosed : open;
		// Only crops: sand from re-doing the ground, mining loot etc. also goes into sacks
		added.forEach((id, n) -> {
			if (GameData.isFarmingItem(id) && counts(id)) target.items.merge(id, n, Double::sum);
		});
		if (late) TrackerData.save();
	}

	/** All hover texts inside a chat message (Hypixel puts the item list of "[Sacks]" messages there). */
	public static String hoverText(Component message) {
		StringBuilder out = new StringBuilder();
		collectHoverText(message, out, 0);
		return out.toString();
	}

	private static void collectHoverText(Component c, StringBuilder out, int depth) {
		if (depth > 8) return;
		HoverEvent hover = c.getStyle().getHoverEvent();
		if (hover instanceof HoverEvent.ShowText(Component text)) out.append(text.getString()).append('\n');
		for (Component sibling : c.getSiblings()) collectHoverText(sibling, out, depth + 1);
	}

	public static void tick() {
		if (CLIENT.player == null) return;
		long now = System.currentTimeMillis();
		tickCounter++;
		if (tickCounter % 20 == 0) followServerTicks(now);
		// A "harvest" that ended up with no crops at all (also after late sack messages) isn't one: drop it
		if (lastClosed != null && lastClosed.items.isEmpty() && now - lastClosedAt > LATE_SACKS_MS) {
			TrackerData.get().sessions.remove(lastClosed);
			TrackerData.save();
			lastClosed = null;
		}

		if (open != null) {
			if (tickCounter % 5 == 0) collectInventoryGains();
			if (now - lastAction > SESSION_TIMEOUT_MS) closeSession();
		}
		if (tickCounter % 10 == 0 && SkyblockerBridge.isInGarden()) readGrowthTimer();
		if (tickCounter % 20 == 0) checkAlert(now);
	}

	/**
	 * Crops that land in the inventory (not in sacks). Counts the net change per item, so a super compactor turning
	 * 160 crops into 1 enchanted one doesn't count twice, and only crop items (no menus, blocks or tools). While a
	 * menu is open the inventory can read as empty for a moment, so nothing is counted then and the next count starts
	 * from scratch.
	 */
	private static void collectInventoryGains() {
		if (Platform.screen() != null) {
			inventorySnapshot = null;
			return;
		}
		Map<String, Integer> current = inventoryCounts();
		if (inventorySnapshot != null) {
			Set<String> keys = new HashSet<>(current.keySet());
			keys.addAll(inventorySnapshot.keySet());
			for (String key : keys) {
				int delta = current.getOrDefault(key, 0) - inventorySnapshot.getOrDefault(key, 0);
				if (delta != 0 && GameData.isFarmingItem(key) && counts(key)) open.items.merge(key, (double) delta, Double::sum);
			}
		}
		inventorySnapshot = current;
	}

	/** Items of the crops broken this harvest (or anything, if one of them wasn't recognised). */
	private static boolean counts(String id) {
		return countEverything || HarvestFamilies.allowed(id, wordsThisSession);
	}

	private static Map<String, Integer> inventoryCounts() {
		Map<String, Integer> out = new HashMap<>();
		if (CLIENT.player == null) return out;
		var inv = CLIENT.player.getInventory();
		for (int i = 0; i < 36 && i < inv.getContainerSize(); i++) {
			ItemStack stack = inv.getItem(i);
			if (stack.isEmpty()) continue;
			String name = ChatFormatting.stripFormatting(stack.getHoverName().getString());
			if (name == null) continue;
			out.merge(GameData.idFromDisplayName(name), stack.getCount(), Integer::sum);
		}
		return out;
	}

	private static void closeSession() {
		TrackerData.Session session = open;
		open = null;
		inventorySnapshot = null;
		if (session == null || session.cells == 0) return;
		session.end = System.currentTimeMillis();
		session.items.entrySet().removeIf(e -> e.getValue() <= 0);
		TrackerData.get().sessions.add(session);
		TrackerData.save();
		lastClosed = session;
		lastClosedAt = System.currentTimeMillis();
		if (CLIENT.player != null) {
			CLIENT.player.sendSystemMessage(Component.literal("[Greenhouse Tool] ").withStyle(ChatFormatting.DARK_GREEN)
					.append(Component.literal("Harvest logged: ").withStyle(ChatFormatting.GRAY))
					.append(Component.literal(Fmt.coins(session.value()) + " coins").withStyle(ChatFormatting.GOLD))
					.append(Component.literal(" from " + session.cells + " plants.").withStyle(ChatFormatting.GRAY)));
		}
	}

	public static boolean sessionOpen() {
		return open != null;
	}

	public static TrackerData.Session openSession() {
		return open;
	}

	// ---- Growth timer ------------------------------------------------------------------------------------------

	/**
	 * The Plant Diagnostics Tool shows the time to the next growth stage. Where exactly depends on how you use it, so
	 * this looks everywhere it can be: any open menu (titles, item names, lore) and, while you hold the tool, the
	 * floating text around you. Chat and action-bar messages come in through {@link #onAnyText}.
	 */
	private static void readGrowthTimer() {
		if (Platform.screen() instanceof AbstractContainerScreen<?> screen) {
			if (onAnyText(screen.getTitle().getString(), "menu title")) return;
			for (Slot slot : screen.getMenu().slots) {
				ItemStack stack = slot.getItem();
				if (stack.isEmpty()) continue;
				if (onAnyText(stack.getHoverName().getString(), "item name")) return;
				ItemLore lore = stack.get(DataComponents.LORE);
				if (lore == null) continue;
				for (Component line : lore.lines()) if (onAnyText(line.getString(), "lore")) return;
			}
			return;
		}
		if (CLIENT.player == null || CLIENT.level == null || !holdingDiagnosticsTool()) return;
		AABB box = CLIENT.player.getBoundingBox().inflate(8);
		for (Entity e : CLIENT.level.getEntities((Entity) null, box)) {
			Component name = e.getCustomName();
			if (name != null && onAnyText(name.getString(), "floating text")) return;
		}
	}

	private static boolean holdingDiagnosticsTool() {
		ItemStack held = CLIENT.player.getMainHandItem();
		if (held.isEmpty()) return false;
		return "PLANT_DIAGNOSTICS_TOOL".equals(SkyblockerBridge.itemId(held)) || held.getHoverName().getString().contains("Diagnostics");
	}

	/** Any text that may hold the timer; true if it did. Texts mentioning a stage are logged once while you hold the tool. */
	public static boolean onAnyText(String raw, String source) {
		String text = ChatFormatting.stripFormatting(raw);
		if (text == null || text.isEmpty()) return false;
		// Time Warp: the greenhouse jumps an hour ahead
		if (text.trim().equals("TIME WARP! You have successfully warped time for your Greenhouse!") && TrackerData.get().stageAnchor > 0) {
			TrackerData.get().stageAnchor -= 3_600_000L;
			TrackerData.get().lastReading = 0; // a jump, not a cycle: don't learn the length across it
			TrackerData.save();
		}
		long remaining = StageText.remaining(text);
		if (remaining >= 0) {
			setNextStageIn(remaining);
			return true;
		}
		if (CLIENT.player != null && text.toLowerCase(java.util.Locale.ROOT).contains("stage") && holdingDiagnosticsTool()
				&& loggedStageTexts.size() < 60 && loggedStageTexts.add(text)) {
			GreenhouseTool.LOGGER.info("[Greenhouse Tool] Diagnostics text ({}) not understood: {}", source, text);
		}
		return false;
	}

	/**
	 * Sets the next growth stage to {@code remaining} ms from now (from the tool, or /ght stage). If an earlier reading
	 * was some cycles ago, the cycle length is learnt from the two.
	 */
	public static void setNextStageIn(long remaining) {
		long now = System.currentTimeMillis();
		long next = now + remaining;
		TrackerData data = TrackerData.get();
		long predicted = nextStageAt(now);
		if (predicted > 0 && Math.abs(predicted - next) <= 1500) return; // already right
		long len = ModConfig.get().cycleMillis();
		long measured = GrowthClock.measuredCycle(data.lastReading, next, data.lagSinceReading, len);
		if (measured > 0 && ModConfig.get().cycleAuto) {
			data.learnedCycleMs = measured;
			GreenhouseTool.LOGGER.info("[Greenhouse Tool] Growth cycle learnt: {} ms", measured);
		}
		data.stageAnchor = next;
		data.lastReading = next;
		data.lagSinceReading = 0;
		TrackerData.save();
	}

	private static long lastGameTime = -1, lastGameReal;
	private static Object lastLevel;
	private static long unsavedLag;

	/**
	 * While you're in the Garden: real time the server didn't tick (lag) delays the greenhouse by as much, so the next
	 * stage moves back. Summed over time this is exact (real time passed minus server ticks · 50 ms).
	 */
	private static void followServerTicks(long now) {
		if (CLIENT.level == null) {
			lastGameTime = -1;
			return;
		}
		boolean inGarden = SkyblockerBridge.isInGarden();
		long gameTime = CLIENT.level.getGameTime();
		TrackerData data = TrackerData.get();
		if (inGarden && lastGameTime >= 0 && lastLevel == CLIENT.level && data.stageAnchor > 0) {
			long lag = GrowthClock.lag(now - lastGameReal, gameTime - lastGameTime);
			if (lag != 0) {
				data.stageAnchor += lag;
				data.lagSinceReading += lag;
				unsavedLag += Math.abs(lag);
			}
		}
		lastGameTime = inGarden ? gameTime : -1;
		lastGameReal = now;
		lastLevel = CLIENT.level;
		if (unsavedLag > 5_000) {
			unsavedLag = 0;
			TrackerData.save();
		}
	}

	/** Next growth-stage tick, or -1 if you haven't opened the Plant Diagnostics menu yet. */
	public static long nextStageAt(long now) {
		long anchor = TrackerData.get().stageAnchor;
		if (anchor <= 0) return -1;
		long len = ModConfig.get().cycleMillis();
		if (now <= anchor) return anchor - ((anchor - now) / len) * len;
		return anchor + ((now - anchor) / len + 1) * len;
	}

	/**
	 * When to come back: {@code every} growth stages after the stage your last harvest fell in (the login frequency the
	 * flow is ranked at). -1 before the first logged harvest.
	 */
	public static long nextHarvestAt() {
		TrackerData.Session last = TrackerData.get().last();
		if (last == null) return -1;
		long len = ModConfig.get().cycleMillis();
		int every = ModConfig.get().every;
		long base = last.start;
		long anchor = TrackerData.get().stageAnchor;
		if (anchor > 0) {
			long tick = anchor + Math.floorDiv(base - anchor, len) * len;
			return tick + every * len;
		}
		return base + every * len;
	}

	private static void checkAlert(long now) {
		if (!ModConfig.get().alertWhenReady || open != null) return;
		long at = nextHarvestAt();
		TrackerData.Session last = TrackerData.get().last();
		// Once per harvest: keyed by the last harvest itself, not by the time (that moves a little with server lag and
		// every timer correction), and saved, so a restart or relog doesn't send it again
		if (at <= 0 || now < at || last == null || CLIENT.player == null || TrackerData.get().harvestReminderFor == last.start) return;
		TrackerData.get().harvestReminderFor = last.start;
		TrackerData.save();
		if (now - at > 3_600_000L) return; // don't nag about long-missed harvests on login
		CLIENT.player.sendSystemMessage(Component.literal("[Greenhouse Tool] ").withStyle(ChatFormatting.DARK_GREEN)
				.append(Component.literal("Time to harvest your greenhouse!").withStyle(ChatFormatting.GREEN)));
		Platform.pling();
	}
}
