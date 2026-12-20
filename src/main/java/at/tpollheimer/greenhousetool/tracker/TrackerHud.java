package at.tpollheimer.greenhousetool.tracker;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;
import at.tpollheimer.greenhousetool.util.Fmt;

/** Small overlay: next growth stage, next harvest, today's and average profit. */
public final class TrackerHud {
	private TrackerHud() {
	}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft client = Minecraft.getInstance();
		ModConfig cfg = ModConfig.get();
		if (!cfg.hudEnabled || client.player == null) return;
		if (cfg.hudOnlyInGarden && !SkyblockerBridge.isInGarden()) return;

		List<String> lines = lines(System.currentTimeMillis());
		Font font = client.font;
		int w = 0;
		for (String l : lines) w = Math.max(w, font.width(l));
		int x = cfg.hudX, y = cfg.hudY;
		int h = lines.size() * 10 + 4;
		graphics.fill(x, y, x + w + 8, y + h, 0xA0101418);
		graphics.fill(x, y, x + 1, y + h, 0xFF3FB950);
		for (int i = 0; i < lines.size(); i++) graphics.text(font, lines.get(i), x + 5, y + 3 + i * 10, 0xFFFFFFFF, true);
	}

	public static List<String> lines(long now) {
		ModConfig cfg = ModConfig.get();
		TrackerData data = TrackerData.get();
		List<String> out = new ArrayList<>();
		out.add("§2Greenhouse" + (cfg.activeFlowTitle != null ? " §7· §f" + cfg.activeFlowTitle : ""));

		long stage = HarvestTracker.nextStageAt(now);
		out.add("§7Next stage: " + (stage < 0 ? "§8open Plant Diagnostics" : "§e" + Fmt.duration(stage - now)));

		if (HarvestTracker.sessionOpen()) {
			TrackerData.Session s = HarvestTracker.openSession();
			out.add("§aHarvesting… §6" + Fmt.coins(s.value()) + " §7(" + s.cells + " plants)");
		} else {
			long harvest = HarvestTracker.nextHarvestAt();
			String when;
			if (harvest < 0) when = "§8after your first harvest";
			else if (harvest <= now) when = "§a§lREADY";
			else when = "§e" + Fmt.duration(harvest - now);
			out.add("§7Next harvest: " + when + " §8(every " + cfg.every + ")");
		}

		long dayStart = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
		double today = data.valueSince(dayStart);
		double avg = data.perDay(7, now);
		out.add("§7Today: §6" + Fmt.coins(today) + " §7· 7d: §6" + Fmt.coins(avg) + "§7/d");
		if (cfg.activeFlowExpected > 0) out.add("§7Expected: §6" + Fmt.coins(cfg.activeFlowExpected) + "§7/d §8(SkyShards)");
		return out;
	}
}
