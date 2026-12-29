package at.tpollheimer.greenhousetool.traps;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.decoration.ArmorStand;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;
import at.tpollheimer.greenhousetool.plants.ProfileData;
import at.tpollheimer.greenhousetool.util.Fmt;
import at.tpollheimer.greenhousetool.util.SafeFiles;

/**
 * A chat line when your pest traps are full, wherever you are on SkyBlock, and a reminder until you've emptied them.
 * It reads the tab list the game shows you in the Garden and counts on from there; nothing is asked or sent.
 */
public final class Traps {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	/** The tab list still shows the last island for a moment after a warp. */
	private static final long ARRIVE_MS = 5_000;

	private static TrapTimer timer = new TrapTimer();
	private static TrapTimer.Reading last;
	private static final java.util.Set<String> MENUS = java.util.Set.of("Pest Trap", "Mouse Trap", "Vermin Trap");
	private static boolean menuOpen;
	private static int menuTrap;
	private static long inGardenSince, onSkyblockSince;

	private Traps() {
	}

	/** Every tick: did you open a trap? */
	public static void watchMenu() {
		boolean open = Platform.screen() instanceof AbstractContainerScreen<?> s
				&& MENUS.contains(String.valueOf(ChatFormatting.stripFormatting(s.getTitle().getString())).trim());
		if (open == menuOpen) return;
		menuOpen = open; // counted when it opens and again when it closes: that's when you've emptied it
		if (!ModConfig.get().trapAlert || !ProfileData.ready() || !SkyblockerBridge.isInGarden()) return;
		if (open) menuTrap = nearestTrap();
		if (timer.opened(menuTrap, System.currentTimeMillis())) save();
	}

	/** The number over the closest trap, 0 if there's none within reach. */
	private static int nearestTrap() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) return 0;
		int trap = 0;
		double best = 8 * 8;
		for (var e : mc.level.entitiesForRendering()) {
			if (!(e instanceof ArmorStand) || e.getCustomName() == null) continue;
			int n = TrapTimer.labelNumber(String.valueOf(ChatFormatting.stripFormatting(e.getCustomName().getString())));
			double d = e.distanceToSqr(mc.player);
			if (n > 0 && d < best) {
				best = d;
				trap = n;
			}
		}
		return trap;
	}

	/** Once a second. */
	public static void tick(long now) {
		if (!ModConfig.get().trapAlert || !ProfileData.ready() || !SkyblockerBridge.isOnSkyblock()) {
			inGardenSince = onSkyblockSince = 0;
			timer.left();
			last = null;
			return;
		}
		if (onSkyblockSince == 0) onSkyblockSince = now;
		boolean garden = SkyblockerBridge.isInGarden();
		if (!garden) {
			if (inGardenSince != 0) {
				timer.left();
				last = null;
				save();
			}
			inGardenSince = 0;
		} else {
			if (inGardenSince == 0) inGardenSince = now;
			if (now - inGardenSince < ARRIVE_MS) return;
			TrapTimer.Reading r = TrapTimer.Reading.parse(tabList());
			// The same twice in a row: not caught in the middle of an update
			if (r != null && r.equals(last) && timer.read(r, now)) save();
			last = r;
		}
		if (now - onSkyblockSince < 2 * ARRIVE_MS) return; // let the join messages pass first
		TrapTimer.Alert a = timer.due(now, garden, ModConfig.get().trapReminder * TrapTimer.MINUTE);
		if (a != null) say(a, garden);
	}

	private static List<String> tabList() {
		List<String> out = new ArrayList<>();
		var connection = Minecraft.getInstance().getConnection();
		if (connection == null) return out;
		for (PlayerInfo p : connection.getListedOnlinePlayers()) {
			Component name = p.getTabListDisplayName();
			if (name != null) out.add(ChatFormatting.stripFormatting(name.getString()));
		}
		return out;
	}

	private static void say(TrapTimer.Alert a, boolean garden) {
		Platform.message(message(a, garden));
		Platform.pling();
	}

	static MutableComponent message(TrapTimer.Alert a, boolean garden) {
		boolean one = a.traps().size() == 1;
		MutableComponent line = Component.literal("[Greenhouse Tool] ").withStyle(ChatFormatting.DARK_GREEN)
				.append(Component.literal((one ? "Trap " : "Traps ") + TrapTimer.names(a.traps()) + (a.seen() ? one ? " is full." : " are full." : " should be full by now."))
						.withStyle(ChatFormatting.GOLD));
		if (!garden) line.append(button(" [Garden]", ChatFormatting.AQUA, "/warp garden", "Warp to your Garden"));
		if (ModConfig.get().trapReminder > 0) line.append(button(" [Stop]", ChatFormatting.GRAY, "/ght traps stop", "No more reminders until they fill up again"));
		return line;
	}

	private static Component button(String text, ChatFormatting colour, String command, String hover) {
		return Component.literal(text).withStyle(st -> st.withColor(colour).withClickEvent(new ClickEvent.RunCommand(command))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
	}

	public static String stop() {
		timer.stop();
		return "No more reminders until your traps fill up again.";
	}

	/** For /ght traps: each trap, and how long they take. */
	public static List<String> status(long now) {
		List<String> out = new ArrayList<>();
		if (!ModConfig.get().trapAlert) out.add("Trap reminders are off (Settings → Pest traps).");
		if (timer.traps.isEmpty()) {
			out.add("No traps seen yet. Go to your Garden once, with the Pest Traps widget on (/tablist).");
			return out;
		}
		timer.traps.forEach((n, t) -> {
			long at = timer.fullAt(t);
			out.add("Trap #" + n + ": " + (at == 0 ? "full" : at < 0 ? "no bait" : at <= now ? "should be full" : "full in about " + Fmt.duration(at - now)));
		});
		out.add("They take about " + Fmt.duration(timer.fillMs) + (timer.learned ? " (learned from your traps)." : " (a guess until the mod has seen yours fill up)."));
		return out;
	}

	private static Path file() {
		Path dir = ProfileData.dir();
		return dir == null ? null : dir.resolve("traps.json");
	}

	public static void load() {
		timer = new TrapTimer();
		timer.afterLoad();
		last = null;
		inGardenSince = 0;
		Path f = file();
		if (f == null || !Files.exists(f)) return;
		try (Reader r = Files.newBufferedReader(f)) {
			TrapTimer t = GSON.fromJson(r, TrapTimer.class);
			if (t != null && t.traps != null) {
				t.afterLoad();
				timer = t;
			}
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Couldn't read traps.json: {}", e.toString());
		}
	}

	public static void save() {
		Path f = file();
		if (f == null) return;
		try {
			SafeFiles.write(f, GSON.toJson(timer));
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Couldn't save traps.json: {}", e.toString());
		}
	}
}
