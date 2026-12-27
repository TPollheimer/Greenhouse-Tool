package at.tpollheimer.greenhousetool.plants;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;
import at.tpollheimer.greenhousetool.util.Fmt;

/**
 * One short chat message when you join SkyBlock: per greenhouse, what's fully grown, what needs water and what's
 * about to decay (counted forward from when you last saw each plot). Click it for {@code /ght plots}. Once per
 * connection, a few seconds after SkyBlock is detected; nothing if there's nothing to say.
 */
public final class LoginSummary {
	/** What "soon" means for water (runs dry within) and decay (attempt within). */
	static final long WATER_SOON = 6 * 3_600_000L, DECAY_SOON = 24 * 3_600_000L;

	private static Object connection;
	private static long onSkyblockSince;
	private static boolean sent;

	private LoginSummary() {
	}

	/** Every tick. */
	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		Object conn = mc.getConnection();
		if (conn != connection) { // new server (or disconnected): send again next time
			connection = conn;
			sent = false;
			onSkyblockSince = 0;
		}
		if (sent || conn == null || mc.player == null || !ModConfig.get().loginSummary) return;
		if (!SkyblockerBridge.isOnSkyblock()) {
			onSkyblockSince = 0;
			return;
		}
		long now = System.currentTimeMillis();
		if (onSkyblockSince == 0) onSkyblockSince = now;
		if (now - onSkyblockSince < 6_000 || !ProfileData.ready()) return; // join messages first; and this profile's data
		sent = true;
		Component msg = message(now);
		if (msg != null) mc.player.sendSystemMessage(msg);
	}

	/** One plot's line: {plot number, grown, need water, decay soon, how many of those for sure, soonest decay ms from now or -1}. */
	record PlotLine(int plot, int grown, int water, int decay, int sure, long decayIn) {
		boolean empty() {
			return grown == 0 && water == 0 && decay == 0;
		}
	}

	static List<PlotLine> lines(List<Greenhouses.Snapshot> plots, long now) {
		List<PlotLine> out = new ArrayList<>();
		for (Greenhouses.Snapshot s : plots) {
			int grown = 0, water = 0, decay = 0, sure = 0;
			long decayIn = -1;
			java.util.Set<String> dry = new java.util.HashSet<>();
			for (PlantEvents.Event e : s.events) {
				if (e.kind() == PlantEvents.Kind.DRY && e.at() - now <= WATER_SOON) dry.add(e.key());
				if (e.kind() == PlantEvents.Kind.DECAY && e.at() - now <= DECAY_SOON) {
					decay++;
					if (e.text().endsWith(PlantEvents.WILL_DECAY)) sure++;
					long in = Math.max(0, e.at() - now);
					if (decayIn < 0 || in < decayIn) decayIn = in;
				}
			}
			for (Greenhouses.PlantSnap p : s.plants) {
				if (Greenhouses.ready(s, p, now)) grown++;
				if (p.placed) continue;
				int stage = Greenhouses.stageNow(s, p, now);
				if (stage >= p.max) continue;
				Double w = Greenhouses.waterNow(s, p, now);
				if ((w != null && w <= WaterModel.HALT) || dry.contains(p.key)) water++;
			}
			out.add(new PlotLine(s.number, grown, water, decay, sure, decayIn));
		}
		return out;
	}

	/** "31 will decay", "6 may decay" or "31 will decay, 6 may". */
	public static String decayText(int decay, int sure) {
		if (sure <= 0) return decay + " may decay";
		return sure + " will decay" + (decay > sure ? ", " + (decay - sure) + " may" : "");
	}

	static Component message(long now) {
		List<PlotLine> lines = lines(Greenhouses.all(), now);
		lines.removeIf(PlotLine::empty);
		if (lines.isEmpty()) return null;
		MutableComponent msg = Component.literal("[Greenhouse Tool] ").withStyle(ChatFormatting.DARK_GREEN)
				.append(Component.literal("Your greenhouses:").withStyle(ChatFormatting.GRAY));
		for (PlotLine l : lines) {
			MutableComponent line = Component.literal("\n Plot " + l.plot() + ": ").withStyle(ChatFormatting.AQUA);
			boolean first = true;
			if (l.grown() > 0) {
				line.append(Component.literal(l.grown() + " ready to harvest").withStyle(ChatFormatting.GREEN));
				first = false;
			}
			if (l.water() > 0) {
				if (!first) line.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY));
				line.append(Component.literal(l.water() + " need water").withStyle(ChatFormatting.BLUE));
				first = false;
			}
			if (l.decay() > 0) {
				if (!first) line.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY));
				String when = l.decayIn() <= 0 ? "now" : "in " + Fmt.duration(l.decayIn());
				line.append(Component.literal(decayText(l.decay(), l.sure()) + " (" + when + ")").withStyle(ChatFormatting.RED));
			}
			msg.append(line);
		}
		String total = Greenhouses.readyTotal(Greenhouses.all(), now);
		if (total != null) msg.append(Component.literal("\n " + total).withStyle(ChatFormatting.GREEN));
		msg.append(Component.literal("\n Estimated from your last visit · click for /ght plots").withStyle(ChatFormatting.DARK_GRAY));
		return msg.withStyle(style -> style.withClickEvent(new ClickEvent.RunCommand("/ght plots"))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("Open all greenhouses"))));
	}
}
