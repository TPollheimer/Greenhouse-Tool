package at.tpollheimer.greenhousetool;

import java.nio.file.Path;
import java.util.function.BooleanSupplier;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;

import at.tpollheimer.greenhousetool.accounts.SessionSwitcher;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.data.GameData;
import at.tpollheimer.greenhousetool.theme.Theme;
import at.tpollheimer.greenhousetool.theme.Themes;
import at.tpollheimer.greenhousetool.tracker.HarvestTracker;
import at.tpollheimer.greenhousetool.tracker.TrackerData;
import at.tpollheimer.greenhousetool.tracker.TrackerHud;
import at.tpollheimer.greenhousetool.ui.AccountsScreen;
import at.tpollheimer.greenhousetool.ui.GreenhouseScreen;
import at.tpollheimer.greenhousetool.ui.HudEditScreen;
import at.tpollheimer.greenhousetool.ui.HologramHud;
import at.tpollheimer.greenhousetool.ui.GearHud;
import at.tpollheimer.greenhousetool.zoom.EtherwarpZoom;
import at.tpollheimer.greenhousetool.gear.GearCheck;
import at.tpollheimer.greenhousetool.meme.GemstoneMeme;
import at.tpollheimer.greenhousetool.data.Prices;
import at.tpollheimer.greenhousetool.ui.SettingsScreen;
import at.tpollheimer.greenhousetool.integration.Hologram;
import at.tpollheimer.greenhousetool.integration.GroundPreview;
import at.tpollheimer.greenhousetool.util.Fmt;

public class GreenhouseTool implements ClientModInitializer {
	public static final String MOD_ID = "greenhouse-tool";
	public static final String NAMESPACE = "greenhouse_tool";
	public static final Logger LOGGER = LoggerFactory.getLogger("Greenhouse Tool");

	private static BooleanSupplier openKey;
	private static final java.util.Map<String, Platform.Key> KEYS = new java.util.LinkedHashMap<>();
	private static Screen pendingScreen;
	private static Boolean skyblockerLoaded;

	@Override
	public void onInitializeClient() {
		ModConfig.load();
		GameData.load();
		at.tpollheimer.greenhousetool.tracker.HarvestFamilies.load();
		at.tpollheimer.greenhousetool.onboarding.Changelog.load();
		TrackerData.load();
		GearCheck.load();
		Prices.setMode(Prices.Mode.of(ModConfig.get().priceMode));
		Prices.load(configDir());
		GemstoneMeme.loadInBackground();
		Themes.load(configDir().resolve("themes"));
		if (!Themes.select(ModConfig.get().theme)) ModConfig.get().theme = Themes.current().id;

		openKey = Platform.registerKey(NAMESPACE, "key.greenhouse_tool.open", InputConstants.KEY_J);
		at.tpollheimer.greenhousetool.plants.BreakProtection.bypassKey = Platform.registerHeldKey(NAMESPACE, "key.greenhouse_tool.break_anyway", InputConstants.KEY_LALT);
		// Optional: the hologram panel (clicked with chat open) does the same; these start unbound
		hologramKey("toggle_hologram", Platform.UNBOUND, Hologram::toggle);
		hologramKey("rotate_right", Platform.UNBOUND, () -> Hologram.rotate(false));
		hologramKey("rotate_left", Platform.UNBOUND, () -> Hologram.rotate(true));
		hologramKey("mirror", Platform.UNBOUND, Hologram::mirror);
		hologramKey("next_layout", Platform.UNBOUND, () -> Hologram.cycle(1));
		hologramKey("previous_layout", Platform.UNBOUND, () -> Hologram.cycle(-1));
		Platform.onChatClick(HologramHud::click);
		if (isSkyblockerLoaded()) {
			GroundPreview.init();
			at.tpollheimer.greenhousetool.plants.PlantTimers.init();
			at.tpollheimer.greenhousetool.integration.LayoutSwitch.init();
		}

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			at.tpollheimer.greenhousetool.onboarding.Onboarding.tick();
			if (pendingScreen != null) {
				Platform.setScreen(pendingScreen);
				pendingScreen = null;
			}
			while (openKey.getAsBoolean()) {
				if (Platform.screen() == null) Platform.setScreen(new GreenhouseScreen());
			}
			for (Runnable r : HOLOGRAM_ACTIONS.keySet()) {
				while (HOLOGRAM_ACTIONS.get(r).getAsBoolean()) {
					if (Platform.screen() == null && client.player != null) r.run();
				}
			}
			HarvestTracker.tick();
			GearCheck.tick();
			GemstoneMeme.tick();
			EtherwarpZoom.tick();
			if (isSkyblockerLoaded()) {
				GroundPreview.tick();
				at.tpollheimer.greenhousetool.plants.PlantTimers.tick();
				at.tpollheimer.greenhousetool.integration.LayoutSwitch.tick();
				at.tpollheimer.greenhousetool.plants.ProfileData.tick();
				at.tpollheimer.greenhousetool.plants.LoginSummary.tick();
				if (client.player != null && client.player.tickCount % 20 == 0) at.tpollheimer.greenhousetool.plants.Greenhouses.tick(System.currentTimeMillis());
			}
			if (Prices.mode().usesBazaar() && client.player != null) Prices.refreshBazaarIfStale();
		});

		AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
			// Break protection: hold back your own click (nothing is sent)
			if (level.isClientSide() && isSkyblockerLoaded() && at.tpollheimer.greenhousetool.plants.BreakProtection.refuses(pos)) return InteractionResult.FAIL;
			if (level.isClientSide()) {
				HarvestTracker.onBlockAction(pos);
				if (isSkyblockerLoaded()) {
					at.tpollheimer.greenhousetool.plants.PlotInfo.touch(pos.getX(), pos.getZ());
					at.tpollheimer.greenhousetool.plants.PlantTimers.onAction();
				}
			}
			return InteractionResult.PASS;
		});
		// Placing a crop or mutation, hoeing, watering: the plot looks different afterwards
		net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide() && isSkyblockerLoaded()) {
				at.tpollheimer.greenhousetool.plants.PlotInfo.touch(hit.getBlockPos().getX(), hit.getBlockPos().getZ());
				at.tpollheimer.greenhousetool.plants.PlantTimers.onAction();
				at.tpollheimer.greenhousetool.plants.PlotInfo.onUse(player.getItemInHand(hand));
			}
			return InteractionResult.PASS;
		});
		// Right-clicking a mutation's armor stand (Diagnostics Tool, watering can)
		net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide() && isSkyblockerLoaded() && entity instanceof net.minecraft.world.entity.decoration.ArmorStand) {
				at.tpollheimer.greenhousetool.plants.PlotInfo.touch(entity.getBlockX(), entity.getBlockZ());
				at.tpollheimer.greenhousetool.plants.PlantTimers.onAction();
				at.tpollheimer.greenhousetool.plants.PlotInfo.onUse(player.getItemInHand(hand));
			}
			return InteractionResult.PASS;
		});
		// Watering can used into the air: the water bars show up all the same
		net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player, level, hand) -> {
			if (level.isClientSide() && isSkyblockerLoaded()) {
				at.tpollheimer.greenhousetool.plants.PlotInfo.onUse(player.getItemInHand(hand));
				// Items used into the air can change the plot too (Rosewater Flask: up to 4 stages at once): look again
				if (at.tpollheimer.greenhousetool.integration.SkyblockerBridge.isInGarden()) at.tpollheimer.greenhousetool.plants.PlantTimers.onAction();
			}
			return InteractionResult.PASS;
		});
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
			// Mutations shown as armor stands are broken by hitting the stand
			if (level.isClientSide() && isSkyblockerLoaded() && entity instanceof net.minecraft.world.entity.decoration.ArmorStand
					&& at.tpollheimer.greenhousetool.plants.BreakProtection.refuses(entity.blockPosition())) return InteractionResult.FAIL;
			if (level.isClientSide()) {
				HarvestTracker.onEntityAction(entity);
				if (isSkyblockerLoaded()) at.tpollheimer.greenhousetool.plants.PlotInfo.touch(entity.getBlockX(), entity.getBlockZ());
			}
			return InteractionResult.PASS;
		});
		ClientPlayerBlockBreakEvents.AFTER.register((level, player, pos, state) -> {
			HarvestTracker.onBlockAction(pos);
			if (isSkyblockerLoaded()) {
				at.tpollheimer.greenhousetool.plants.PlotInfo.touch(pos.getX(), pos.getZ());
				at.tpollheimer.greenhousetool.plants.PlantTimers.onAction();
			}
		});
		// MODIFY_GAME runs for every message, even ones another mod hides afterwards
		// Save on leaving a server and on quitting; forget the profile until the next one says which it is
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> saveEverything(true));
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(client -> saveEverything(true));
		ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
			try {
				if (!overlay) HarvestTracker.onChat(message);
				HarvestTracker.onAnyText(message.getString(), overlay ? "action bar" : "chat");
				if (isSkyblockerLoaded()) at.tpollheimer.greenhousetool.plants.PlantTimers.onText(message.getString());
				if (isSkyblockerLoaded() && !overlay) at.tpollheimer.greenhousetool.plants.ProfileData.onChat(ChatFormatting.stripFormatting(message.getString()));
				GemstoneMeme.onText(message.getString() + "\n" + HarvestTracker.hoverText(message));
				if (!overlay) GemstoneMeme.onDyeText(message.getString());
				if (!overlay) GemstoneMeme.onRareText(message.getString());
				if (!overlay) at.tpollheimer.greenhousetool.gear.PetTracker.onChat(net.minecraft.ChatFormatting.stripFormatting(message.getString()));
			} catch (Exception e) {
				LOGGER.warn("Couldn't read a chat message", e);
			}
			return message;
		});

		// Accounts: remember who the launcher started us as, and add an "Accounts" button to the title and server list
		ClientLifecycleEvents.CLIENT_STARTED.register(client -> SessionSwitcher.rememberLaunchUser());
		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (!ModConfig.get().accountsButtonOnTitle) return;
			if (!(screen instanceof TitleScreen) && !(screen instanceof JoinMultiplayerScreen)) return;
			String label = "Accounts: " + client.getUser().getName();
			int w = Math.min(160, client.font.width(label) + 16);
			Screens.getWidgets(screen).add(Button.builder(Component.literal(label), b -> Platform.setScreen(new AccountsScreen(screen))).bounds(4, 4, w, 20).build());
		});

		Platform.registerHud(NAMESPACE, "tracker", TrackerHud::render);
		Platform.registerHud(NAMESPACE, "hologram", HologramHud::render);
		Platform.registerHud(NAMESPACE, "gear", GearHud::render);
		Platform.registerHud(NAMESPACE, "meme", GemstoneMeme::render);
		Platform.registerHud(NAMESPACE, "jelly", at.tpollheimer.greenhousetool.plants.JellyAlert::render);
		Platform.registerHud(NAMESPACE, "coming_up", at.tpollheimer.greenhousetool.ui.ComingUpHud::render);

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
			dispatcher.register(commands("ght"));
			dispatcher.register(commands("greenhousetool"));
		});

		LOGGER.info("Greenhouse Tool loaded for Minecraft {} (Skyblocker {}), theme {}", Platform.MC_VERSION, isSkyblockerLoaded() ? "found" : "missing", Themes.current().id);
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> commands(String name) {
		return ClientCommands.literal(name)
				.executes(ctx -> open(new GreenhouseScreen()))
				.then(ClientCommands.literal("tracker").executes(ctx -> open(new GreenhouseScreen(GreenhouseScreen.Tab.TRACKER))))
				.then(ClientCommands.literal("settings").executes(ctx -> open(new SettingsScreen(null))))
				.then(ClientCommands.literal("plots").executes(ctx -> open(new at.tpollheimer.greenhousetool.ui.PlotsScreen(null))))
				.then(ClientCommands.literal("whatsnew").executes(ctx -> open(new at.tpollheimer.greenhousetool.ui.WhatsNewScreen(null))))
				.then(ClientCommands.literal("tour").executes(ctx -> open(new at.tpollheimer.greenhousetool.ui.TourScreen(null))))
				.then(ClientCommands.literal("copylayout").executes(ctx -> {
					var plot = at.tpollheimer.greenhousetool.plants.PlantTimers.currentPlot();
					if (plot == null) feedback(ctx.getSource(), "Stand on a greenhouse plot (and give it a moment to be read) first.");
					else at.tpollheimer.greenhousetool.plants.PlotCopy.copy(plot);
					return Command.SINGLE_SUCCESS;
				}))
				.then(ClientCommands.literal("flow")
						.then(ClientCommands.literal("next").executes(ctx -> flowMove(ctx.getSource(), 1)))
						.then(ClientCommands.literal("back").executes(ctx -> flowMove(ctx.getSource(), -1)))
						.then(ClientCommands.literal("show").executes(ctx -> {
							String r = at.tpollheimer.greenhousetool.flow.FlowFollow.showCurrent();
							if (r != null) feedback(ctx.getSource(), r);
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommands.literal("detect").executes(ctx -> {
							feedback(ctx.getSource(), at.tpollheimer.greenhousetool.flow.FlowFollow.redetect());
							return Command.SINGLE_SUCCESS;
						})))
				.then(ClientCommands.literal("plants").then(ClientCommands.literal("dump").executes(ctx -> {
					ctx.getSource().sendFeedback(Component.literal("[Greenhouse Tool] ").withStyle(ChatFormatting.DARK_GREEN)
							.append(Component.literal(at.tpollheimer.greenhousetool.plants.PlantTimers.dump()).withStyle(ChatFormatting.GRAY)));
					return Command.SINGLE_SUCCESS;
				})))
				.then(ClientCommands.literal("stage")
						.then(ClientCommands.argument("time", StringArgumentType.greedyString()).executes(ctx -> {
							long ms = Fmt.parseDuration(StringArgumentType.getString(ctx, "time"));
							if (ms < 0) {
								feedback(ctx.getSource(), "§cCouldn't read that. Example: /" + name + " stage 1h 20m");
								return 0;
							}
							HarvestTracker.setNextStageIn(ms);
							feedback(ctx.getSource(), "Next growth stage in " + Fmt.duration(ms) + ".");
							return Command.SINGLE_SUCCESS;
						})))
				.then(ClientCommands.literal("meme")
						.then(ClientCommands.literal("cat").executes(ctx -> {
							GemstoneMeme.onGemBroken(net.minecraft.world.item.Items.STAINED_GLASS.red());
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommands.literal("glossy").executes(ctx -> {
							GemstoneMeme.glossyTest();
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommands.literal("dye").executes(ctx -> {
							GemstoneMeme.onDye("Wild Strawberry Dye", net.minecraft.world.item.ItemStack.EMPTY);
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommands.literal("phoenix").executes(ctx -> {
							GemstoneMeme.onRare(at.tpollheimer.greenhousetool.meme.DropText.Rare.PHOENIX, net.minecraft.world.item.ItemStack.EMPTY);
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommands.literal("dragon").executes(ctx -> {
							GemstoneMeme.onRare(at.tpollheimer.greenhousetool.meme.DropText.Rare.ENDER_DRAGON, net.minecraft.world.item.ItemStack.EMPTY);
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommands.literal("daedalus").executes(ctx -> {
							GemstoneMeme.onRare(at.tpollheimer.greenhousetool.meme.DropText.Rare.DAEDALUS_STICK, net.minecraft.world.item.ItemStack.EMPTY);
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommands.literal("reload").executes(ctx -> {
							feedback(ctx.getSource(), "Meme files: " + GemstoneMeme.loadFiles() + ".");
							return Command.SINGLE_SUCCESS;
						})))
				.then(ClientCommands.literal("gear").executes(ctx -> {
					GearCheck.load();
					var lines = new java.util.ArrayList<>(GearCheck.gear());
					if (GearCheck.hoe() != null) lines.add(GearCheck.hoe());
					if (lines.isEmpty()) feedback(ctx.getSource(), "Gear check is off (Settings → Gear check).");
					for (GearCheck.Line l : lines) {
						String mark = switch (l.state()) {
							case OK -> "§a■ ";
							case BAD -> "§c■ ";
							case UNKNOWN -> "§8■ ";
						};
						feedback(ctx.getSource(), mark + "§7" + l.label() + (l.detail().isEmpty() ? "" : " §8– §f" + l.detail()));
					}
					return Command.SINGLE_SUCCESS;
				}))
				.then(ClientCommands.literal("accounts").executes(ctx -> open(new AccountsScreen(null))))
				.then(ClientCommands.literal("theme")
						.executes(ctx -> {
							StringBuilder sb = new StringBuilder("Themes: ");
							for (Theme t : Themes.all()) sb.append(t.id.equals(Themes.current().id) ? "§a" : "§7").append(t.id).append(" §8(").append(t.name).append(")§7  ");
							feedback(ctx.getSource(), sb.toString());
							return Command.SINGLE_SUCCESS;
						})
						.then(ClientCommands.argument("id", StringArgumentType.word())
								.suggests((ctx, b) -> SharedSuggestionProvider.suggest(Themes.all().stream().map(t -> t.id), b))
								.executes(ctx -> {
									String id = StringArgumentType.getString(ctx, "id");
									if (!Themes.select(id)) {
										feedback(ctx.getSource(), "§cNo theme called " + id + ". Run /" + name + " theme to list them.");
										return 0;
									}
									ModConfig.get().theme = id;
									ModConfig.save();
									feedback(ctx.getSource(), "Theme set to " + Themes.current().name + ".");
									return Command.SINGLE_SUCCESS;
								})))
				.then(ClientCommands.literal("every")
						.then(ClientCommands.argument("cycles", IntegerArgumentType.integer(1, 12)).executes(ctx -> {
							int every = IntegerArgumentType.getInteger(ctx, "cycles");
							int best = ModConfig.EVERY_VALUES[0];
							for (int v : ModConfig.EVERY_VALUES) if (Math.abs(v - every) < Math.abs(best - every)) best = v;
							ModConfig.get().every = best;
							ModConfig.save();
							feedback(ctx.getSource(), "Harvesting every " + best + " growth cycle" + (best == 1 ? "" : "s") + ".");
							return Command.SINGLE_SUCCESS;
						})))
				.then(ClientCommands.literal("cycle")
						.then(ClientCommands.argument("time", StringArgumentType.greedyString()).executes(ctx -> {
							long ms = Fmt.parseDuration(StringArgumentType.getString(ctx, "time"));
							if (ms < 600_000 || ms > 36_000_000) {
								feedback(ctx.getSource(), "§cUse a time like 1h 44m 20s (the Next Stage timer right after a stage ticks), or minutes like 104.3.");
								return 0;
							}
							ModConfig.get().cycleMinutes = ms / 60_000.0;
							ModConfig.save();
							feedback(ctx.getSource(), "Growth cycle set to " + Fmt.duration(ms) + ".");
							return Command.SINGLE_SUCCESS;
						})))
				.then(ClientCommands.literal("hud")
						.executes(ctx -> open(new HudEditScreen()))
						.then(ClientCommands.literal("on").executes(ctx -> setHud(ctx.getSource(), true)))
						.then(ClientCommands.literal("off").executes(ctx -> setHud(ctx.getSource(), false)))
						.then(ClientCommands.argument("x", IntegerArgumentType.integer(0, 4000))
								.then(ClientCommands.argument("y", IntegerArgumentType.integer(0, 4000)).executes(ctx -> {
									ModConfig.get().hudX = IntegerArgumentType.getInteger(ctx, "x");
									ModConfig.get().hudY = IntegerArgumentType.getInteger(ctx, "y");
									ModConfig.save();
									feedback(ctx.getSource(), "HUD moved.");
									return Command.SINGLE_SUCCESS;
								}))))
				.then(ClientCommands.literal("reset")
						.executes(ctx -> {
							feedback(ctx.getSource(), "§eThis deletes your whole harvest history. Run §f/" + name + " reset confirm§e to do it.");
							return Command.SINGLE_SUCCESS;
						})
						.then(ClientCommands.literal("confirm").executes(ctx -> {
							TrackerData.reset();
							feedback(ctx.getSource(), "Harvest history deleted.");
							return Command.SINGLE_SUCCESS;
						})));
	}

	/** A command closes the chat screen right after it runs, so screens open on the next tick. */
	private static final java.util.Map<Runnable, BooleanSupplier> HOLOGRAM_ACTIONS = new java.util.LinkedHashMap<>();

	private static void hologramKey(String name, int defaultKey, Runnable action) {
		Platform.Key key = Platform.registerNamedKey(NAMESPACE, "key.greenhouse_tool." + name, defaultKey);
		KEYS.put(name, key);
		HOLOGRAM_ACTIONS.put(action, key.pressed());
	}

	/** The key bound to one of the mod's keybinds (as Controls shows it), or "" when unbound. */
	public static String keyName(String name) {
		Platform.Key key = KEYS.get(name);
		return key == null ? "" : key.name().get();
	}

	private static void feedback(FabricClientCommandSource source, String text) {
		source.sendFeedback(Component.literal("[Greenhouse Tool] ").withStyle(ChatFormatting.DARK_GREEN).append(Component.literal(text).withStyle(ChatFormatting.GRAY)));
	}

	private static int flowMove(FabricClientCommandSource source, int direction) {
		if (!at.tpollheimer.greenhousetool.flow.FlowFollow.move(direction))
			feedback(source, "This plot isn't following a flow: track one in /ght, stand on the plot, and give it a moment.");
		return Command.SINGLE_SUCCESS;
	}

	private static int open(Screen screen) {
		pendingScreen = screen;
		return Command.SINGLE_SUCCESS;
	}

	private static int setHud(FabricClientCommandSource source, boolean on) {
		ModConfig.get().hudEnabled = on;
		ModConfig.save();
		feedback(source, "HUD " + (on ? "on" : "off") + ".");
		return Command.SINGLE_SUCCESS;
	}

	private static void feedback(FabricClientCommandSource source, String text) {
		source.sendFeedback(Component.literal("[Greenhouse Tool] ").withStyle(ChatFormatting.DARK_GREEN).append(Component.literal(text).withStyle(ChatFormatting.GRAY)));
	}

	public static Path configDir() {
		return FabricLoader.getInstance().getConfigDir().resolve(MOD_ID);
	}

	public static boolean isSkyblockerLoaded() {
		if (skyblockerLoaded == null) skyblockerLoaded = FabricLoader.getInstance().isModLoaded("skyblocker");
		return skyblockerLoaded;
	}

	public static String version() {
		return FabricLoader.getInstance().getModContainer(MOD_ID).map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("dev");
	}

	/** Everything that's kept on disk, now (leaving a server, quitting). */
	private static void saveEverything(boolean leaving) {
		try {
			if (isSkyblockerLoaded() && leaving) at.tpollheimer.greenhousetool.plants.ProfileData.onDisconnect();
			at.tpollheimer.greenhousetool.tracker.TrackerData.save();
			ModConfig.save();
		} catch (Throwable t) {
			LOGGER.warn("Couldn't save on leaving: {}", t.toString());
		}
	}
}
