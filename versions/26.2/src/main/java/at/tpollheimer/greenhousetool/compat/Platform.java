package at.tpollheimer.greenhousetool.compat;

import java.util.function.Consumer;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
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

	public static Key registerNamedKey(String namespace, String translationKey, int defaultKey) {
		if (category == null) category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(namespace, "main"));
		KeyMapping key = KeyMappingHelper.registerKeyMapping(new KeyMapping(translationKey, defaultKey, category));
		return new Key(key::consumeClick, () -> key.isUnbound() ? "" : key.getTranslatedKeyMessage().getString());
	}
}
