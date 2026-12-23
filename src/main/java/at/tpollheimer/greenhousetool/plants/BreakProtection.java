package at.tpollheimer.greenhousetool.plants;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;

/**
 * Stops you from breaking a plant by accident (rules from MagicAddons, GPL-3.0). It only holds back your own click on
 * this client: nothing is sent, nothing is done for you.
 * <ul>
 * <li>young chorus that isn't in the suggested break order (on by default);</li>
 * <li>mutations while the pest debuff is active (on by default);</li>
 * <li>mutations before they're harvestable (off by default);</li>
 * <li>mutations while your Farming Fortune is under a threshold (off by default).</li>
 * </ul>
 * A chorus that is in the break order can always be broken.
 */
public final class BreakProtection {
	/** Held (Left Alt unless rebound in Controls): the protection lets your click through. */
	public static java.util.function.BooleanSupplier bypassKey;

	private static final long MESSAGE_COOLDOWN_MS = 1_000;
	private static final Map<String, Long> lastMessage = new HashMap<>();

	private BreakProtection() {
	}

	/** True if breaking the block at {@code pos} should be held back (and says why, at most once a second). */
	public static boolean refuses(BlockPos pos) {
		if (bypassKey != null && bypassKey.getAsBoolean()) return false; // held: break anyway
		if (!SkyblockerBridge.isInGarden()) return false;
		StageMatcher.Found plant = PlantTimers.plantAt(pos.getX(), pos.getY(), pos.getZ());
		if (plant == null) return false;
		String why = reason(plant);
		if (why == null) return false;
		say(PlantTimers.key(plant), why);
		return true;
	}

	static String reason(StageMatcher.Found plant) {
		ModConfig cfg = ModConfig.get();
		StageTable.Crop crop = plant.crop();
		String name = crop.name();
		int stage = PlantTimers.stageNow(plant);
		boolean youngChorus = PlotInfo.CHORUS.equals(name) && !plant.placed() && stage < crop.maxStage();
		if (youngChorus && PlotInfo.inBreakOrder(PlantTimers.key(plant))) return null; // that's the suggestion
		if (youngChorus && cfg.protectChorusOrder) return "Prevented breaking " + name + ", it isn't in the break order";

		if (cfg.protectUnripe && (crop.mutation()) && !plant.placed() && stage < harvestStage(crop)) {
			return "Prevented breaking " + name + ", it isn't harvestable yet (" + stage + "/" + crop.maxStage() + ")";
		}
		if (!crop.mutation() || plant.placed()) return null;
		if (cfg.protectPests && pestDebuff()) return "Prevented breaking " + name + ", the pest debuff is active";
		if (cfg.protectFortune) {
			Integer fortune = farmingFortune();
			if (fortune == null) return "Prevented breaking " + name + ", Farming Fortune isn't in your tab list's Stats widget";
			if (fortune < cfg.fortuneThreshold) return "Prevented breaking " + name + ", " + fortune + " Farming Fortune is under your " + cfg.fortuneThreshold;
		}
		return null;
	}

	/** When a mutation counts as harvestable (MagicAddons' defaults: Jellybean and All-in Aloe 12, Glasscorn 7). */
	static int harvestStage(StageTable.Crop crop) {
		return switch (crop.name()) {
			case "Magic Jellybean", "All-in Aloe" -> 12;
			case "Glasscorn" -> 7;
			default -> crop.maxStage();
		};
	}

	/** The scoreboard's "Pests" line has red in it while pests lower your fortune. */
	public static boolean pestDebuff() {
		for (Component line : SkyblockerBridge.scoreboardLines()) {
			if (!line.getString().toLowerCase(java.util.Locale.ROOT).contains("pests")) continue;
			boolean[] red = {false};
			line.visit((Style style, String text) -> {
				TextColor c = style.getColor();
				TextColor redColour = TextColor.fromLegacyFormat(ChatFormatting.RED);
				if (c != null && redColour != null && c.getValue() == redColour.getValue()) red[0] = true;
				return Optional.empty();
			}, Style.EMPTY);
			if (red[0]) return true;
		}
		return false;
	}

	/** "Farming Fortune: ☘1,234" from the tab list's Stats widget, or null. */
	static Integer farmingFortune() {
		var lines = SkyblockerBridge.tabWidgetLines("Stats");
		if (lines == null) return null;
		for (String line : lines) {
			if (!line.contains("Farming Fortune")) continue;
			String digits = line.substring(line.indexOf("Farming Fortune") + 15).replaceAll("[^0-9]", "");
			if (!digits.isEmpty()) return Integer.parseInt(digits);
		}
		return null;
	}

	private static void say(String key, String text) {
		long now = System.currentTimeMillis();
		Long last = lastMessage.get(key);
		if (last != null && now - last < MESSAGE_COOLDOWN_MS) return;
		lastMessage.put(key, now);
		var player = Minecraft.getInstance().player;
		if (player == null) return;
		player.sendSystemMessage(Component.literal("[Greenhouse Tool] ").withStyle(ChatFormatting.DARK_GREEN)
				.append(Component.literal(text).withStyle(ChatFormatting.RED))
				.append(Component.literal(" (hold Left Alt to break anyway)").withStyle(ChatFormatting.GRAY)));
		GreenhouseTool.LOGGER.debug(text);
	}
}
