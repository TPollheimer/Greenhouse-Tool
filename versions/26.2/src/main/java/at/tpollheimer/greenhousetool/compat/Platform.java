package at.tpollheimer.greenhousetool.compat;

import java.util.function.Consumer;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;

/** Small version-specific helpers (Minecraft 26.2). */
public final class Platform {
	public static final String MC_VERSION = "26.2";
	private static KeyMapping.Category category;

	private Platform() {
	}

	public static Screen screen() {
		return Minecraft.getInstance().gui.screen();
	}

	/** Puts the real (system) cursor at this point of the window. */
	public static void warpCursor(double x, double y) {
		var w = Minecraft.getInstance().getWindow();
		org.lwjgl.glfw.GLFW.glfwSetCursorPos(w.handle(), x, y);
	}

	public static void setScreen(Screen screen) {
		Minecraft.getInstance().gui.setScreen(screen);
	}

	public static void copy(String text) {
		Minecraft.getInstance().keyboardHandler.setClipboard(text);
	}

	public static void openUri(String uri) {
		Util.getPlatform().openUri(uri);
	}

	/** Runs a client command (Fabric handles it locally; nothing is sent to the server for client commands). */
	public static void runCommand(String command) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) mc.player.connection.sendCommand(command);
	}

	public static void message(Component text) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) mc.player.sendSystemMessage(text);
	}

	public static void pling() {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0f, 1.0f));
	}

	/** Draws {@code renderer} on the HUD every frame. */
	public static void registerHud(String namespace, String path, Consumer<Gfx> renderer) {
		HudElementRegistry.attachElementAfter(VanillaHudElements.TITLE_AND_SUBTITLE, Identifier.fromNamespaceAndPath(namespace, path),
				(graphics, delta) -> renderer.accept(new Gfx(graphics)));
	}

	/** Registers a key binding; the returned supplier is true once per press. */
	/** Key code for "not bound" (the player can bind it in Controls). */
	public static final int UNBOUND = -1;

	/** A keybind: {@code pressed} consumes one press; {@code name} is the bound key as shown in Controls, or "" when unbound. */
	public record Key(BooleanSupplier pressed, Supplier<String> name) {
	}

	public static BooleanSupplier registerKey(String namespace, String translationKey, int defaultKey) {
		return registerNamedKey(namespace, translationKey, defaultKey).pressed();
	}

	/** A key that counts while it's held down (not a click). */
	public static BooleanSupplier registerHeldKey(String namespace, String translationKey, int defaultKey) {
		if (category == null) category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(namespace, "main"));
		KeyMapping key = KeyMappingHelper.registerKeyMapping(new KeyMapping(translationKey, defaultKey, category));
		return key::isDown;
	}

	public static Key registerNamedKey(String namespace, String translationKey, int defaultKey) {
		if (category == null) category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(namespace, "main"));
		KeyMapping key = KeyMappingHelper.registerKeyMapping(new KeyMapping(translationKey, defaultKey, category));
		return new Key(key::consumeClick, () -> key.isUnbound() ? "" : key.getTranslatedKeyMessage().getString());
	}

	/** True while the chat box is open (the mouse is free, so HUD buttons can be clicked). */
	public static boolean chatOpen() {
		return screen() instanceof ChatScreen;
	}

	/** The mouse position in GUI coordinates (the same ones HUD drawing uses). */
	public static double[] mouseGui() {
		Minecraft mc = Minecraft.getInstance();
		var window = mc.getWindow();
		double x = mc.mouseHandler.xpos() * window.getGuiScaledWidth() / Math.max(1, window.getScreenWidth());
		double y = mc.mouseHandler.ypos() * window.getGuiScaledHeight() / Math.max(1, window.getScreenHeight());
		return new double[] {x, y};
	}

	/** Left clicks while chat is open go to {@code handler} first; returning true swallows the click. */
	public static void onChatClick(BiPredicate<Double, Double> handler) {
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof ChatScreen)) return;
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> !(event.button() == 0 && handler.test(event.x(), event.y())));
		});
	}

	/** Minecraft's Controls → Key Binds screen. */
	public static void openKeyBinds(Screen parent) {
		Minecraft mc = Minecraft.getInstance();
		setScreen(new KeyBindsScreen(parent, mc.options));
	}

	/** Screen size in GUI coordinates (what HUD drawing uses). */
	public static int guiWidth() {
		return Minecraft.getInstance().getWindow().getGuiScaledWidth();
	}

	public static int guiHeight() {
		return Minecraft.getInstance().getWindow().getGuiScaledHeight();
	}

	/** Plays one of Minecraft's own sounds by id ("minecraft:entity.arrow.hit_player"), only for you. */
	public static void playSound(String id, float pitch, float volume) {
		try {
			Identifier key = Identifier.parse(id);
			var sound = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getValue(key);
			// Sounds from a resource pack (e.g. greenhouse_tool:meme.clip1) aren't registered: play them by name
			if (sound == null) sound = net.minecraft.sounds.SoundEvent.createVariableRangeEvent(key);
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
		} catch (RuntimeException ignored) {
			// unknown sound: stay quiet
		}
	}

	/** True if a sound with this id exists (a vanilla one, or one from an enabled resource pack). */
	public static boolean hasSound(String id) {
		try {
			return Minecraft.getInstance().getSoundManager().getSoundEvent(Identifier.parse(id)) != null;
		} catch (RuntimeException e) {
			return false;
		}
	}
}
