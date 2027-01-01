package at.tpollheimer.greenhousetool.gear;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.google.gson.JsonParser;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import at.tpollheimer.greenhousetool.GreenhouseTool;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.config.ModConfig;
import at.tpollheimer.greenhousetool.integration.SkyblockerBridge;
import at.tpollheimer.greenhousetool.plants.PlantTimers;

/**
 * Checks the farming setup while you're in the Garden: pet, armor, equipment, and (while holding a farming tool)
 * whether it's the best one for the mutation you're looking at.
 */
public final class GearCheck {
	public enum State { OK, BAD, UNKNOWN }

	/** One line of the check. */
	public record Line(String label, String detail, State state) {
	}

	private static GearRules rules = new GearRules();
	private static List<Line> gear = List.of();
	private static Line hoe;
	private static boolean wasInGarden;
	private static long announceAt;
	private static int tick;
	private static boolean frozen;

	private GearCheck() {
	}

	public static Path userFile() {
		return GreenhouseTool.configDir().resolve("gear.json");
	}

	/** Uses config/greenhouse-tool/gear.json if you made one, otherwise the rules that come with the mod. */
	public static void load() {
		Path user = userFile();
		try {
			if (Files.exists(user)) {
				try (Reader r = Files.newBufferedReader(user, StandardCharsets.UTF_8)) {
					rules = GearRules.parse(JsonParser.parseReader(r).getAsJsonObject());
					rules.addMissingCrops(bundled());
					return;
				}
			}
		} catch (Exception e) {
			GreenhouseTool.LOGGER.warn("Couldn't read {}, using the built-in gear rules", user, e);
		}
		rules = bundled();
	}

	public static GearRules bundled() {
		try (InputStream in = GearCheck.class.getResourceAsStream("/greenhouse-tool/gear.json")) {
			return GearRules.parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
		} catch (Exception e) {
			GreenhouseTool.LOGGER.error("Built-in gear rules missing", e);
			return new GearRules();
		}
	}

	/** Writes the built-in rules to config/greenhouse-tool/gear.json (if it isn't there yet) so you can edit them. */
	public static Path exportDefaults() throws java.io.IOException {
		Path user = userFile();
		if (!Files.exists(user)) {
			try (InputStream in = GearCheck.class.getResourceAsStream("/greenhouse-tool/gear.json")) {
				Files.createDirectories(user.getParent());
				Files.copy(in, user);
			}
		}
		return user;
	}

	public static GearRules rules() {
		return rules;
	}

	/** Pet, armor, equipment and cloak, as of the last tick. */
	public static List<Line> gear() {
		return gear;
	}

	/** The hoe line while holding a farming tool, else null. */
	public static Line hoe() {
		return hoe;
	}

	public static boolean allGood() {
		for (Line l : gear) if (l.state != State.OK) return false;
		return hoe == null || hoe.state != State.BAD;
	}

	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		ModConfig cfg = ModConfig.get();
		if (mc.player == null || !cfg.gearCheck) {
			gear = List.of();
			hoe = null;
			wasInGarden = false;
			return;
		}
		boolean inGarden = SkyblockerBridge.isInGarden();
		if (inGarden && !wasInGarden) announceAt = System.currentTimeMillis() + 5000; // give pet/equipment data a moment
		wasInGarden = inGarden;
		if (++tick % 5 != 0 || frozen) return;

		gear = checkGear(mc.player);
		hoe = cfg.hoeCheck ? checkHoe(mc) : null;

		if (announceAt > 0 && System.currentTimeMillis() >= announceAt) {
			announceAt = 0;
			if (inGarden && cfg.gearChatWarning) announce();
		}
	}

	private static List<Line> checkGear(Player player) {
		List<Line> out = new ArrayList<>();
		// Pet
		String pet = PetTracker.current();
		if (pet == null) {
			out.add(new Line(rules.pet, "summon it once", State.UNKNOWN));
		} else if (pet.equals(PetTracker.NONE)) {
			out.add(new Line(rules.pet, "no pet out", State.BAD));
		} else {
			boolean ok = GearRules.norm(pet).equals(GearRules.norm(rules.pet));
			if (ok) out.add(new Line(rules.pet, "", State.OK));
			else if (PetTracker.onlyGuessing()) out.add(new Line(rules.pet, "resummon your pet to check", State.UNKNOWN));
			else out.add(new Line(rules.pet, "using " + prettyType(pet), State.BAD));
		}
		// Armor
		int armor = 0;
		for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
			if (player.getItemBySlot(slot).getHoverName().getString().contains(rules.armorName)) armor++;
		}
		out.add(new Line(rules.armorName + " armor", armor + "/" + rules.armorPieces, armor >= rules.armorPieces ? State.OK : State.BAD));
		// Equipment: necklace, cloak, belt, gloves
		ItemStack[] eq = SkyblockerBridge.equipment();
		boolean seen = false;
		for (ItemStack s : eq) seen |= !s.isEmpty();
		if (!seen) {
			out.add(new Line(rules.equipmentReforge + " equipment", "open /equipment once", State.UNKNOWN));
			out.add(new Line(rules.cloak, "open /equipment once", State.UNKNOWN));
		} else {
			int rooted = 0;
			for (int i = 0; i < eq.length; i++) {
				if (i != 1 && eq[i].getHoverName().getString().contains(rules.equipmentReforge)) rooted++;
			}
			out.add(new Line(rules.equipmentReforge + " equipment", rooted + "/" + rules.equipmentPieces, rooted >= rules.equipmentPieces ? State.OK : State.BAD));
			String cloak = eq.length > 1 ? eq[1].getHoverName().getString() : "";
			boolean ok = cloak.contains(rules.cloak);
			out.add(new Line(rules.cloak, ok ? "" : eq[1].isEmpty() ? "no cloak" : "using " + stripReforge(cloak), ok ? State.OK : State.BAD));
		}
		return out;
	}

	private static Line checkHoe(Minecraft mc) {
		ItemStack held = mc.player.getMainHandItem();
		if (held.isEmpty()) return null;
		String id = SkyblockerBridge.itemId(held);
		String name = held.getHoverName().getString();
		GearRules.Hoe tool = rules.hoeFor(id, name);
		if (tool == null) return null;
		String mutation = lookedAtPlant(mc);
		if (mutation == null) return new Line(tool.name(), "look at a plant", State.UNKNOWN);
		GearRules.Best best = rules.bestFor(mutation);
		if (best == null) return new Line(mutation, "no best tool listed", State.UNKNOWN);
		if (!best.hoe().equals(tool)) return new Line(mutation, "use " + best.hoe().name() + turboText(best.turbo()), State.BAD);
		Set<String> ench = SkyblockerBridge.enchantments(held);
		List<String> missing = new ArrayList<>();
		for (String t : best.turbo()) if (!ench.contains(t)) missing.add(GearRules.turboLabel(t));
		if (!missing.isEmpty()) return new Line(mutation, "missing " + String.join(", ", missing), State.BAD);
		return new Line(mutation, tool.name(), State.OK);
	}

	/** For the break protection: the right tool for this plant if it's in your inventory but not in your hand, else null. */
	public static String rightToolYouHave(String plant) {
		Player player = Minecraft.getInstance().player;
		if (player == null || rules.bestFor(plant) == null) return null;
		GearRules.Hoe held = toolOf(player.getMainHandItem());
		if (rules.bestFor(plant).hoe().equals(held)) return null;
		Set<GearRules.Hoe> withYou = new java.util.HashSet<>();
		for (int i = 0; i < 36; i++) {
			GearRules.Hoe h = toolOf(player.getInventory().getItem(i));
			if (h != null) withYou.add(h);
		}
		GearRules.Hoe right = rules.shouldHold(plant, held, withYou);
		return right == null ? null : right.name();
	}

	private static GearRules.Hoe toolOf(ItemStack stack) {
		return stack.isEmpty() ? null : rules.hoeFor(SkyblockerBridge.itemId(stack), stack.getHoverName().getString());
	}

	private static String turboText(List<String> turbo) {
		if (turbo.isEmpty()) return "";
		List<String> labels = new ArrayList<>();
		for (String t : turbo) labels.add(GearRules.turboLabel(t));
		return " (" + String.join(", ", labels) + ")";
	}

	/** The mutation or normal crop under the crosshair, or null. */
	private static String lookedAtPlant(Minecraft mc) {
		HitResult hit = mc.hitResult;
		if (hit == null || hit.getType() == HitResult.Type.MISS || mc.level == null) return null;
		// In a greenhouse: what the mod read in that cell, so a crop next to a mutation isn't taken for it
		String crop = null;
		if (hit instanceof BlockHitResult b) crop = PlantTimers.cropAt(b.getBlockPos().getX(), b.getBlockPos().getZ());
		else if (hit instanceof EntityHitResult e) crop = PlantTimers.cropAt((int) Math.floor(e.getEntity().getX()), (int) Math.floor(e.getEntity().getZ()));
		if ("DevourerRoots".equals(crop)) return "Devourer";
		if (crop != null) return crop;
		// A crop anywhere else (a normal farm)
		if (hit instanceof BlockHitResult b) crop = GearRules.cropOfBlock(BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(b.getBlockPos()).getBlock()).getPath());
		return crop != null ? crop : lookedAtMutation(mc);
	}

	/** The mutation under the crosshair: the closest crop armor stand to where you're looking. */
	private static String lookedAtMutation(Minecraft mc) {
		HitResult hit = mc.hitResult;
		if (hit == null || hit.getType() == HitResult.Type.MISS || mc.level == null) return null;
		Vec3 p = hit.getLocation();
		AABB box = new AABB(p.x - 1.6, p.y - 3, p.z - 1.6, p.x + 1.6, p.y + 4, p.z + 1.6);
		String best = null;
		double bestDist = Double.MAX_VALUE;
		for (Entity e : mc.level.getEntities((Entity) null, box)) {
			if (!(e instanceof ArmorStand stand)) continue;
			ItemStack head = stand.getItemBySlot(EquipmentSlot.HEAD);
			if (head.isEmpty()) continue;
			String crop = SkyblockerBridge.greenhouseCrop(head);
			if (crop == null) continue;
			double dx = e.getX() - p.x, dz = e.getZ() - p.z, d = dx * dx + dz * dz;
			if (d < bestDist) {
				bestDist = d;
				best = crop;
			}
		}
		return best;
	}

	private static void announce() {
		List<Line> bad = new ArrayList<>();
		for (Line l : gear) if (l.state != State.OK) bad.add(l);
		if (bad.isEmpty()) return;
		MutableComponent msg = Component.literal("[Greenhouse Tool] ").withStyle(ChatFormatting.DARK_GREEN)
				.append(Component.literal("Gear check: ").withStyle(ChatFormatting.GRAY));
		for (int i = 0; i < bad.size(); i++) {
			Line l = bad.get(i);
			if (i > 0) msg.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY));
			msg.append(Component.literal(l.label).withStyle(l.state == State.BAD ? ChatFormatting.RED : ChatFormatting.YELLOW));
			if (!l.detail.isEmpty()) msg.append(Component.literal(" (" + l.detail + ")").withStyle(ChatFormatting.GRAY));
		}
		Platform.message(msg);
	}

	private static String prettyType(String type) {
		StringBuilder b = new StringBuilder();
		for (String w : type.toLowerCase(Locale.ROOT).split("[_ ]")) {
			if (w.isEmpty()) continue;
			if (!b.isEmpty()) b.append(' ');
			b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
		}
		return b.toString();
	}

	private static String stripReforge(String name) {
		return name.length() > 24 ? name.substring(0, 24) + "…" : name;
	}

	/** For the in-game test: fixed lines, without a SkyBlock server. */
	public static void setForTest(List<Line> gearLines, Line hoeLine) {
		gear = gearLines;
		hoe = hoeLine;
		frozen = true;
	}
}
