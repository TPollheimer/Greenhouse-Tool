package at.tpollheimer.greenhousetool.compat;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * Every drawing call the mod makes goes through here. When Minecraft renames or changes its GUI drawing API, this is
 * the file to update (one copy per supported version under versions/&lt;mc&gt;/).
 * Minecraft 26.2: {@link GuiGraphicsExtractor}.
 */
public final class Gfx {
	private final GuiGraphicsExtractor g;
	public final Font font;

	public Gfx(GuiGraphicsExtractor g) {
		this.g = g;
		this.font = Minecraft.getInstance().font;
	}

	public void fill(int x0, int y0, int x1, int y1, int argb) {
		if ((argb >>> 24) == 0 || x1 <= x0 || y1 <= y0) return;
		g.fill(x0, y0, x1, y1, argb);
	}

	public void gradient(int x0, int y0, int x1, int y1, int top, int bottom) {
		if (((top | bottom) >>> 24) == 0) return;
		g.fillGradient(x0, y0, x1, y1, top, bottom);
	}

	public void text(String s, int x, int y, int argb, boolean shadow) {
		if ((argb >>> 24) == 0) return;
		g.text(font, s, x, y, argb, shadow);
	}

	public void text(Component s, int x, int y, int argb, boolean shadow) {
		g.text(font, s, x, y, argb, shadow);
	}

	public void text(FormattedCharSequence s, int x, int y, int argb, boolean shadow) {
		g.text(font, s, x, y, argb, shadow);
	}

	public int width(String s) {
		return font.width(s);
	}

	public int width(FormattedCharSequence s) {
		return font.width(s);
	}

	public int lineHeight() {
		return font.lineHeight;
	}

	/** An item icon scaled to {@code size} pixels (16 = normal). */
	public void item(ItemStack stack, int x, int y, int size) {
		if (stack == null || stack.isEmpty()) return;
		if (size == 16) {
			g.item(stack, x, y);
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(size / 16f, size / 16f);
		g.item(stack, 0, 0);
		g.pose().popMatrix();
	}

	public void scissor(int x0, int y0, int x1, int y1) {
		g.enableScissor(x0, y0, x1, y1);
	}

	public void endScissor() {
		g.disableScissor();
	}

	public void push() {
		g.pose().pushMatrix();
	}

	public void pop() {
		g.pose().popMatrix();
	}

	public void translate(float x, float y) {
		g.pose().translate(x, y);
	}

	public void scale(float s) {
		g.pose().scale(s, s);
	}

	public void scaleXY(float sx, float sy) {
		g.pose().scale(sx, sy);
	}

	public void rotateDegrees(float degrees) {
		g.pose().rotate((float) Math.toRadians(degrees));
	}

	public void tooltip(List<Component> lines, int mouseX, int mouseY) {
		g.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY);
	}

	/** Word-wraps plain text; blank lines are kept. */
	public List<FormattedCharSequence> wrap(String text, int width) {
		List<FormattedCharSequence> out = new ArrayList<>();
		for (String para : text.split("\n", -1)) {
			if (para.isBlank()) out.add(FormattedCharSequence.EMPTY);
			else out.addAll(font.split(Component.literal(para), Math.max(20, width)));
		}
		return out;
	}

	public String clip(String s, int width) {
		if (width <= 0) return "";
		if (font.width(s) <= width) return s;
		return font.plainSubstrByWidth(s, Math.max(0, width - font.width("…"))) + "…";
	}
}
