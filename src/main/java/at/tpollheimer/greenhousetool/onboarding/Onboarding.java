package at.tpollheimer.greenhousetool.onboarding;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.config.ModConfig;

/**
 * A few seconds after you're first in a world each launch: a new player gets a welcome line offering the tour; after
 * an update, a line with what's new since the version you had before. Both are clickable chat lines, never a screen
 * that pops up by itself. Shown once.
 */
public final class Onboarding {
	private static long inWorldSince;
	private static boolean done;

	private Onboarding() {
	}

	public static void tick() {
		if (done) {
			UpdateCheck.tick();
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			inWorldSince = 0;
			return;
		}
		long now = System.currentTimeMillis();
		if (inWorldSince == 0) inWorldSince = now;
		if (now - inWorldSince < 8_000) return; // after the server's own join messages
		done = true;
		ModConfig cfg = ModConfig.get();
		String current = Changelog.plain(GreenhouseTool.version());
		String last = cfg.lastSeenVersion;
		if (last == null || last.isEmpty()) {
			// First start: the tour (anyone updating from before 1.16.0 has a config already: that's an update)
			boolean updatingFromOld = ModConfig.hadFile;
			cfg.lastSeenVersion = current;
			cfg.whatsNewSince = updatingFromOld ? "1.14.0" : current; // unknown old version: the last two
			ModConfig.save();
			mc.player.sendSystemMessage(updatingFromOld ? updated(current) : welcome());
			return;
		}
		if (current.equals("dev") || Changelog.compare(current, last) <= 0) return;
		cfg.whatsNewSince = last;
		cfg.lastSeenVersion = current;
		ModConfig.save();
		mc.player.sendSystemMessage(updated(current));
	}

	private static Component welcome() {
		return prefix().append(Component.literal("Welcome! New here? ").withStyle(ChatFormatting.GRAY))
				.append(button("[Take the tour]", "/ght tour", "A short tour of what the mod does, with examples"))
				.append(Component.literal(" (or later: /ght tour)").withStyle(ChatFormatting.DARK_GRAY));
	}

	private static Component updated(String version) {
		return prefix().append(Component.literal("Updated to " + version + ". ").withStyle(ChatFormatting.GRAY))
				.append(button("[What's new]", "/ght whatsnew", "Everything new since the version you had before"))
				.append(Component.literal(" ").append(button("[Tour]", "/ght tour", "A short tour of the whole mod")));
	}

	private static MutableComponent prefix() {
		return Component.literal("[Greenhouse Tool] ").withStyle(ChatFormatting.DARK_GREEN);
	}

	private static MutableComponent button(String text, String command, String hover) {
		return Component.literal(text).withStyle(style -> style.withColor(ChatFormatting.AQUA).withUnderlined(true)
				.withClickEvent(new ClickEvent.RunCommand(command)).withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
	}
}
