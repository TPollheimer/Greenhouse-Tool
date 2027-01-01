package at.tpollheimer.greenhousetool.config;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import at.tpollheimer.greenhousetool.GreenhouseTool;

/** Settings saved in config/greenhouse-tool/config.json. */
public final class ModConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static ModConfig instance = new ModConfig();

	// The meme* settings are unused since 1.22.0: the meme moved too.
	// Unused since 1.20.0, kept in the file on purpose: keepServerPacks, centerCursor, etherZoom*, msaClientId and
	// accountsButtonOnTitle moved to Universal Tool, which reads them from here on its first start.

	// Rankings view
	public String board = "ironman";
	public boolean kit = false;
	public int every = 1;
	public int plotsFilter = 0;
	public String sort = "coins";
	/** Theme id: glass, ledger, lab, or one of your own in config/greenhouse-tool/themes. */
	public String theme = "glass";

	// Tracker
	/** The flow you're running (shown on the HUD and compared against). */
	/** What the window showed when it was last closed, so it reopens there. */
	public String lastFlowId = null;
	public String lastTab = "FLOWS";
	public String activeFlowId = null;
	public String activeFlowTitle = null;
	/** Expected coins/day of the active flow at {@link #every}, saved when you pick it. */
	public double activeFlowExpected = 0;
	/** One greenhouse growth cycle. Max stats ~1h 44m 20s; set yours with /ght cycle. */
	/** How harvests are valued: NPC, BAZAAR_SELL, BAZAAR_OFFER or BEST (see Prices.Mode). */
	public String priceMode = "NPC";
	/** Keep server resource packs (Hypixel's SkyBlock textures) loaded instead of unloading/reloading them. */
	public boolean keepServerPacks = true;
	/** Meme: the gemstone cat and the Glossy MLG montage. */
	public boolean memeGemstones = true;
	public boolean memeSound = true;
	/** Speeds up the whole meme (cat and chaos): 1, 1.5, 2 or 3. */
	public double memeSpeed = 1.0;
	/** 1 = some chaos, 2 = more, 3 = MAXIMUM (all overlays at once, everything everywhere, sounds on top of each other). */
	public int memeChaos = 3;
	/** Any dye drop starts the montage too. */
	public boolean memeDyes = true;
	/** The pet you last summoned (from your chat), "-" = none out; read by the gear check. */
	public String lastPet = "";
	/** These drops start the montage too. */
	public boolean memeGlossy = true, memePhoenix = true, memeEnderDragon = true, memeDaedalus = true;
	/** All other HUDs (hotbar, chat, scoreboard, other mods) are hidden while the montage plays. */
	public boolean memeHideHud = true;
	/** Stage and timers over every mutation in the greenhouse. */
	public boolean plantTimers = true;
	/** Water level over each growing plant, and a coloured box on its soil. */
	public boolean waterLabels = true, waterHighlight = true;
	/** Chorus collision chance and break order; the loss you accept, in percent. */
	public boolean chorusWarning = true;
	public double chorusTolerance = 0.2;
	/** Break protection. */
	public boolean protectPests = true, protectChorusOrder = true, protectUnripe = false, protectFortune = false, protectTool = true;
	public int fortuneThreshold = 2000;
	/** Title, sound, chat and HUD countdown for a Magic Jellybean at 108/120. */
	public boolean jellyAlert = true;
	/** "Coming up": the next events across all greenhouses. -1/-1 = beside the scoreboard until moved. */
	public boolean comingUp = true;
	public boolean comingUpOnlyInGarden = true;
	public int comingUpLines = 5;
	public int comingX = -1;
	public int comingY = -1;
	/** A chat line and sound when a plant warning comes due (dry, decay, asleep, charged, hungry, Glasscorn, Aloe). */
	public boolean comingUpAlerts = true;
	/** Also list asleep / charged / Glasscorn / Aloe / Fleshtrap (by default only decay, fully grown, needs water). */
	public boolean comingUpExtras = false;
	/** One chat message on joining SkyBlock: fully grown, needs water, about to decay, per plot. */
	public boolean loginSummary = true;
	/** Chat line when the pest traps are full, and every how many minutes again until they're emptied (0: once). */
	public boolean trapAlert = true;
	public int trapReminder = 5;
	public static final int[] TRAP_REMINDERS = {0, 1, 2, 3, 5, 10, 15, 20, 30, 45, 60};
	/** A green outline around fully grown mutations (ready to harvest). */
	public boolean highlightGrown = true;
	/** "Show on plot" turns the layout to fit what's already planted. */
	public boolean layoutAutoTurn = true;
	/** HUD boxes that would overlap are drawn apart. */
	public boolean hudApart = true;
	/** One label per kind of plant (and the full text for the one you look at) instead of one over every plant. */
	public boolean groupLabels = true;
	/** "Coming up" shows one watering trip instead of a line per plant kind. */
	public boolean waterPlan = true;
	/** "Coming up" and /ght plots say which mutations to keep when you harvest. */
	public boolean keepList = true;
	/** A chat line when a new version is out; the version it was last said for. */
	public boolean updateNotice = true;
	public String updateNoticeFor = "";
	/** Chat lines when a greenhouse is being read and when that's done. */
	public boolean plotNotice = true;
	/** A short chime when the greenhouse growth tick happens (while you're in the Garden). */
	public boolean growthChime = false;
	/** The version you had last time (for What's new), and what's new is counted from. */
	public String lastSeenVersion = "";
	public String whatsNewSince = "";
	/** A config file was there when the game started (so this isn't a first install). */
	public static transient boolean hadFile;
	/** Step-by-step switch to a pasted layout (checklist in the hologram panel, "next" over the cell). */
	public boolean layoutSteps = true;
	/** Follow the tracked flow on each plot: which step it's on, how well the plot fits it, when the step is done. */
	/** Menus open with the cursor in the middle, even if you were still moving the mouse. */
	public boolean centerCursor = true;
	public boolean flowFollow = true;
	/** When a step is done and the flow's layout is on the plot, show the next step's layout right away. */
	public boolean flowAutoShow = true;
	/** Mouse speed while the etherwarp zoom is fully in, in percent (100 = unchanged). */
	public int etherZoomMouse = 50;
	/** Only zoom when the block you aim at is at least this many blocks away. */
	public int etherZoomMinDistance = 24;
	/** No zoom past this: the farthest etherwarp reaches (57 + Tuned Transmission's 4). */
	public int etherZoomMaxDistance = 61;
	/** Which default changes have been applied to this file (old saved defaults get the new ones). */
	public int defaultsVersion = 0;
	/** Zoom in while sneaking with an etherwarp item. */
	public boolean etherZoom = true;
	/** How far it zooms in: percent less field of view. */
	public int etherZoomPercent = 60;
	/** How long the zoom takes, in seconds (0 = instant). */
	public double etherZoomTime = 0.1;
	/** The cat zooms into the camera when its 3 seconds are up. */
	public boolean memeCatZoom = false;
	/** The ending clip after the chaos, on its own switch and speed. */
	public boolean memeEnding = true;
	public double memeEndingSpeed = 1.0;
	public static final double DEFAULT_CYCLE_MINUTES = 104.33;
	public double cycleMinutes = DEFAULT_CYCLE_MINUTES;
	/** Use the cycle length learnt from Diagnostics readings instead of {@link #cycleMinutes}. */
	public boolean cycleAuto = true;
	public boolean alertWhenReady = true;

	// Accounts
	/**
	 * Microsoft app id used for new sign-ins. Empty = Prism Launcher's (Mojang only lets approved apps sign in to
	 * Minecraft). If you register and get your own app approved, put its id here.
	 */
	public String msaClientId = "";
	public boolean accountsButtonOnTitle = true;

	// HUD
	public boolean hudEnabled = true;
	public boolean hudOnlyInGarden = true;
	/** The hologram control panel (rotate / switch layout buttons, clicked with chat open). */
	public boolean holoPanel = true;
	public boolean holoOnlyInGarden = true;
	/** Colour the ground blocks (farmland, soul sand, …) of a pasted layout that aren't right yet. */
	public boolean groundPreview = true;
	public int holoX = 4;
	/** Gear check (pet, armor, equipment, best hoe for the mutation you look at). */
	public boolean gearCheck = true;
	public boolean gearHud = true;
	public boolean gearOnlyInGarden = true;
	/** Collapse the gear box to one line while everything is right. */
	public boolean gearCompact = true;
	public boolean hoeCheck = true;
	public boolean gearChatWarning = true;
	public int gearX = 4;
	public int gearY = 176;
	public int holoY = 112;
	public int hudX = 4;
	public int hudY = 40;

	public static ModConfig get() {
		return instance;
	}

	private static Path file() {
		return GreenhouseTool.configDir().resolve("config.json");
	}

	public static void load() {
		Path file = file();
		hadFile = Files.exists(file);
		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file)) {
				ModConfig loaded = GSON.fromJson(reader, ModConfig.class);
				if (loaded != null) instance = loaded;
				// 1.7.2: the zoom distance default went from 10 to 25 blocks; keep it if you changed it yourself
				if (instance.defaultsVersion < 1 && instance.etherZoomMinDistance == 10) instance.etherZoomMinDistance = 25;
				// 1.10.1: new zoom defaults (24 blocks, 60%, 0.10 s); only values still on the old default move
				if (instance.defaultsVersion < 2) {
					if (instance.etherZoomMinDistance == 25) instance.etherZoomMinDistance = 24;
					if (instance.etherZoomPercent == 30) instance.etherZoomPercent = 60;
					if (Math.abs(instance.etherZoomTime - 0.2) < 1e-9) instance.etherZoomTime = 0.1;
				}
			} catch (Exception e) {
				GreenhouseTool.LOGGER.warn("Could not read {}, using defaults", file, e);
			}
		}
		instance.defaultsVersion = 2;
		instance.clamp();
		save();
	}

	public static void save() {
		try {
			at.tpollheimer.greenhousetool.util.SafeFiles.write(file(), GSON.toJson(instance));
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Could not save config", e);
		}
	}

	private void clamp() {
		if (!"normal".equals(board)) board = "ironman";
		boolean validEvery = false;
		for (int e : EVERY_VALUES) validEvery |= e == every;
		if (!validEvery) every = 1;
		if (plotsFilter < 0 || plotsFilter > 3) plotsFilter = 0;
		if (sort == null) sort = "coins";
		if (cycleMinutes < 10 || cycleMinutes > 600) cycleMinutes = 104.33;
	}

	/** Login frequencies the SkyShards leaderboard is verified at. */
	public static final int[] EVERY_VALUES = {1, 2, 3, 4, 6, 8, 12};

	public long cycleMillis() {
		long learned = at.tpollheimer.greenhousetool.tracker.TrackerData.get().learnedCycleMs;
		if (cycleAuto && learned > 0) return learned;
		return Math.round(cycleMinutes * 60_000);
	}
}
