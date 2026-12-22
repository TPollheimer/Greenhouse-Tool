package at.tpollheimer.greenhousetool.meme;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;

/**
 * Meme option. Break a gemstone and a tabby cat mines it in the top-right corner for 3 seconds (the next gemstone
 * swaps in at once and restarts the timer; at the end the cat zooms into the camera). A Glossy Gemstone drop sets
 * off a 2016 MLG montage: a huge spinning Glossy, rotating rays, colour flicker, shaking, and chaos at the edges
 * (hitmarkers, airhorns, chips, soda, money, the eye, "OH MY GOD").
 * <p>
 * Purely on screen: nothing is sent to the server. All art is drawn here (no images from anywhere else), sounds are
 * Minecraft's own.
 */
public final class GemstoneMeme {
	private static final long CAT_MS = 3000, ZOOM_MS = 380, GLOSSY_MS = 10000;
	/** Your sounds (from the "Greenhouse Tool Meme Sounds" resource pack), if it's enabled. */
	private static final String[] PACK_SOUNDS = {"greenhouse_tool:meme.airhorn", "greenhouse_tool:meme.vineboom", "greenhouse_tool:meme.explosion", "greenhouse_tool:meme.oh",
			"greenhouse_tool:meme.airhorn2", "greenhouse_tool:meme.headshot", "greenhouse_tool:meme.damnson", "greenhouse_tool:meme.explosion2",
			"greenhouse_tool:meme.illuminati", "greenhouse_tool:meme.momcamera", "greenhouse_tool:meme.triple", "greenhouse_tool:meme.punch",
			"greenhouse_tool:meme.sike", "greenhouse_tool:meme.legitness", "greenhouse_tool:meme.watchasay", "greenhouse_tool:meme.wombo",
			"greenhouse_tool:meme.wow"};
	/** The ones the enabled resource pack actually has (checked when a montage starts). */
	private static List<String> packSounds = List.of();
	private static final Random RND = new Random();

	/** Gemstone blocks (stained glass and panes) → the block shown being mined. */
	private static final Map<Block, Item> GEMS = Map.ofEntries(
			Map.entry(Blocks.STAINED_GLASS.red(), Items.STAINED_GLASS.red()), Map.entry(Blocks.STAINED_GLASS_PANE.red(), Items.STAINED_GLASS.red()) /* Ruby */,
			Map.entry(Blocks.STAINED_GLASS.orange(), Items.STAINED_GLASS.orange()), Map.entry(Blocks.STAINED_GLASS_PANE.orange(), Items.STAINED_GLASS.orange()) /* Amber */,
			Map.entry(Blocks.STAINED_GLASS.lightBlue(), Items.STAINED_GLASS.lightBlue()), Map.entry(Blocks.STAINED_GLASS_PANE.lightBlue(), Items.STAINED_GLASS.lightBlue()) /* Sapphire */,
			Map.entry(Blocks.STAINED_GLASS.lime(), Items.STAINED_GLASS.lime()), Map.entry(Blocks.STAINED_GLASS_PANE.lime(), Items.STAINED_GLASS.lime()) /* Jade */,
			Map.entry(Blocks.STAINED_GLASS.purple(), Items.STAINED_GLASS.purple()), Map.entry(Blocks.STAINED_GLASS_PANE.purple(), Items.STAINED_GLASS.purple()) /* Amethyst */,
			Map.entry(Blocks.STAINED_GLASS.yellow(), Items.STAINED_GLASS.yellow()), Map.entry(Blocks.STAINED_GLASS_PANE.yellow(), Items.STAINED_GLASS.yellow()) /* Topaz */,
			Map.entry(Blocks.STAINED_GLASS.magenta(), Items.STAINED_GLASS.magenta()), Map.entry(Blocks.STAINED_GLASS_PANE.magenta(), Items.STAINED_GLASS.magenta()) /* Jasper */,
			Map.entry(Blocks.STAINED_GLASS.white(), Items.STAINED_GLASS.white()), Map.entry(Blocks.STAINED_GLASS_PANE.white(), Items.STAINED_GLASS.white()) /* Opal */,
			Map.entry(Blocks.STAINED_GLASS.blue(), Items.STAINED_GLASS.blue()), Map.entry(Blocks.STAINED_GLASS_PANE.blue(), Items.STAINED_GLASS.blue()) /* Aquamarine */,
			Map.entry(Blocks.STAINED_GLASS.brown(), Items.STAINED_GLASS.brown()), Map.entry(Blocks.STAINED_GLASS_PANE.brown(), Items.STAINED_GLASS.brown()) /* Citrine */,
			Map.entry(Blocks.STAINED_GLASS.green(), Items.STAINED_GLASS.green()), Map.entry(Blocks.STAINED_GLASS_PANE.green(), Items.STAINED_GLASS.green()) /* Peridot */,
			Map.entry(Blocks.STAINED_GLASS.black(), Items.STAINED_GLASS.black()), Map.entry(Blocks.STAINED_GLASS_PANE.black(), Items.STAINED_GLASS.black()) /* Onyx */);

	// ---- Pixel art (drawn by this mod) --------------------------------------------------------------------------

	private static final Map<Character, Integer> PAL = Map.ofEntries(
			Map.entry('k', 0xFF211814), Map.entry('o', 0xFFF09634), Map.entry('d', 0xFFC4621C), Map.entry('w', 0xFFFCECD6),
			Map.entry('p', 0xFFF096A0), Map.entry('e', 0xFF1E1A18), Map.entry('h', 0xFFFFFFFF), Map.entry('b', 0xFF784E28),
			Map.entry('g', 0xFFAAAAB2), Map.entry('G', 0xFF6E6E78), Map.entry('y', 0xFFFFD23C), Map.entry('Y', 0xFFB88A10),
			Map.entry('r', 0xFFE02828), Map.entry('R', 0xFF8A1010), Map.entry('s', 0xFFD8D8E0), Map.entry('n', 0xFF3A2A5A),
			Map.entry('q', 0xFFBEF6FF), Map.entry('m', 0xFFFFC6EE), Map.entry('l', 0xFFD6C8FF), Map.entry('v', 0xFF9678DC),
			Map.entry('c', 0xFF78D2F0));

	private static final String[] CAT = {
			"...k..........k...",
			"..kok........kok..",
			"..kpok......kopk..",
			"..kpoodkkkkdoopk..",
			".koooodoooodooook.",
			".kooooooooooooook.",
			".kooheooooooheook.",
			".kooeeooooooeeook.",
			".kooooowwwwoooook.",
			".kdoooowppwoooodk.",
			"..koooowwwwoooook.",
			"...kkooooooookk...",
			"..kdooowwwwooodk..",
			".kdoooowwwwoooodk.",
			".kooooowwwwoooook.",
			".kdooooowwooooodk.",
			"..kwwkoooooookwwk.",
			"..kkkk.kkkkk.kkkk."};
	private static final String[] PICK = {
			".GGGGGG..",
			"Gggggggg.",
			"G...bb.gG",
			"...b....G",
			"..b......",
			".b.......",
			"b........"};
	private static final String[] EYE = {
			"......Y......",
			".....YyY.....",
			"....YyyyY....",
			"...YyyyyyY...",
			"..YysssssyY..",
			"..YsnnhnnsY..",
			".YyysssssyyY.",
			".YyyyyyyyyyY.",
			"YyyyyyyyyyyyY",
			"YYYYYYYYYYYYY"};
	private static final String[] HORN = {
			"..........ss",
			"........ssss",
			"rrrr..sssss.",
			"rrrrRssssss.",
			"rrrrRssssss.",
			"rrrr..sssss.",
			"........ssss",
			"..........ss"};

	/** The Glossy Gemstone, drawn here (the game's own icon needs a texture that isn't always there). */
	private static final String[] GLOSSY = {
			"....kkkkkkk....",
			"...khhqqqmmk...",
			"..khhhqqmmmlk..",
			".khhhqqqmmmllk.",
			"kkkkkkkkkkkkkkk",
			"kqhhqqqmmmllvvk",
			".kqhqqqmmmllvk.",
			"..kqqqqmmmlvk..",
			"...kcqqmmlvk...",
			"....kcqmlvk....",
			".....kcmvk.....",
			"......kck......",
			".......k......."};

	private static final String[] WORDS = {"OH MY GOD", "OH BABY A TRIPLE", "WOW", "MLG", "GET REKT", "OOOOH", "360 NOSCOPE", "WOMBO COMBO",
			"GLOSSY!!!", "MOM GET THE CAMERA", "REKT", "DAMN SON", "ILLUMINATI CONFIRMED", "SKRRRT", "HEADSHOT", "LEGIT", "SIKE", "#GLOSSY"};

	// ---- State ------------------------------------------------------------------------------------------------

	private static long catStart, catUntil;
	private static ItemStack gem = ItemStack.EMPTY;
	private static long glossyStart, glossyUntil, nextDing;
	private static boolean hornAgain, usePackSounds;
	private static volatile FrameClip endingClip;
	private static long endingStart, lastClipSound;
	private static final List<Bit> bits = new ArrayList<>();
	private static long lastFrame;
	/** Your own animations from config/greenhouse-tool/meme/: cat.png (+ .json) and chaos/*.png (+ .json). */
	private static volatile FrameClip customCat;
	private static volatile List<FrameClip> chaosClips = List.of();
	/** Full-screen overlays from meme/overlay/: loop ones run the whole time, the others take turns. */
	private static volatile List<FrameClip> overlayLoops = List.of(), overlaySequence = List.of();
	private static int overlayIndex = -1;
	private static long overlayStart;

	/** Gemstones you were just mining: position → (which gem, when you last looked at it). */
	private record Watched(Item item, long at) {
	}

	private static final Map<BlockPos, Watched> watched = new java.util.HashMap<>();
	private static long lastAttack;
	private static int glossyInInventory = -1, dyesInInventory = -1;
	private static final int[] rareInInventory = {-1, -1, -1};
	/** What dropped: the banner text and, for dyes, the item itself (empty = the Glossy pixel art). */
	private static String dropBanner = "+1 GLOSSY GEMSTONE";
	private static ItemStack dropIcon = ItemStack.EMPTY;
	private static int tick;

	private GemstoneMeme() {
	}

	/** One flying thing at the screen edge. */
	private static final class Bit {
		int type; // 0 hitmarker, 1 sparkle, 2 chip, 3 soda, 4 money, 5 eye, 6 horn, 7 word
		float x, y, vx, vy, rot, vr, scale;
		long born, life;
		String word;
		int color;
		FrameClip clip;
	}

	private static float speed() {
		return (float) Math.max(0.5, Math.min(4, ModConfig.get().memeSpeed));
	}

	/** 1..3, see ModConfig.memeChaos. */
	private static int chaos() {
		return Math.max(1, Math.min(3, ModConfig.get().memeChaos));
	}

	private static float endingSpeed() {
		return (float) Math.max(0.5, Math.min(4, ModConfig.get().memeEndingSpeed));
	}

	/** What's on screen: for the settings preview and the in-game test. */
	public enum Phase { NONE, CHAOS, ENDING }

	public static Phase phase() {
		long now = System.currentTimeMillis();
		if (now < glossyUntil) return Phase.CHAOS;
		if (endingVisible(now)) return Phase.ENDING;
		return Phase.NONE;
	}

	private static boolean endingVisible(long now) {
		return endingClip != null && ModConfig.get().memeEnding && glossyUntil > 0 && now >= glossyUntil
				&& now - glossyUntil < endingClip.durationMs() / endingSpeed();
	}

	// ---- Your own files ---------------------------------------------------------------------------------------

	public static java.nio.file.Path folder() {
		return at.tpollheimer.greenhousetool.GreenhouseTool.configDir().resolve("meme");
	}

	private static volatile boolean loadStarted;

	/** Loads your meme files in the background the first time memes are on (not at all while they're off). */
	public static void loadInBackground() {
		if (loadStarted || !ModConfig.get().memeGemstones) return;
		loadStarted = true;
		java.util.concurrent.CompletableFuture.runAsync(() -> at.tpollheimer.greenhousetool.GreenhouseTool.LOGGER.info("Meme files: {}", loadFiles()));
	}

	/** (Re)loads cat.png and chaos/*.png from the meme folder; returns a short summary. */
	public static String loadFiles() {
		loadStarted = true;
		java.nio.file.Path dir = folder();
		try {
			java.nio.file.Files.createDirectories(dir.resolve("chaos"));
		} catch (java.io.IOException ignored) {
			// read-only folder: nothing to load anyway
		}
		try {
			customCat = FrameClip.load(dir, "cat");
		} catch (java.io.IOException | RuntimeException e) {
			customCat = null;
			at.tpollheimer.greenhousetool.GreenhouseTool.LOGGER.warn("Couldn't load the meme cat: {}", e.toString());
		}
		chaosClips = FrameClip.loadAll(dir.resolve("chaos"));
		try {
			java.nio.file.Files.createDirectories(dir.resolve("overlay"));
		} catch (java.io.IOException ignored) {
			// nothing to load then
		}
		List<FrameClip> overlays = FrameClip.loadAll(dir.resolve("overlay"));
		overlayLoops = overlays.stream().filter(c -> c.loop).toList();
		overlaySequence = overlays.stream().filter(c -> !c.loop).toList();
		try {
			endingClip = FrameClip.load(dir, "ending");
		} catch (java.io.IOException | RuntimeException e) {
			endingClip = null;
		}
		return (customCat != null ? "your cat (" + customCat.frames + " frames)" : "the built-in cat") + ", " + chaosClips.size() + " chaos clip(s)"
				+ ", " + (overlayLoops.size() + overlaySequence.size()) + " overlay(s)" + (endingClip != null ? ", an ending clip" : "");
	}

	// ---- Triggers -------------------------------------------------------------------------------------------

	/** A gemstone was broken: show (or swap in) the cat mining it, timer back to 3 s. */
	public static void onGemBroken(Item gemItem) {
		long now = System.currentTimeMillis();
		if (now >= catUntil) catStart = now;
		catUntil = now + (long) (CAT_MS / speed());
		gem = new ItemStack(gemItem);
	}

	/** A Glossy Gemstone dropped (if Glossy drops are turned on). */
	public static void onGlossy() {
		if (!ModConfig.get().memeGlossy) return;
		glossyTest();
	}

	/** The Glossy montage regardless of the setting ({@code /ght meme glossy}). */
	public static void glossyTest() {
		onDrop("+1 GLOSSY GEMSTONE", ItemStack.EMPTY);
	}

	/** A dye dropped; {@code stack} is the item if it's known (from the inventory), else empty. */
	public static void onDye(String name, ItemStack stack) {
		if (!ModConfig.get().memeDyes) return;
		onDrop("+1 " + name.toUpperCase(java.util.Locale.ROOT), stack.isEmpty() ? new ItemStack(net.minecraft.world.item.Items.DYE.magenta()) : stack.copyWithCount(1));
	}

	public static boolean enabled(DropText.Rare r) {
		ModConfig cfg = ModConfig.get();
		return switch (r) {
			case PHOENIX -> cfg.memePhoenix;
			case ENDER_DRAGON -> cfg.memeEnderDragon;
			case DAEDALUS_STICK -> cfg.memeDaedalus;
		};
	}

	/** A Phoenix, Ender Dragon or Daedalus Stick dropped; {@code stack} is the item if known, else empty. */
	public static void onRare(DropText.Rare r, ItemStack stack) {
		if (!enabled(r)) return;
		ItemStack icon = !stack.isEmpty() ? stack.copyWithCount(1) : new ItemStack(switch (r) {
			case PHOENIX -> net.minecraft.world.item.Items.BLAZE_POWDER;
			case ENDER_DRAGON -> net.minecraft.world.item.Items.DRAGON_HEAD;
			case DAEDALUS_STICK -> net.minecraft.world.item.Items.STICK;
		});
		onDrop("+1 " + r.name.toUpperCase(java.util.Locale.ROOT), icon);
	}

	/** True while the montage (or its ending) is on screen and should have the screen to itself. */
	public static boolean hidesHud() {
		ModConfig cfg = ModConfig.get();
		return cfg.memeHideHud && cfg.memeGemstones && glossyUntil > 0 && phase() != Phase.NONE;
	}

	private static void onDrop(String banner, ItemStack icon) {
		long now = System.currentTimeMillis();
		if (now < glossyUntil - GLOSSY_MS / speed() + 1500) {
			// The same drop again (chat, then the item landing): just use the real item if we have it now
			if (!icon.isEmpty() && banner.equals(dropBanner)) dropIcon = icon;
			return; // one drop, one montage (several messages may mention it)
		}
		dropBanner = banner;
		dropIcon = icon;
		glossyStart = now;
		glossyUntil = now + (long) (GLOSSY_MS / speed());
		endingStart = 0;
		overlayIndex = -1;
		if (ModConfig.get().memeSound) {
			for (FrameClip c : overlayLoops) if (c.sound != null) Platform.playSound(c.sound, Math.min(2, speed()), 1.0f);
		}
		bits.clear();
		hornAgain = true;
		nextDing = now + 250;
		List<String> found = new ArrayList<>();
		for (String id : PACK_SOUNDS) if (Platform.hasSound(id)) found.add(id);
		packSounds = found;
		usePackSounds = !found.isEmpty();
		if (ModConfig.get().memeSound) {
			float pitch = Math.min(2, speed());
			if (usePackSounds) {
				// Everything at once to start: airhorn, explosion and a few more on top
				Platform.playSound(found.get(0), pitch, 1.0f);
				for (int i = 0; i < chaos() + 1; i++) Platform.playSound(found.get(RND.nextInt(found.size())), pitch, 1.0f);
			} else {
				Platform.playSound("minecraft:item.goat_horn.sound.0", pitch, 1.0f);
				Platform.playSound("minecraft:entity.firework_rocket.blast", pitch, 1.0f);
				Platform.playSound("minecraft:entity.player.levelup", pitch, 0.8f);
			}
		}
	}

	/** Chat, action bar or sack summaries mentioning a Glossy Gemstone (not this mod's own messages). */
	public static void onText(String text) {
		if (!ModConfig.get().memeGemstones || text == null) return;
		int at = text.indexOf("Glossy Gemstone");
		if (at < 0 || text.contains("[Greenhouse Tool]")) return;
		// Someone typing about it in chat ("[MVP+] Name: glossy gemstone when?") isn't a drop
		String before = text.substring(0, at);
		if (before.contains(": ") && !before.contains("[Sacks]") && !before.contains("DROP")) return;
		onGlossy();
	}

	/** Chat about a dye drop of yours. */
	public static void onDyeText(String text) {
		if (!ModConfig.get().memeGemstones || !ModConfig.get().memeDyes) return;
		Minecraft mc = Minecraft.getInstance();
		String dye = DropText.dyeDrop(net.minecraft.ChatFormatting.stripFormatting(text), mc.player == null ? null : mc.player.getName().getString());
		if (dye != null) onDye(dye, ItemStack.EMPTY);
	}

	/** Chat about a Phoenix, Ender Dragon or Daedalus Stick drop of yours. */
	public static void onRareText(String text) {
		if (!ModConfig.get().memeGemstones) return;
		Minecraft mc = Minecraft.getInstance();
		DropText.Rare r = DropText.rareDrop(net.minecraft.ChatFormatting.stripFormatting(text), mc.player == null ? null : mc.player.getName().getString());
		if (r != null) onRare(r, ItemStack.EMPTY);
	}

	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		loadInBackground();
		if (!ModConfig.get().memeGemstones || mc.player == null || mc.level == null || !SkyblockerBridge.isOnSkyblock()) {
			watched.clear();
			glossyInInventory = dyesInInventory = -1;
			java.util.Arrays.fill(rareInInventory, -1);
			return;
		}
		long now = System.currentTimeMillis();
		if (mc.options.keyAttack.isDown()) lastAttack = now;

		// First: did any gemstone you were just mining break? (Checked before following the crosshair to the next one:
		// in a vein it jumps to the block behind the moment one breaks.)
		var it = watched.entrySet().iterator();
		while (it.hasNext()) {
			var e = it.next();
			if (GEMS.get(mc.level.getBlockState(e.getKey()).getBlock()) == null) {
				onGemBroken(e.getValue().item());
				it.remove();
			} else if (now - e.getValue().at() > 1500) {
				it.remove();
			}
		}
		// Then remember the gemstone you're mining now
		HitResult hit = mc.hitResult;
		if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK && now - lastAttack < 400) {
			Item item = GEMS.get(mc.level.getBlockState(bhr.getBlockPos()).getBlock());
			if (item != null && watched.size() < 32) watched.put(bhr.getBlockPos().immutable(), new Watched(item, now));
		}

		// A Glossy Gemstone or a dye landing in the inventory. Not while a menu is open (taking one out of a chest
		// isn't a drop): the count starts fresh once it's closed.
		if (++tick % 10 == 0) {
			if (Platform.screen() != null) {
				glossyInInventory = dyesInInventory = -1;
				java.util.Arrays.fill(rareInInventory, -1);
				return;
			}
			int glossy = 0, dyes = 0;
			int[] rare = new int[rareInInventory.length];
			ItemStack[] rareStack = new ItemStack[rareInInventory.length];
			ItemStack newestDye = ItemStack.EMPTY;
			boolean lookForDyes = ModConfig.get().memeDyes;
			var inv = mc.player.getInventory();
			for (int i = 0; i < 36 && i < inv.getContainerSize(); i++) {
				ItemStack s = inv.getItem(i);
				if (s.isEmpty()) continue;
				String name = net.minecraft.ChatFormatting.stripFormatting(s.getHoverName().getString());
				if (name.contains("Glossy Gemstone")) {
					glossy += s.getCount();
					continue;
				}
				String id = SkyblockerBridge.itemId(s);
				if (lookForDyes && DropText.isDye(id, name)) {
					dyes += s.getCount();
					newestDye = s;
					continue;
				}
				DropText.Rare r = DropText.rareItem(id, name);
				if (r != null) {
					rare[r.ordinal()] += s.getCount();
					rareStack[r.ordinal()] = s;
				}
			}
			for (DropText.Rare r : DropText.Rare.values()) {
				int i = r.ordinal();
				if (rareInInventory[i] >= 0 && rare[i] > rareInInventory[i]) onRare(r, rareStack[i]);
				rareInInventory[i] = rare[i];
			}
			if (glossyInInventory >= 0 && glossy > glossyInInventory) onGlossy();
			if (dyesInInventory >= 0 && dyes > dyesInInventory) onDye(net.minecraft.ChatFormatting.stripFormatting(newestDye.getHoverName().getString()), newestDye);
			glossyInInventory = glossy;
			dyesInInventory = dyes;
		}
	}

	// ---- Drawing --------------------------------------------------------------------------------------------

	public static void render(Gfx g) {
		if (!ModConfig.get().memeGemstones) return;
		long now = System.currentTimeMillis();
		float dt = lastFrame == 0 ? 0.016f : Math.min(0.1f, (now - lastFrame) / 1000f);
		lastFrame = now;
		int w = Platform.guiWidth(), h = Platform.guiHeight();
		if (now < glossyUntil) drawGlossy(g, now, dt, w, h);
		else if (endingVisible(now)) drawEnding(g, now, w, h);
		if (now < catUntil && !gem.isEmpty()) drawCat(g, now, w, h);
	}

	private static void drawCat(Gfx g, long now, int w, int h) {
		float t = (now - catStart) / 1000f * speed();
		long left = catUntil - now;
		float px = 3; // one sprite pixel = 3 GUI pixels
		float groupW = 34 * px, groupH = 19 * px;
		float x = w - groupW - 8, y = 8;
		g.push();
		g.translate(x + groupW / 2, y + groupH / 2);
		long zoom = (long) (ZOOM_MS / speed());
		if (ModConfig.get().memeCatZoom && left < zoom) {
			// The ending: straight into the camera
			float k = 1 - left / (float) zoom;
			g.translate((w / 2f - (x + groupW / 2)) * k, (h / 2f - (y + groupH / 2)) * k);
			g.scale(1 + k * k * 9);
		}
		g.scale(px);
		g.translate(-17, -9.5f);

		if (customCat != null) {
			drawCustomCat(g, t);
			g.pop();
			return;
		}
		// Swing: head of the pickaxe comes down on the gemstone about four times a second
		float swing = (float) Math.abs(Math.sin(t * Math.PI * 4));
		boolean impact = swing > 0.92f;
		// The gemstone, shaking when hit
		g.push();
		float shake = impact ? (RND.nextFloat() - 0.5f) * 1.2f : 0;
		g.translate(21 + shake, 5 + shake);
		g.item(gem, 0, 0, 12);
		g.pop();
		if (impact) {
			sparkle(g, 22 + RND.nextInt(10), 4 + RND.nextInt(10), 0xFFFFFFFF);
		}

		// The cat, dancing
		g.push();
		float wobble = (float) Math.sin(t * Math.PI * 6) * 9;
		float bob = (float) Math.abs(Math.sin(t * Math.PI * 6)) * -1.5f;
		g.translate(9, 9 + bob);
		g.rotateDegrees(wobble);
		g.translate(-9, -9);
		bitmap(g, CAT, 0, 0);
		// The pickaxe in its right paw
		g.push();
		g.translate(15, 13);
		g.rotateDegrees(-35 + swing * 85);
		g.translate(0, -7);
		bitmap(g, PICK, 0, 0);
		g.pop();
		g.pop();
		g.pop();
	}

	/** Your full-screen overlays: the loop ones the whole time, the others one after another (with their sound). */
	private static void drawOverlays(Gfx g, long now, int w, int h) {
		float s = speed();
		for (FrameClip c : overlayLoops) fullscreen(g, c, (long) ((now - glossyStart) * s), w, h);
		if (overlaySequence.isEmpty()) return;
		FrameClip current = overlayIndex < 0 ? null : overlaySequence.get(overlayIndex % overlaySequence.size());
		if (current == null || (now - overlayStart) * s >= current.durationMs()) {
			overlayIndex++;
			overlayStart = now;
			current = overlaySequence.get(overlayIndex % overlaySequence.size());
			if (ModConfig.get().memeSound && current.sound != null) Platform.playSound(current.sound, Math.min(2, s), 1.0f);
			if (chaos() == 3 && ModConfig.get().memeSound && overlaySequence.size() > 1) {
				FrameClip other = overlaySequence.get((overlayIndex + 1) % overlaySequence.size());
				if (other.sound != null) Platform.playSound(other.sound, Math.min(2, s), 1.0f);
			}
		}
		// More chaos, more overlays at once: 1 = one at a time, 2 = two, 3 = all of them (each at its own point)
		int n = overlaySequence.size();
		int show = chaos() == 1 ? 1 : chaos() == 2 ? Math.min(2, n) : n;
		for (int k = show - 1; k >= 0; k--) {
			FrameClip c = overlaySequence.get((overlayIndex + k) % n);
			fullscreen(g, c, (long) ((now - overlayStart) * s) + k * 700L, w, h);
		}
	}

	private static void fullscreen(Gfx g, FrameClip c, long elapsed, int w, int h) {
		g.push();
		g.scaleXY(w / (float) c.width, h / (float) c.height);
		c.draw(g, c.frameAt(elapsed), 0, 0);
		g.pop();
	}

	/** After the chaos: your ending clip, big in the middle, with its sound. */
	private static void drawEnding(Gfx g, long now, int w, int h) {
		if (endingStart == 0) {
			endingStart = glossyUntil;
			if (ModConfig.get().memeSound && endingClip.sound != null) Platform.playSound(endingClip.sound, Math.min(2, endingSpeed()), 1);
		}
		FrameClip c = endingClip;
		if (c.fullscreen) {
			fullscreen(g, c, (long) ((now - endingStart) * endingSpeed()), w, h);
			return;
		}
		float k = h * 0.6f / c.height;
		g.push();
		g.translate(w / 2f - c.width * k / 2, h / 2f - c.height * k / 2);
		g.scale(k);
		c.draw(g, c.frameAt((long) ((now - endingStart) * endingSpeed())), 0, 0);
		g.pop();
	}

	/** Your cat clip, about as tall as the built-in group, with the gemstone at its feet. */
	private static void drawCustomCat(Gfx g, float t) {
		FrameClip c = customCat;
		int frame = c.frameAt((long) (t * 1000));
		float unit = 30f / c.height; // a bit taller than the built-in cat (in sprite pixels)
		g.push();
		g.translate(17 - c.width * unit / 2, -5);
		g.scale(unit);
		c.draw(g, frame, 0, 0);
		g.pop();
		boolean impact = Math.abs(Math.sin(t * Math.PI * 4)) > 0.92;
		float shake = impact ? (RND.nextFloat() - 0.5f) * 1.2f : 0;
		g.push();
		g.translate(24 + shake, 9 + shake);
		g.item(gem, 0, 0, 10);
		g.pop();
		if (impact) sparkle(g, 26 + RND.nextInt(8), 10 + RND.nextInt(8), 0xFFFFFFFF);
	}

	private static void drawGlossy(Gfx g, long now, float dt, int w, int h) {
		float t = (now - glossyStart) / 1000f * speed();
		float fade = Math.min(1, Math.min(t / 0.25f, (glossyUntil - now) / 400f));
		int amp = 10 + 6 * (chaos() - 1);
		int shakeX = (int) ((RND.nextFloat() - 0.5f) * amp * fade), shakeY = (int) ((RND.nextFloat() - 0.5f) * amp * fade);

		// Colour / "thermal" flicker
		int[] flicker = {0xFF00FF, 0xFFFF00, 0x00FFFF, 0xFF3300, 0x33FF00};
		if (RND.nextInt(3) > 0) g.fill(0, 0, w, h, (int) ((0x30 + 0x10 * chaos()) * fade) << 24 | flicker[(int) (t * 14) % flicker.length]);
		// Flashbang
		if (chaos() >= 2 && RND.nextInt(chaos() == 3 ? 14 : 28) == 0) g.fill(0, 0, w, h, (int) (0x90 * fade) << 24 | 0xFFFFFF);

		g.push();
		g.translate(shakeX, shakeY);
		float cx = w / 2f, cy = h / 2f;

		// Rotating focus rays
		g.push();
		g.translate(cx, cy);
		g.rotateDegrees(t * 120);
		int len = (int) Math.hypot(w, h);
		for (int i = 0; i < 16; i++) {
			g.push();
			g.rotateDegrees(i * 22.5f);
			g.fill(0, -6, len, 6, (int) ((i % 2 == 0 ? 0x30 : 0x18) * fade) << 24 | 0xFFF2B0);
			g.pop();
		}
		g.pop();

		if (chaos() >= 2) {
			// The eye, huge, slowly turning behind everything
			g.push();
			g.translate(cx, cy);
			g.rotateDegrees(-t * 40);
			g.scale(Math.min(w, h) * 0.07f * (1 + 0.15f * (float) Math.sin(t * 3)));
			bitmap(g, EYE, -6, -5);
			g.pop();
		}

		// The Glossy, huge and spinning (a spin around its vertical axis: squeeze the width)
		float size = Math.min(w, h) * 0.42f * (1 + 0.08f * (float) Math.sin(t * 12));
		g.push();
		g.translate(cx, cy);
		g.rotateDegrees((float) Math.sin(t * 5) * 12);
		float spin = (float) Math.cos(t * 7);
		g.scale(size / 15f);
		g.push();
		g.scaleXY(Math.abs(spin) < 0.08f ? 0.08f : Math.abs(spin), 1);
		if (dropIcon.isEmpty()) bitmap(g, GLOSSY, -7, -6);
		else g.item(dropIcon, -7, -7, 14);
		g.pop();
		// glints
		if ((now / 120) % 3 == 0) sparkle(g, -4, -5, 0xFFFFFFFF);
		if ((now / 150) % 4 == 1) sparkle(g, 5, -1, 0xFFFFFFFF);
		g.pop();

		drawOverlays(g, now, w, h);

		if (chaos() >= 2) {
			// Flashing rainbow frame
			int band = 4 + (int) (Math.abs(Math.sin(t * 9)) * 6);
			int c = 0xFF000000 | rainbow(t * 4);
			g.fill(0, 0, w, band, c);
			g.fill(0, h - band, w, h, c);
			g.fill(0, 0, band, h, c);
			g.fill(w - band, 0, w, h, c);
		}

		// "+1 GLOSSY GEMSTONE"
		String banner = dropBanner;
		g.push();
		g.translate(cx, h * 0.80f);
		g.scale(2.5f + 0.3f * (float) Math.sin(t * 18));
		g.rotateDegrees((float) Math.sin(t * 9) * 6);
		g.text(banner, -g.width(banner) / 2, -4, 0xFF000000 | rainbow(t * 3), true);
		g.pop();

		// Chaos at the edges
		updateBits(now, dt * speed(), w, h, fade);
		for (Bit b : bits) drawBit(g, b, now);
		g.pop();

		if (ModConfig.get().memeSound) {
			float pitch = Math.min(2, speed());
			if (usePackSounds) {
				// Your sounds, one after another in random order, the airhorn most often
				// Sounds on top of each other: a new one every fraction of a second, they don't wait for the last
				if (now >= nextDing) {
					String id = RND.nextInt(4) == 0 ? packSounds.get(0) : packSounds.get(RND.nextInt(packSounds.size()));
					Platform.playSound(id, pitch, 1.0f);
					if (chaos() == 3 && RND.nextInt(3) == 0) Platform.playSound(packSounds.get(RND.nextInt(packSounds.size())), pitch, 1.0f);
					int[] gap = {450, 260, 120};
					nextDing = now + (long) ((gap[chaos() - 1] + RND.nextInt(gap[chaos() - 1])) / speed());
				}
			} else {
				if (now >= nextDing) {
					Platform.playSound("minecraft:entity.arrow.hit_player", 0.8f + RND.nextFloat() * 0.6f, 0.7f);
					nextDing = now + (long) ((180 + RND.nextInt(260)) / speed());
				}
				if (hornAgain && t > 3) {
					hornAgain = false;
					Platform.playSound("minecraft:item.goat_horn.sound.2", 1.1f, 1.0f);
				}
			}
		}
	}

	private static void updateBits(long now, float dt, int w, int h, float fade) {
		bits.removeIf(b -> now - b.born > b.life);
		int[] counts = {34, 60, 90};
		int want = (int) (counts[chaos() - 1] * fade);
		while (bits.size() < want) bits.add(spawn(now, w, h));
		for (Bit b : bits) {
			b.x += b.vx * dt;
			b.y += b.vy * dt;
			b.rot += b.vr * dt;
		}
	}

	/** Something at a random spot in the outer band of the screen, never over the middle. */
	private static Bit spawn(long now, int w, int h) {
		Bit b = new Bit();
		int band = RND.nextInt(chaos() == 3 ? 5 : 4);
		float bx = w * (0.2f + 0.05f * chaos()), by = h * (0.18f + 0.05f * chaos());
		switch (band) {
			case 0 -> { b.x = RND.nextFloat() * bx; b.y = RND.nextFloat() * h; }
			case 1 -> { b.x = w - RND.nextFloat() * bx; b.y = RND.nextFloat() * h; }
			case 2 -> { b.x = RND.nextFloat() * w; b.y = RND.nextFloat() * by; }
			case 3 -> { b.x = RND.nextFloat() * w; b.y = h - RND.nextFloat() * by; }
			default -> { b.x = RND.nextFloat() * w; b.y = RND.nextFloat() * h; } // MAXIMUM: anywhere
		}
		long clipsShown = bits.stream().filter(x -> x.type == 8).count();
		b.type = !chaosClips.isEmpty() && clipsShown < 3 && RND.nextInt(10) < 4 ? 8 : RND.nextInt(8);
		if (b.type == 8) b.clip = chaosClips.get(RND.nextInt(chaosClips.size()));
		b.vx = (RND.nextFloat() - 0.5f) * 120;
		b.vy = (RND.nextFloat() - 0.5f) * 120 + (b.type == 4 ? 60 : 0);
		b.rot = RND.nextFloat() * 360;
		b.vr = (RND.nextFloat() - 0.5f) * 540;
		b.scale = 1.5f + RND.nextFloat() * (1.5f + chaos());
		b.born = now;
		b.life = (long) ((b.type == 8 ? Math.max(1200, b.clip.durationMs()) : 500 + RND.nextInt(1100)) / speed());
		if (b.type == 8) {
			if (ModConfig.get().memeSound && b.clip.sound != null && now - lastClipSound > 600) {
				lastClipSound = now;
				Platform.playSound(b.clip.sound, Math.min(2, speed()), 1);
			}
			b.vr *= 0.15f;
			b.scale = (h * (0.11f + RND.nextFloat() * 0.06f)) / b.clip.height;
		}
		b.word = WORDS[RND.nextInt(WORDS.length)];
		b.color = rainbow(RND.nextFloat() * 6);
		return b;
	}

	private static void drawBit(Gfx g, Bit b, long now) {
		g.push();
		g.translate(b.x, b.y);
		if (b.type != 7) g.rotateDegrees(b.rot);
		g.scale(b.scale);
		switch (b.type) {
			case 0 -> hitmarker(g);
			case 1 -> sparkle(g, 0, 0, (now / 80 + b.born) % 2 == 0 ? 0xFFFFFFFF : 0xFFFFE35A);
			case 2 -> chip(g);
			case 3 -> soda(g);
			case 4 -> money(g);
			case 5 -> bitmap(g, EYE, -6, -5);
			case 6 -> bitmap(g, HORN, -6, -4);
			case 8 -> b.clip.draw(g, b.clip.frameAt((long) ((now - b.born) * speed())), -b.clip.width / 2, -b.clip.height / 2);
			default -> {
				g.rotateDegrees((float) Math.sin((now - b.born) / 60.0) * 10);
				g.text(b.word, -g.width(b.word) / 2, -4, 0xFF000000 | b.color, true);
			}
		}
		g.pop();
	}

	// ---- Small shapes ---------------------------------------------------------------------------------------

	private static void bitmap(Gfx g, String[] rows, int ox, int oy) {
		for (int y = 0; y < rows.length; y++) {
			String r = rows[y];
			for (int x = 0; x < r.length(); x++) {
				Integer c = PAL.get(r.charAt(x));
				if (c != null) g.fill(ox + x, oy + y, ox + x + 1, oy + y + 1, c);
			}
		}
	}

	private static void hitmarker(Gfx g) {
		for (int i = 2; i <= 5; i++) {
			g.fill(i, i, i + 1, i + 1, 0xFFFFFFFF);
			g.fill(-i - 1, i, -i, i + 1, 0xFFFFFFFF);
			g.fill(i, -i - 1, i + 1, -i, 0xFFFFFFFF);
			g.fill(-i - 1, -i - 1, -i, -i, 0xFFFFFFFF);
		}
	}

	private static void sparkle(Gfx g, int x, int y, int c) {
		g.fill(x - 3, y, x + 4, y + 1, c);
		g.fill(x, y - 3, x + 1, y + 4, c);
		g.fill(x - 1, y - 1, x + 2, y + 2, c);
	}

	/** A nacho chip: orange triangle with seasoning dots. No brand. */
	private static void chip(Gfx g) {
		for (int row = 0; row < 8; row++) g.fill(-row / 2 - 1, row - 4, row / 2 + 1, row - 3, 0xFFF0A030);
		g.fill(-1, 0, 0, 1, 0xFFC0501A);
		g.fill(1, 2, 2, 3, 0xFFC0501A);
		g.fill(-2, 2, -1, 3, 0xFFC0501A);
	}

	/** A green soda can. No brand. */
	private static void soda(Gfx g) {
		g.fill(-3, -6, 3, 6, 0xFF1FB34A);
		g.fill(-3, -6, 3, -5, 0xFFC8C8C8);
		g.fill(-3, 5, 3, 6, 0xFFC8C8C8);
		g.fill(-3, -2, 3, 1, 0xFFE8FFE0);
		g.fill(-2, -1, 2, 0, 0xFFD0202A);
	}

	private static void money(Gfx g) {
		g.fill(-8, -4, 8, 4, 0xFF2F7D32);
		g.fill(-7, -3, 7, 3, 0xFF6FBF5F);
		g.text("$", -g.width("$") / 2, -4, 0xFF1B4D1E, false);
	}

	private static int rainbow(float t) {
		float hue = t % 1f;
		int i = (int) (hue * 6) % 6;
		float f = hue * 6 - (int) (hue * 6);
		int up = (int) (f * 255), down = 255 - up;
		return switch (i) {
			case 0 -> 0xFF0000 | up << 8;
			case 1 -> down << 16 | 0xFF00;
			case 2 -> 0xFF00 | up;
			case 3 -> down << 8 | 0xFF;
			case 4 -> up << 16 | 0xFF;
			default -> 0xFF0000 | down;
		};
	}
}
