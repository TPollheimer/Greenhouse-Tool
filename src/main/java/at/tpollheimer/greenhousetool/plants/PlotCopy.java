package at.tpollheimer.greenhousetool.plants;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.data.Layout;
import at.tpollheimer.greenhousetool.data.LayoutEncoder;
import at.tpollheimer.greenhousetool.flow.FlowFollow;

/**
 * A greenhouse as a SkyShards layout: what you'd place becomes a plant of the layout, each mutation that's still
 * growing becomes a target (an empty spot it spawns in). Copied as a SkyShards Designer link, which Skyblocker's
 * paste and the Designer both read.
 */
public final class PlotCopy {
	/** What was copied: the link, plants to place, mutation spots. */
	public record Copied(String link, int plants, int targets) {
	}

	private PlotCopy() {
	}

	/** The plot's plants as layout placements (things layouts don't have, like Devourer roots, are left out). */
	public static List<Layout.Placement> placements(Greenhouses.Snapshot s) {
		List<Layout.Placement> out = new ArrayList<>();
		for (Greenhouses.PlantSnap p : s.plants) {
			String id = FlowFollow.idOf(p.crop);
			if (id == null) continue;
			boolean target = isTarget(p.mutation, p.placed, p.from, p.max);
			out.add(new Layout.Placement(id, target, p.z, p.x, Math.max(1, p.w)));
		}
		return out;
	}

	/** A mutation that's still growing spawned there: a target. Grown and placed ones, and base crops, are planted. */
	public static boolean isTarget(boolean mutation, boolean placed, int stage, int max) {
		return mutation && !placed && stage < max;
	}

	/** The plot's layout, or null if nothing on it fits a layout. */
	public static Copied of(Greenhouses.Snapshot s) {
		List<Layout.Placement> list = placements(s);
		String code = LayoutEncoder.encode(list);
		if (code == null) return null;
		int targets = 0;
		for (Layout.Placement p : list) if (p.target()) targets++;
		return new Copied(LayoutEncoder.designerLink(code), list.size() - targets, targets);
	}

	/** Copies it to the clipboard and says so in chat (with the Designer link to click); the line for a toast. */
	public static String copy(Greenhouses.Snapshot s) {
		Copied c = of(s);
		if (c == null) return "Nothing on this plot to copy.";
		Platform.copy(c.link());
		String plot = s.number > 0 ? "Plot " + s.number : "This plot";
		String what = c.plants() + " to plant" + (c.targets() > 0 ? ", " + c.targets() + " mutation spot" + (c.targets() == 1 ? "" : "s") : "");
		Platform.message(Component.literal("[Greenhouse Tool] ").withStyle(ChatFormatting.DARK_GREEN)
				.append(Component.literal(plot + " copied as a layout (" + what + "). Paste it with Skyblocker or ").withStyle(ChatFormatting.GRAY))
				.append(Component.literal("[open it in the Designer]").withStyle(st -> st.withColor(ChatFormatting.AQUA)
						.withClickEvent(new ClickEvent.OpenUrl(java.net.URI.create(c.link())))
						.withHoverEvent(new HoverEvent.ShowText(Component.literal("Growing mutations are targets; the rest is what you plant"))))));
		return plot + " copied: " + what;
	}
}
