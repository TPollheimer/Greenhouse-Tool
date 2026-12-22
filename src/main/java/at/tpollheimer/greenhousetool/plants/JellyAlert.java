package at.tpollheimer.greenhousetool.plants;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;

/**
 * Magic Jellybean at 108/120: time to switch to the Jellybean + Chorus layout. A title with a sound, a chat line, a
 * countdown in the tracker HUD and a different label colour. Once per plant.
 */
public final class JellyAlert {
	public static final String CROP = "Magic Jellybean";
	public static final int STAGE = 108;
	private static final long TITLE_MS = 3500;

	private static final Set<String> alerted = new HashSet<>();
	private static long titleUntil;
	private static String titleSub = "";
	/** Earliest time a growing jellybean on this plot reaches 108 (0 = one has, -1 = none growing). */
	private static volatile long eta = -1;

	private JellyAlert() {
	}

	public static long eta() {
		return eta;
	}

	public static boolean reached(StageTable.Crop crop, int stage) {
		return CROP.equals(crop.name()) && stage >= STAGE;
	}

	/** Called with every growing jellybean found and the time it gets to 108 (0 if it has). */
	static void update(long earliest) {
		eta = earliest;
	}

	/** A jellybean at {@code key} is at 108 or more (for sure). */
	static void reachedAt(String key, int x, int z) {
		if (!ModConfig.get().jellyAlert || !alerted.add(key)) return;
		Minecraft mc = Minecraft.getInstance();
		titleUntil = System.currentTimeMillis() + TITLE_MS;
		titleSub = "Switch to the Jellybean + Chorus plot";
		Platform.pling();
		if (mc.player != null) {
			mc.player.sendSystemMessage(Component.literal("[Greenhouse Tool] ").withStyle(ChatFormatting.DARK_GREEN)
					.append(Component.literal("Magic Jellybean reached " + STAGE + "/120").withStyle(ChatFormatting.LIGHT_PURPLE))
					.append(Component.literal(" (row " + (z + 1) + ", column " + (x + 1) + "): time for the Jellybean + Chorus plot.")
							.withStyle(ChatFormatting.GRAY)));
		}
	}

	/** The plant is gone (harvested): it can alert again when a new one gets there. */
	static void forget(String key) {
		alerted.remove(key);
	}

	public static void render(Gfx g) {
		if (System.currentTimeMillis() > titleUntil) return;
		String title = "JELLYBEAN " + STAGE + "/120";
		int w = Platform.guiWidth(), h = Platform.guiHeight();
		g.push();
		g.translate(w / 2f, h / 3f);
		g.scale(3f);
		g.text(title, -g.width(title) / 2, -9, 0xFFFF55FF, true);
		g.pop();
		g.text(titleSub, (w - g.width(titleSub)) / 2, h / 3 + 6, 0xFFFFFFFF, true);
	}
}
