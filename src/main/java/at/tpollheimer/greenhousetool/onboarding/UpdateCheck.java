package at.tpollheimer.greenhousetool.onboarding;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.config.ModConfig;

/**
 * Asks GitHub once per launch for the newest release and says so in chat, once per version, with a link. It never
 * downloads or installs anything.
 */
public final class UpdateCheck {
	private static final String API = "https://api.github.com/repos/TPollheimer/Greenhouse-Tool/releases/latest";
	public static final String PAGE = "https://github.com/TPollheimer/Greenhouse-Tool/releases/latest";

	private static boolean asked;
	private static volatile String found;

	private UpdateCheck() {
	}

	/** Every tick once you've been in a world for a few seconds. */
	static void tick() {
		if (!ModConfig.get().updateNotice) return;
		if (!asked) {
			asked = true;
			ask();
			return;
		}
		String version = found;
		Minecraft mc = Minecraft.getInstance();
		if (version == null || mc.player == null) return;
		found = null;
		if (version.equals(ModConfig.get().updateNoticeFor)) return; // said already
		ModConfig.get().updateNoticeFor = version;
		ModConfig.save();
		mc.player.sendSystemMessage(Component.literal("[Greenhouse Tool] ").withStyle(ChatFormatting.DARK_GREEN)
				.append(Component.literal("Version " + version + " is out (you have " + Changelog.plain(GreenhouseTool.version()) + "). ").withStyle(ChatFormatting.GRAY))
				.append(Component.literal("[Download]").withStyle(st -> st.withColor(ChatFormatting.AQUA).withUnderlined(true)
						.withClickEvent(new ClickEvent.OpenUrl(URI.create(PAGE))).withHoverEvent(new HoverEvent.ShowText(Component.literal("Opens the release page on GitHub"))))));
	}

	private static void ask() {
		HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
		http.sendAsync(HttpRequest.newBuilder(URI.create(API)).timeout(Duration.ofSeconds(20)).header("Accept", "application/vnd.github+json")
				.header("User-Agent", "Greenhouse-Tool").GET().build(), HttpResponse.BodyHandlers.ofString())
				.thenAccept(r -> {
					if (r.statusCode() == 200) found = newer(r.body(), GreenhouseTool.version());
				}).exceptionally(e -> null); // offline: no matter, next launch asks again
	}

	/** The release's version if it's newer than {@code mine} ("1.22.0+26.3") and has a jar for the same Minecraft; else null. */
	static String newer(String json, String mine) {
		try {
			int plus = mine.indexOf('+');
			if (plus < 0) return null; // a development build
			JsonObject o = JsonParser.parseString(json).getAsJsonObject();
			String version = o.get("tag_name").getAsString().replaceFirst("^v", "");
			if (!version.matches("\\d+\\.\\d+\\.\\d+") || Changelog.compare(version, mine) <= 0) return null;
			String jar = version + mine.substring(plus) + ".jar";
			for (JsonElement a : o.getAsJsonArray("assets")) if (a.getAsJsonObject().get("name").getAsString().endsWith(jar)) return version;
			return null; // its jars aren't up yet, or not for this Minecraft
		} catch (RuntimeException e) {
			return null;
		}
	}
}
