package at.tpollheimer.greenhousetool.compat;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Base for the mod's screens, so they never touch Minecraft's version-specific screen hooks directly.
 * Minecraft 26.3: extractRenderState / MouseButtonEvent / KeyEvent.
 */
public abstract class BaseScreen extends Screen {
	public static final int KEY_UP = InputConstants.KEY_UP;
	public static final int KEY_DOWN = InputConstants.KEY_DOWN;
	public static final int KEY_ESCAPE = InputConstants.KEY_ESCAPE;
	public static final int KEY_LEFT = InputConstants.KEY_LEFT;
	public static final int KEY_RIGHT = InputConstants.KEY_RIGHT;
	public static final int KEY_ENTER = InputConstants.KEY_RETURN;
	public static final int KEY_R = InputConstants.KEY_R;

	protected BaseScreen(Component title) {
		super(title);
	}

	/** Draws below the vanilla widgets (text boxes). */
	protected abstract void draw(Gfx g, int mouseX, int mouseY, float delta);

	/** Draws above the vanilla widgets (tooltips, toasts). */
	protected void drawOverlay(Gfx g, int mouseX, int mouseY, float delta) {
	}

	protected boolean click(double x, double y, int button) {
		return false;
	}

	protected boolean scroll(double x, double y, double amount) {
		return false;
	}

	protected boolean key(int keyCode) {
		return false;
	}

	/** Like {@link #key(int)}, also telling whether Shift is held. */
	protected boolean key(int keyCode, boolean shift) {
		return key(keyCode);
	}

	/**
	 * A key by its Minecraft name ("key.keyboard.a", the same on every version) with the modifiers held as HID bits
	 * (Ctrl 1, Shift 2, Alt 4). Asked before {@link #key(int, boolean)}.
	 */
	protected boolean keyNamed(String name, int hidModifiers) {
		return false;
	}

	protected boolean release(double x, double y, int button) {
		return false;
	}

	@Override
	public final void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		Gfx g = new Gfx(graphics);
		draw(g, mouseX, mouseY, delta);
		super.extractRenderState(graphics, mouseX, mouseY, delta);
		drawOverlay(g, mouseX, mouseY, delta);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (click(event.x(), event.y(), event.button())) return true;
		return super.mouseClicked(event, doubled);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (release(event.x(), event.y(), event.button())) return true;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (scroll(x, y, scrollY)) return true;
		return super.mouseScrolled(x, y, scrollX, scrollY);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int mods = (event.hasControlDown() ? 1 : 0) | (event.hasShiftDown() ? 2 : 0) | (event.hasAltDown() ? 4 : 0);
		if (keyNamed(InputConstants.getKey(event).getName(), mods)) return true;
		if (key(event.key(), (event.modifiers() & 1) != 0)) return true; // 1 = GLFW_MOD_SHIFT
		return super.keyPressed(event);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** True while a text box on this screen has keyboard focus. */
	protected boolean typing() {
		return getFocused() instanceof net.minecraft.client.gui.components.EditBox box && box.isFocused();
	}
}
