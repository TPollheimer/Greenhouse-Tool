package at.tpollheimer.greenhousetool.integration;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.data.GameData;

/**
 * Everything that touches Skyblocker lives here, so a Skyblocker update can only break one file.
 * <ul>
 *   <li>Plot preview: Skyblocker's {@code /skyblocker garden greenhouse paste} reads a SkyShards Designer link from the
 *   clipboard and draws the layout as ghost crops on the greenhouse you stand in.</li>
 *   <li>Crop icons: Skyblocker's greenhouse crop table has the player-head textures of every mutation.</li>
 *   <li>Location: Skyblocker knows when you're in the Garden.</li>
 * </ul>
 */
public final class SkyblockerBridge {
	private static final Minecraft CLIENT = Minecraft.getInstance();
	/** SkyShards palette order of mutations = Skyblocker's GreenhouseCrops ids 1..40. */
	private static final String[] MUTATION_ORDER = {
			"ashwreath", "choconut", "dustgrain", "gloomgourd", "lonelily", "scourroot", "shadevine", "veilshroom",
			"witherbloom", "chocoberry", "cindershade", "coalroot", "creambloom", "duskbloom", "thornshade", "blastberry",
			"cheesebite", "chloronite", "do_not_eat_shroom", "fleshtrap", "magic_jellybean", "noctilume", "snoozling", "soggybud",
			"chorus_fruit", "plantboy_advance", "puffercloud", "shellfruit", "startlevine", "stoplight_petal", "thunderling",
			"turtlellini", "zombud", "all_in_aloe", "devourer", "glasscorn", "godseed", "jerryflower", "phantomleaf", "timestalk"
	};
	private static final Map<String, Integer> SKYBLOCKER_CROP_IDS = new HashMap<>();
	private static final Map<String, ItemStack> ICONS = new HashMap<>();
	private static boolean iconsBroken = false;

	static {
		for (int i = 0; i < MUTATION_ORDER.length; i++) SKYBLOCKER_CROP_IDS.put(MUTATION_ORDER[i], i + 1);
		SKYBLOCKER_CROP_IDS.put("cocoa_beans", 41);
		SKYBLOCKER_CROP_IDS.put("wild_rose", 42);
		SKYBLOCKER_CROP_IDS.put("moonflower", 43);
		SKYBLOCKER_CROP_IDS.put("sunflower", 44);
		SKYBLOCKER_CROP_IDS.put("cactus", 45);
		SKYBLOCKER_CROP_IDS.put("melon", 46);
		SKYBLOCKER_CROP_IDS.put("pumpkin", 47);
		SKYBLOCKER_CROP_IDS.put("brown_mushroom", 48);
		SKYBLOCKER_CROP_IDS.put("red_mushroom", 49);
		SKYBLOCKER_CROP_IDS.put("fermento", 58);
	}

	private SkyblockerBridge() {
	}

	// ---- Plot preview ------------------------------------------------------------------------------------------

	/** Copies the Designer link and asks Skyblocker to preview it on the greenhouse you're standing in. */
	public static void previewOnPlot(String designerLink) {
		if (CLIENT.player == null || designerLink == null) return;
		Platform.copy(designerLink);
		runCommand("skyblocker garden greenhouse paste");
	}

	public static void rotate(boolean left) {
		runCommand("skyblocker garden greenhouse rotate " + (left ? "left" : "right"));
	}

	public static void mirror() {
		runCommand("skyblocker garden greenhouse mirror");
	}

	public static void clearPreview() {
		runCommand("skyblocker garden greenhouse endPaste");
	}

	/** Fabric runs client commands sent this way locally, so nothing is sent to Hypixel. */
	private static void runCommand(String command) {
		if (CLIENT.player == null) return;
		if (!GreenhouseTool.isSkyblockerLoaded()) {
			CLIENT.player.sendSystemMessage(Component.literal("[Greenhouse Tool] Skyblocker isn't installed, so the plot preview isn't available.").withStyle(ChatFormatting.RED));
			return;
		}
		// Only ever run it as a client command: if Skyblocker's command isn't registered here, send nothing
		// (otherwise Minecraft would pass the unknown command on to the server)
		var dispatcher = net.fabricmc.fabric.api.client.command.v2.ClientCommands.getActiveDispatcher();
		String root = command.split(" ", 2)[0];
		if (dispatcher == null || dispatcher.getRoot().getChild(root) == null) {
			CLIENT.player.sendSystemMessage(Component.literal("[Greenhouse Tool] Skyblocker's /" + root + " command isn't available right now.").withStyle(ChatFormatting.RED));
			return;
		}
		Platform.runCommand(command);
	}

	// ---- Location -----------------------------------------------------------------------------------------------

	/** The SkyBlock profile's ID (Hypixel prints it on joining SkyBlock), or "" until known. */
	public static String profileId() {
		try {
			String id = de.hysky.skyblocker.utils.Utils.getProfileId();
			return id == null ? "" : id;
		} catch (Throwable t) {
			return "";
		}
	}

	private static List<at.tpollheimer.greenhousetool.plants.JellyContest.Contest> testContests;

	/** For the in-game test. */
	public static void setContestsForTest(List<at.tpollheimer.greenhousetool.plants.JellyContest.Contest> list) {
		testContests = list;
	}

	/** This SkyBlock year's farming contests from Skyblocker's event calendar (it loads that itself); empty if not there. */
	public static List<at.tpollheimer.greenhousetool.plants.JellyContest.Contest> contests() {
		if (testContests != null) return testContests;
		List<at.tpollheimer.greenhousetool.plants.JellyContest.Contest> out = new java.util.ArrayList<>();
		try {
			var events = de.hysky.skyblocker.skyblock.events.EventNotifications.getEvents().get(de.hysky.skyblocker.skyblock.events.EventNotifications.JACOBS);
			if (events != null) for (var e : events) e.extras().left().ifPresent(crops -> out.add(
					new at.tpollheimer.greenhousetool.plants.JellyContest.Contest(e.start() * 1000, (e.start() + e.duration()) * 1000, crops)));
		} catch (Throwable t) {
			return List.of(); // another Skyblocker version
		}
		return out;
	}

	public static boolean isInGarden() {
		if (!GreenhouseTool.isSkyblockerLoaded()) return true;
		try {
			return de.hysky.skyblocker.utils.Utils.isInGarden();
		} catch (Throwable t) {
			return true;
		}
	}

	// ---- Icons --------------------------------------------------------------------------------------------------

	/**
	 * The item to draw for a crop or mutation, or null if items can't be created yet (Minecraft binds item
	 * components only once a world is loaded, so on the title screen there are no icons).
	 */
	private static final Map<String, Long> REPO_MISSES = new java.util.concurrent.ConcurrentHashMap<>();

	/** A placeholder icon that shouldn't be cached yet. */
	private static final class RetryLater extends RuntimeException {
		final ItemStack placeholder;

		RetryLater(ItemStack placeholder) {
			super(null, null, false, false);
			this.placeholder = placeholder;
		}
	}

	public static ItemStack icon(String itemId) {
		if (itemId == null) return null;
		ItemStack cached = ICONS.get(itemId);
		if (cached != null) return cached;
		try {
			ItemStack stack = createIcon(itemId);
			ICONS.put(itemId, stack);
			return stack;
		} catch (RetryLater later) {
			return later.placeholder;
		} catch (RuntimeException notReady) {
			return null;
		}
	}

	private static ItemStack createIcon(String itemId) {
		Integer cropId = SKYBLOCKER_CROP_IDS.get(itemId);
		if (cropId != null && !iconsBroken && GreenhouseTool.isSkyblockerLoaded()) {
			try {
				var crop = de.hysky.skyblocker.skyblock.garden.GreenhouseCrops.CROP_BY_INT.get(cropId);
				if (crop != null && crop.isHead()) {
					ItemStack stack = crop.displayStack().getStackOrEmpty();
					if (!stack.isEmpty()) return stack.copy();
				}
			} catch (Throwable t) {
				iconsBroken = true;
				GreenhouseTool.LOGGER.warn("Skyblocker crop icons unavailable, using vanilla items", t);
			}
		}
		// Everything else (Enchanted Sugar, Compacted Moonflower, chips …): the real SkyBlock item from Skyblocker's repo
		if (GreenhouseTool.isSkyblockerLoaded() && !iconsBroken) {
			ItemStack repo = repoItem(itemId.toUpperCase(java.util.Locale.ROOT));
			if (repo != null && !repo.isEmpty()) return repo.copy();
			// Not in the repo (yet: it loads after joining): keep asking for a minute before settling on the placeholder
			long first = REPO_MISSES.computeIfAbsent(itemId, k -> System.currentTimeMillis());
			if (System.currentTimeMillis() - first < 60_000) throw new RetryLater(new ItemStack(vanillaIcon(itemId)));
		}
		return new ItemStack(vanillaIcon(itemId));
	}

	private static Item vanillaIcon(String itemId) {
		return switch (itemId) {
			case "wheat" -> Items.WHEAT;
			case "seeds" -> Items.WHEAT_SEEDS;
			case "potato" -> Items.POTATO;
			case "carrot" -> Items.CARROT;
			case "pumpkin" -> Items.PUMPKIN;
			case "melon" -> Items.MELON_SLICE;
			case "cocoa_beans" -> Items.COCOA_BEANS;
			case "sugar_cane" -> Items.SUGAR_CANE;
			case "cactus" -> Items.CACTUS;
			case "nether_wart" -> Items.NETHER_WART;
			case "red_mushroom" -> Items.RED_MUSHROOM;
			case "brown_mushroom" -> Items.BROWN_MUSHROOM;
			case "moonflower" -> Items.BLUE_ORCHID;
			case "sunflower" -> Items.SUNFLOWER;
			case "wild_rose" -> Items.ROSE_BUSH;
			case "fire" -> Items.FIRE_CHARGE;
			case "dead_plant" -> Items.DEAD_BUSH;
			case "fermento" -> Items.FERMENTED_SPIDER_EYE;
			case "ethereal_vine" -> Items.VINE;
			case "helianthus" -> Items.SUNFLOWER;
			default -> switch (GameData.rarity(itemId)) {
				case COMMON -> Items.IRON_NUGGET;
				case UNCOMMON -> Items.EMERALD;
				case RARE -> Items.LAPIS_LAZULI;
				case EPIC -> Items.AMETHYST_SHARD;
				case LEGENDARY -> Items.GOLD_INGOT;
				default -> Items.PAPER;
			};
		};
	}

	// ---- Gear check -------------------------------------------------------------------------------------------

	/** Skyblocker's record of the active pet's type, e.g. "ROSE_DRAGON"; null when it doesn't know yet. */
	public static String currentPetType() {
		try {
			var pet = de.hysky.skyblocker.skyblock.PetCache.getCurrentPet();
			return pet == null || pet.isEmpty() ? null : pet.type();
		} catch (Throwable t) {
			return null;
		}
	}

	/** Necklace, cloak, belt, gloves/bracelet as Skyblocker last saw them in /equipment (empty stacks if never). */
	public static ItemStack[] equipment() {
		try {
			return de.hysky.skyblocker.skyblock.item.SkyblockInventoryScreen.getCurrentEquipmentSet();
		} catch (Throwable t) {
			return new ItemStack[] {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
		}
	}

	/** The item's SkyBlock ID ("" for vanilla items). */
	public static String itemId(ItemStack stack) {
		try {
			return de.hysky.skyblocker.utils.ItemUtils.getItemId(stack);
		} catch (Throwable t) {
			return "";
		}
	}

	/** The lines of one tab-list section as Skyblocker reads them (e.g. "Pet"), or null if it isn't there. */
	public static java.util.List<String> tabWidgetLines(String name) {
		try {
			var w = de.hysky.skyblocker.skyblock.tabhud.util.PlayerListManager.getListWidget(name);
			if (w == null) return null;
			java.util.List<String> out = new java.util.ArrayList<>();
			out.add(w.detail().getString());
			for (var line : w.lines()) out.add(line.getString());
			return out;
		} catch (Throwable t) {
			return null;
		}
	}

	/** A whole-number value from the item's SkyBlock data (e.g. ethermerge), or 0. */
	public static int customInt(ItemStack stack, String key) {
		try {
			return de.hysky.skyblocker.utils.ItemUtils.getCustomData(stack).getIntOr(key, 0);
		} catch (Throwable t) {
			return 0;
		}
	}

	/** SkyBlock enchant IDs on the item, e.g. turbo_potato. */
	public static java.util.Set<String> enchantments(ItemStack stack) {
		try {
			return de.hysky.skyblocker.utils.ItemUtils.getCustomData(stack).getCompoundOrEmpty("enchantments").keySet();
		} catch (Throwable t) {
			return java.util.Set.of();
		}
	}

	private static final java.util.Map<String, ItemStack> CROP_ICONS = new java.util.concurrent.ConcurrentHashMap<>();

	/** The icon Skyblocker uses for a greenhouse crop (its head, or the crop's item), by name; empty if unknown. */
	public static ItemStack cropIcon(String name) {
		if (name == null) return ItemStack.EMPTY;
		return CROP_ICONS.computeIfAbsent(name, n -> {
			try {
				String want = n.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "");
				for (var crop : de.hysky.skyblocker.skyblock.garden.GreenhouseCrops.CROP_BY_INT.values()) {
					if (!crop.name().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "").equals(want)) continue;
					if (crop.isHead()) return crop.displayStack().getStackOrEmpty();
					var item = crop.cropBlock().asItem();
					return item == net.minecraft.world.item.Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
				}
			} catch (Throwable t) {
				// fine: no icon
			}
			return ItemStack.EMPTY;
		});
	}

	/** Which greenhouse crop a crop armor stand's head is (the way Skyblocker's paste preview tells), or null. */
	public static String greenhouseCrop(ItemStack head) {
		try {
			String name = head.getHoverName().getString();
			for (var crop : de.hysky.skyblocker.skyblock.garden.GreenhouseCrops.CROP_ID_MAP.values()) {
				if (crop.isHead() && name.contains(crop.armorStandName())) return crop.name();
			}
			var texture = de.hysky.skyblocker.utils.ItemUtils.getHeadTextureOptional(head);
			if (texture.isEmpty()) return null;
			var crop = de.hysky.skyblocker.skyblock.garden.GreenhouseCrops.CROP_BY_HEAD_TEXTURE_HASH.get(texture.get());
			return crop == null ? null : crop.name();
		} catch (Throwable t) {
			return null;
		}
	}

	/** The sidebar lines with their colours (Skyblocker keeps them), or empty. */
	public static java.util.List<net.minecraft.network.chat.Component> scoreboardLines() {
		try {
			return new java.util.ArrayList<>(de.hysky.skyblocker.utils.Utils.TEXT_SCOREBOARD);
		} catch (Throwable t) {
			return java.util.List.of();
		}
	}

	/** The skin texture of a player head (Base64), or "" if it has none. */
	public static String headTexture(ItemStack head) {
		try {
			return de.hysky.skyblocker.utils.ItemUtils.getHeadTextureOptional(head).orElse("");
		} catch (Throwable t) {
			return "";
		}
	}

	public static boolean isOnSkyblock() {
		if (!GreenhouseTool.isSkyblockerLoaded()) return false;
		try {
			return de.hysky.skyblocker.utils.Utils.isOnSkyblock();
		} catch (Throwable t) {
			return false;
		}
	}

	/** An item from Skyblocker's item repository by SkyBlock id (e.g. GLOSSY_GEMSTONE), or null. Only in a world. */
	public static ItemStack repoItem(String id) {
		try {
			var stack = de.hysky.skyblocker.skyblock.itemlist.ItemRepository.getItemStack(id);
			return stack == null ? null : stack.getStackOrEmpty();
		} catch (Throwable t) {
			return null;
		}
	}
}
