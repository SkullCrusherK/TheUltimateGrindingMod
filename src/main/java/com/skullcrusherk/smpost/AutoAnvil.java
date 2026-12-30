package com.skullcrusherk.smpost;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A panel next to the anvil that puts the books in your inventory on a tool or armor piece, in the cheapest
 * order. It makes the same clicks a player would, and checks the anvil's price before every one.
 */
public class AutoAnvil {
	static final int COLOR = 0xFF9DB8D9;
	private static final int RESULT = 2;
	private static final int FIRST_SLOT = 3;
	/** Which enchantment to start with when two can't go together. */
	private static final List<String> FAVORITES = List.of("sharpness", "protection", "fortune", "mending", "depth_strider", "loyalty", "density", "multishot");

	/** What to do when books could combine into a higher level. Some servers limit levels for PvP. */
	public enum Combine {
		ASK("Ask", "Asks you each time"),
		ALWAYS("Always", "Always makes the highest level"),
		NEVER("Never", "Two Protection III books stay at Protection III");

		final String label;
		final String about;

		Combine(String label, String about) {
			this.label = label;
			this.about = about;
		}
	}

	/** Everything worked out for one way of doing it. */
	private record Option(List<Offer> offers, Set<Integer> chosen, List<Offer> leftOut, AnvilPlan.Node plan, List<Integer> planBooks) { }

	private enum Phase { IDLE, CLEARING, PLACING, CHECKING, TAKEN }

	/** Something on the list: an enchantment the books can add or raise. */
	private record Offer(int index, String id, String label, int level) { }

	private static Screen screen;
	private static AnvilMenu menu;
	private static final List<AbstractWidget> widgets = new ArrayList<>();
	private static int seen;
	private static boolean dirty;

	// What's in the inventory.
	private static List<Integer> gear = List.of();
	private static int gearSlot = -1;
	private static boolean wasInAnvil;
	private static List<Holder<Enchantment>> enchantments = List.of();
	private static List<Integer> bookSlots = List.of();
	private static List<Offer> offers = List.of();
	private static Set<Integer> chosen = new HashSet<>();
	private static AnvilPlan.Rules rules;
	private static AnvilPlan.Node plan;
	private static List<Integer> planBooks = List.of();

	/** Enchantments that had to be left out because the anvil would refuse the price. */
	private static List<Offer> leftOut = List.of();

	/** Levels that only come from combining, when the player should be asked about them. */
	private static List<Offer> raised = List.of();
	/** The other choice when asking: nothing goes above the level it already has on a book. Null when not asking. */
	private static Option lower;
	private static boolean asking;
	/** True to combine to max, false not to, or null if the player hasn't said. */
	private static Boolean answer;

	/** The anvil that's open. Null if it isn't a real block, like one from a command. */
	private static BlockPos anvilPos;
	private static BlockPos lastUsed;
	private static long lastUsedAt;
	private static int damageLeft;

	private static final String FORTUNE = "minecraft:fortune";
	private static final String SILK_TOUCH = "minecraft:silk_touch";
	/** What to use when there are books for both. */
	private static boolean wantSilkTouch;

	private static Phase phase = Phase.IDLE;
	private static List<AnvilPlan.Node> steps = List.of();
	private static final Map<AnvilPlan.Node, Integer> places = new IdentityHashMap<>();
	private static ItemStack wantedGear = ItemStack.EMPTY;
	private static int step;
	private static int waited;

	public static boolean isRunning() {
		return phase != Phase.IDLE;
	}

	/** The player right-clicked a block that may be about to open. */
	public static void onUse(Minecraft mc, BlockPos pos) {
		if (mc.level == null || !mc.level.getBlockState(pos).is(BlockTags.ANVIL)) return;
		lastUsed = pos.immutable();
		lastUsedAt = mc.level.getGameTime();
	}

	/** How many more times the open anvil can get damaged, counting the one that breaks it. 0 if we can't tell. */
	private static int readDamage(Minecraft mc) {
		if (anvilPos == null || !mc.level.getBlockState(anvilPos).is(BlockTags.ANVIL)) anvilPos = nearestAnvil(mc);
		if (anvilPos == null) return 0;
		BlockState state = mc.level.getBlockState(anvilPos);
		return state.is(Blocks.ANVIL) ? 3 : state.is(Blocks.CHIPPED_ANVIL) ? 2 : state.is(Blocks.DAMAGED_ANVIL) ? 1 : 0;
	}

	/** In case we didn't see which anvil was clicked. */
	private static BlockPos nearestAnvil(Minecraft mc) {
		BlockPos center = mc.player.blockPosition();
		BlockPos best = null;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-5, -4, -5), center.offset(5, 6, 5))) {
			if (!mc.level.getBlockState(pos).is(BlockTags.ANVIL)) continue;
			if (best == null || pos.distToCenterSqr(mc.player.getEyePosition()) < best.distToCenterSqr(mc.player.getEyePosition())) best = pos.immutable();
		}
		return best;
	}

	/** Called whenever a screen opens or changes size. */
	public static void attach(Screen opened) {
		if (!Config.get().autoAnvil || !(opened instanceof AnvilScreen anvil)) return;
		if (menu != anvil.getMenu()) {
			reset();
			menu = anvil.getMenu();
			Minecraft mc = Minecraft.getInstance();
			anvilPos = lastUsed != null && mc.level.getGameTime() - lastUsedAt <= 60 ? lastUsed : null;
		}
		screen = opened;
		widgets.clear();
		dirty = true;
	}

	public static void reset() {
		screen = null;
		menu = null;
		widgets.clear();
		seen = 0;
		gearSlot = -1;
		wasInAnvil = false;
		anvilPos = null;
		finish();
	}

	private static void finish() {
		phase = Phase.IDLE;
		steps = List.of();
		places.clear();
		wantedGear = ItemStack.EMPTY;
		asking = false;
		answer = null;
		dirty = true;
	}

	private static void stop(Minecraft mc, String why) {
		finish();
		SMPost.say(mc, why);
		if (!mc.isWindowActive()) GLFW.glfwRequestWindowAttention(mc.getWindow().handle());
	}

	public static void tick(Minecraft mc) {
		if (menu == null) return;
		if (mc.player.containerMenu != menu) {
			// The last use can break it too, but by then everything is finished.
			if (phase == Phase.TAKEN && step == steps.size() - 1) done(mc);
			else if (isRunning()) stop(mc, "Combining stopped: the anvil broke or was closed. Open another one to finish.");
			reset();
			return;
		}
		if (isRunning()) {
			if (!SMPost.onHold(mc)) run(mc);
		} else {
			int now = mc.player.experienceLevel;
			for (int slot = 0; slot < menu.slots.size(); slot++) {
				if (slot != RESULT) now = now * 31 + ItemStack.hashItemAndComponents(menu.getSlot(slot).getItem());
			}
			int damage = readDamage(mc);
			if (damage != damageLeft) dirty = true;
			damageLeft = damage;
			if (now != seen || dirty) {
				if (now != seen) asking = false;
				seen = now;
				scan(mc);
				dirty = true;
			}
		}
		if (dirty) {
			dirty = false;
			rebuild(mc);
		}
	}

	// Reading the inventory

	private static ItemStack at(int slot) {
		return menu.getSlot(slot).getItem();
	}

	private static ItemEnchantments enchantmentsOn(ItemStack stack) {
		return stack.getOrDefault(stack.is(Items.ENCHANTED_BOOK) ? DataComponents.STORED_ENCHANTMENTS : DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
	}

	private static boolean usableBook(ItemStack stack) {
		if (!stack.is(Items.ENCHANTED_BOOK) || enchantmentsOn(stack).isEmpty()) return false;
		return enchantmentsOn(stack).keySet().stream().noneMatch(enchantment -> enchantment.is(EnchantmentTags.CURSE));
	}

	private static void scan(Minecraft mc) {
		List<Integer> books = new ArrayList<>();
		for (int slot = 0; slot < menu.slots.size(); slot++) {
			if (slot != RESULT && usableBook(at(slot))) books.add(slot);
		}
		List<Integer> found = new ArrayList<>();
		for (int slot = 0; slot < menu.slots.size(); slot++) {
			ItemStack stack = at(slot);
			if (slot == RESULT || stack.isEmpty() || stack.getMaxStackSize() > 1 || stack.is(Items.ENCHANTED_BOOK)) continue;
			if (improvable(stack, books)) found.add(slot);
		}
		gear = found;

		int held = FIRST_SLOT + 27 + mc.player.getInventory().getSelectedSlot();
		// Putting something in the anvil picks it, but the player can still pick another one after that.
		boolean inAnvil = gear.contains(0);
		if (inAnvil && !wasInAnvil) gearSlot = 0;
		else if (!gear.contains(gearSlot)) gearSlot = gear.contains(held) ? held : gear.isEmpty() ? -1 : gear.getFirst();
		wasInAnvil = inAnvil;
		makePlan(books);
	}

	private static boolean improvable(ItemStack stack, List<Integer> books) {
		ItemEnchantments has = enchantmentsOn(stack);
		for (int slot : books) {
			for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchantmentsOn(at(slot)).entrySet()) {
				Holder<Enchantment> enchantment = entry.getKey();
				if (!enchantment.value().canEnchant(stack)) continue;
				int level = has.getLevel(enchantment);
				if (entry.getIntValue() < level || level >= enchantment.value().getMaxLevel()) continue;
				if (has.keySet().stream().allMatch(other -> other.equals(enchantment) || Enchantment.areCompatible(other, enchantment))) return true;
			}
		}
		return false;
	}

	private static AnvilPlan.Piece piece(ItemStack stack) {
		int[] levels = new int[enchantments.size()];
		for (int i = 0; i < levels.length; i++) levels[i] = enchantmentsOn(stack).getLevel(enchantments.get(i));
		return new AnvilPlan.Piece(levels, stack.getOrDefault(DataComponents.REPAIR_COST, 0));
	}

	private static void makePlan(List<Integer> allBooks) {
		use(new Option(List.of(), new HashSet<>(), List.of(), null, List.of()));
		raised = List.of();
		lower = null;
		if (gearSlot < 0) return;
		ItemStack item = at(gearSlot);

		// Only the books with something for this item.
		bookSlots = allBooks.stream().filter(slot -> enchantmentsOn(at(slot)).keySet().stream().anyMatch(e -> e.value().canEnchant(item))).toList();
		Set<Holder<Enchantment>> all = new HashSet<>(enchantmentsOn(item).keySet());
		for (int slot : bookSlots) all.addAll(enchantmentsOn(at(slot)).keySet());
		enchantments = all.stream().sorted(Comparator.comparing(e -> e.value().description().getString())).toList();

		int count = enchantments.size();
		rules = new AnvilPlan.Rules(new int[count], new int[count], new boolean[count], new boolean[count][count]);
		for (int i = 0; i < count; i++) {
			Holder<Enchantment> enchantment = enchantments.get(i);
			rules.max()[i] = enchantment.value().getMaxLevel();
			rules.cost()[i] = Math.max(1, enchantment.value().getAnvilCost() / 2);
			rules.fits()[i] = enchantment.value().canEnchant(item);
			for (int j = 0; j < count; j++) rules.clash()[i][j] = i != j && !Enchantment.areCompatible(enchantment, enchantments.get(j));
		}

		AnvilPlan.Piece base = piece(item);
		List<AnvilPlan.Piece> books = bookSlots.stream().map(slot -> piece(at(slot))).toList();
		Combine mode = Config.get().anvilCombine;
		if (answer != null) mode = answer ? Combine.ALWAYS : Combine.NEVER;
		Option low = mode == Combine.ALWAYS ? null : solve(base, books, false);
		if (mode == Combine.NEVER) {
			use(low);
			return;
		}
		Option high = solve(base, books, true);
		use(high);
		if (low == null) return;
		raised = high.offers.stream().filter(offer -> high.chosen.contains(offer.index) && offer.level > AnvilPlan.highest(base, books, offer.index)).toList();
		if (high.plan == null) use(low);
		else if (!raised.isEmpty()) lower = low;
	}

	private static void use(Option option) {
		offers = option.offers;
		chosen = option.chosen;
		leftOut = option.leftOut;
		plan = option.plan;
		planBooks = option.planBooks;
	}

	/** Work out what to put on and the cheapest way to do it, with or without combining books into higher levels. */
	private static Option solve(AnvilPlan.Piece base, List<AnvilPlan.Piece> books, boolean combine) {
		int count = enchantments.size();
		int[] most = new int[count];
		List<Offer> list = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			most[i] = combine || !rules.fits()[i] ? Integer.MAX_VALUE : AnvilPlan.highest(base, books, i);
			if (!rules.fits()[i]) continue;
			boolean blocked = false;
			for (int j = 0; j < count; j++) blocked |= base.levels()[j] > 0 && rules.clash()[i][j];
			int level = combine ? AnvilPlan.reachable(rules, base, books, i) : Math.min(most[i], rules.max()[i]);
			if (blocked || level <= base.levels()[i]) continue;
			list.add(new Offer(i, enchantments.get(i).getRegisteredName(), Enchantment.getFullname(enchantments.get(i), level).getString(), level));
		}
		offers = list;
		chosen = new HashSet<>();

		List<Offer> order = new ArrayList<>(list.stream().sorted(Comparator.comparingInt(AutoAnvil::priority)).toList());
		for (Offer offer : List.copyOf(order)) {
			if (clashes(offer)) {
				order.remove(offer);
				continue;
			}
			chosen.add(offer.index);
		}
		// Everything goes on if it can. If the anvil would refuse, leave out as little as possible.
		List<Offer> dropped = new ArrayList<>();
		while (!tryPlan(base, books, most) && !order.isEmpty()) {
			Offer without = null;
			for (Offer offer : order.reversed()) {
				chosen.remove(offer.index);
				if (tryPlan(base, books, most)) {
					without = offer;
					break;
				}
				chosen.add(offer.index);
			}
			boolean solved = without != null;
			if (!solved) without = order.getLast();
			chosen.remove(without.index);
			order.remove(without);
			dropped.add(without);
			if (solved) break;
		}
		return new Option(list, chosen, dropped, plan, planBooks);
	}

	private static boolean tryPlan(AnvilPlan.Piece base, List<AnvilPlan.Piece> books, int[] most) {
		plan = null;
		if (chosen.isEmpty()) return false;
		planBooks = AnvilPlan.pick(base, books, goal(base));
		plan = AnvilPlan.cheapest(rules, base, planBooks.stream().map(books::get).toList(), goal(base), most);
		return plan != null;
	}

	private static int priority(Offer offer) {
		if (wantSilkTouch && offer.id.equals(SILK_TOUCH)) return -1;
		int favorite = FAVORITES.indexOf(offer.id.substring(offer.id.indexOf(':') + 1));
		return favorite < 0 ? FAVORITES.size() : favorite;
	}

	private static boolean clashes(Offer offer) {
		return offers.stream().anyMatch(other -> chosen.contains(other.index) && rules.clash()[offer.index][other.index]);
	}

	/** Whether there are books for both Fortune and Silk Touch, so the player gets to choose. */
	private static boolean canChoose() {
		return offers.stream().anyMatch(offer -> offer.id.equals(FORTUNE)) && offers.stream().anyMatch(offer -> offer.id.equals(SILK_TOUCH));
	}

	private static int[] goal(AnvilPlan.Piece base) {
		int[] goal = base.levels().clone();
		for (Offer offer : offers) {
			if (chosen.contains(offer.index)) goal[offer.index] = offer.level;
		}
		return goal;
	}

	// Doing it

	private static void press(Minecraft mc) {
		if (lower == null) {
			start(mc);
			return;
		}
		asking = true;
		dirty = true;
	}

	private static void answer(Minecraft mc, boolean combine) {
		answer = combine;
		start(mc);
	}

	private static void start(Minecraft mc) {
		if (!menu.getCarried().isEmpty()) {
			SMPost.say(mc, "Put down the item you're holding first.");
			finish();
			return;
		}
		asking = false;
		wantedGear = at(gearSlot).copy();
		for (int slot = 0; slot < RESULT; slot++) {
			if (!at(slot).isEmpty()) click(mc, slot, ContainerInput.QUICK_MOVE);
		}
		waited = 0;
		phase = Phase.CLEARING;
		dirty = true;
	}

	private static void run(Minecraft mc) {
		waited++;
		switch (phase) {
			case CLEARING -> {
				if (waited < 3) return;
				if (!at(0).isEmpty() || !at(1).isEmpty()) {
					stop(mc, "Combining stopped: make room in your inventory first.");
					return;
				}
				begin(mc);
			}
			case PLACING -> {
				AnvilPlan.Node node = steps.get(step);
				click(mc, places.get(node.left()), ContainerInput.PICKUP);
				click(mc, 0, ContainerInput.PICKUP);
				click(mc, places.get(node.right()), ContainerInput.PICKUP);
				click(mc, 1, ContainerInput.PICKUP);
				waited = 0;
				phase = Phase.CHECKING;
			}
			case CHECKING -> {
				// Give the server time to answer on the first one. If that goes well, the rest can go quickly.
				if (step == 0 && waited < 6) return;
				AnvilPlan.Node node = steps.get(step);
				if (!matches(at(RESULT), node) || menu.getCost() != node.cost()) {
					if (waited > 40) stop(mc, "Combining stopped: this anvil's price or result isn't what it should be.");
					return;
				}
				if (!mc.player.hasInfiniteMaterials() && mc.player.experienceLevel < node.cost()) {
					stop(mc, "Combining stopped: not enough levels.");
					return;
				}
				// The first piece's old spot is free now.
				int spot = places.get(node.left());
				click(mc, RESULT, ContainerInput.PICKUP);
				click(mc, spot, ContainerInput.PICKUP);
				places.put(node, spot);
				waited = 0;
				phase = Phase.TAKEN;
			}
			case TAKEN -> {
				if (step == 0 && waited < 8) return;
				AnvilPlan.Node node = steps.get(step);
				if (!matches(at(places.get(node)), node)) {
					if (waited > 40) stop(mc, "Combining stopped: the anvil didn't work. Is it in a claim?");
					return;
				}
				dirty = true;
				if (++step < steps.size()) {
					phase = Phase.PLACING;
					run(mc);
					return;
				}
				done(mc);
			}
			default -> { }
		}
	}

	private static void done(Minecraft mc) {
		mc.player.playSound(SoundEvents.PLAYER_LEVELUP, 1.0F, 1.0F);
		stop(mc, "Done! " + wantedGear.getHoverName().getString() + " finished for " + steps.getLast().total() + " levels.");
	}

	/** The inputs are empty now, so find everything again and work out the final order. */
	private static void begin(Minecraft mc) {
		List<Integer> books = new ArrayList<>();
		gearSlot = -1;
		for (int slot = FIRST_SLOT; slot < menu.slots.size(); slot++) {
			if (usableBook(at(slot))) books.add(slot);
			else if (gearSlot < 0 && ItemStack.isSameItemSameComponents(at(slot), wantedGear)) gearSlot = slot;
		}
		makePlan(books);
		if (plan == null) {
			stop(mc, "Combining stopped: the item or books moved.");
			return;
		}
		steps = plan.steps();
		places.clear();
		for (AnvilPlan.Node node : steps) {
			for (AnvilPlan.Node part : List.of(node.left(), node.right())) {
				if (part.isLeaf()) places.put(part, part.id() < 0 ? gearSlot : bookSlots.get(planBooks.get(part.id())));
			}
		}
		step = 0;
		phase = Phase.PLACING;
	}

	private static boolean matches(ItemStack stack, AnvilPlan.Node node) {
		if (stack.isEmpty()) return false;
		ItemEnchantments has = enchantmentsOn(stack);
		for (int i = 0; i < enchantments.size(); i++) {
			if (has.getLevel(enchantments.get(i)) != node.levels()[i]) return false;
		}
		return true;
	}

	private static void click(Minecraft mc, int slot, ContainerInput type) {
		mc.gameMode.handleContainerInput(menu.containerId, slot, 0, type, mc.player);
	}

	// The panel

	private static void rebuild(Minecraft mc) {
		if (screen == null || mc.gui.screen() != screen) return;
		List<AbstractWidget> buttons = Screens.getWidgets(screen);
		buttons.removeAll(widgets);
		widgets.clear();

		int x = (screen.width + 176) / 2 + 6;
		int width = Math.min(150, screen.width - x - 4);
		if (width < 70) return;
		int inside = width - 12;
		boolean running = isRunning();

		List<FormattedCharSequence> text = new ArrayList<>();
		List<Integer> colors = new ArrayList<>();
		int total = plan == null ? 0 : plan.total();
		boolean free = mc.player.hasInfiniteMaterials();
		int lowTotal = lower == null || lower.plan == null ? Integer.MAX_VALUE : lower.plan.total();
		boolean enough = free || mc.player.experienceLevel >= total;
		boolean enoughLow = lowTotal < Integer.MAX_VALUE && (free || mc.player.experienceLevel >= lowTotal);
		if (!running && !asking && damageLeft > 0) {
			// First, so it's easy to see.
			if (Config.get().anvilUses) line(mc, text, colors, inside, "Anvil: about " + Math.round(damageLeft / 0.12) + " uses left", 0xFFECECF1);
			// Breaking on the very last use doesn't matter.
			double risk = plan == null ? 0 : AnvilPlan.breakChance(damageLeft, plan.steps().size() - 1);
			if (risk >= 0.05) line(mc, text, colors, inside, "Warning: " + Math.round(risk * 100) + "% chance it breaks before this is done", risk >= 0.3 ? 0xFFFF7B72 : 0xFFFFD24A);
			if (free) line(mc, text, colors, inside, "Creative mode doesn't wear it out", 0xFFA9ABB7);
		}
		if (running) {
			line(mc, text, colors, inside, "Combining " + Math.min(step + 1, Math.max(1, steps.size())) + " of " + Math.max(1, steps.size()), COLOR);
		} else if (asking) {
			line(mc, text, colors, inside, "These books can combine into " + names(raised) + ". Combine them?", 0xFFFFFFFF);
		} else if (gear.isEmpty()) {
			line(mc, text, colors, inside, "Put a tool or armor and its enchanted books in your inventory.", 0xFFA9ABB7);
		} else if (plan == null && offers.isEmpty()) {
			line(mc, text, colors, inside, "Nothing to add without combining to a higher level.", 0xFFA9ABB7);
		} else if (plan == null) {
			line(mc, text, colors, inside, "This item is too expensive for the anvil.", 0xFFFF7B72);
		} else {
			line(mc, text, colors, inside, "Levels needed: " + total, 0xFFFFFFFF);
			if (lowTotal < Integer.MAX_VALUE) line(mc, text, colors, inside, "Or " + lowTotal + " without combining to max", 0xFFECECF1);
			if (!free) line(mc, text, colors, inside, "You have " + mc.player.experienceLevel, enough || enoughLow ? 0xFF7FDB9A : 0xFFFF7B72);
			line(mc, text, colors, inside, "Adds " + names(offers.stream().filter(offer -> chosen.contains(offer.index)).toList()), 0xFFA9ABB7);
			if (!leftOut.isEmpty()) line(mc, text, colors, inside, "Over the anvil's limit, so leaving out " + names(leftOut), 0xFFFFD24A);
		}
		// One button for each kind of gear, plus one for anything else here that has books, like a bow.
		int perRow = Math.max(1, (inside + 2) / 22);
		List<Integer> others = gear.stream().filter(slot -> GearType.of(at(slot)) == null).toList();
		int icons = running || asking ? 0 : GearType.values().length + others.size();
		int iconRows = (icons + perRow - 1) / perRow;
		boolean choice = !running && !asking && canChoose();
		boolean button = running || !gear.isEmpty();
		int height = 20 + iconRows * 22 + (choice ? 22 : 0) + 4 + text.size() * 10 + 4 + (asking ? 68 : button ? 24 : 0);
		int y = Math.max(8, Math.min((screen.height - 166) / 2, screen.height - 8 - height));
		Panel panel = new Panel(x, y, width, height, text, colors);
		widgets.add(panel);

		int line = y + 20;
		for (int i = 0; i < icons; i++) {
			int iconX = x + 6 + i % perRow * 22;
			int iconY = line + i / perRow * 22;
			GearType type = i < GearType.values().length ? GearType.values()[i] : null;
			List<Integer> slots = type == null ? List.of(others.get(i - GearType.values().length)) : gear.stream().filter(slot -> GearType.of(at(slot)) == type).toList();
			if (slots.isEmpty()) {
				boolean owned = menu.slots.stream().anyMatch(slot -> slot.index != RESULT && type.matches(slot.getItem()));
				widgets.add(new IconButton(iconX, iconY, 20, 20, new ItemStack(type.icon), owned ? "No books for your " + type.label() : "No " + type.label() + " in your inventory", () -> { }).dimmed());
				continue;
			}
			int current = slots.indexOf(gearSlot);
			if (current >= 0) {
				panel.outlineX = iconX;
				panel.outlineY = iconY;
			}
			ItemStack shown = at(slots.get(Math.max(0, current)));
			int next = slots.get((current + 1) % slots.size());
			widgets.add(new IconButton(iconX, iconY, 20, 20, shown, shown.getHoverName().getString() + (slots.size() > 1 ? " (click to switch between " + slots.size() + ")" : ""), () -> {
				gearSlot = next;
				dirty = true;
			}));
		}
		line += iconRows * 22;
		if (choice) {
			int half = (inside - 4) / 2;
			FlatButton fortune = new FlatButton(x + 6, line + 1, half, 18, "Fortune", () -> chooseSilkTouch(false));
			FlatButton silkTouch = new FlatButton(x + 10 + half, line + 1, half, 18, "Silk Touch", () -> chooseSilkTouch(true));
			widgets.add(wantSilkTouch ? fortune : fortune.accent(COLOR));
			widgets.add(wantSilkTouch ? silkTouch.accent(COLOR) : silkTouch);
			line += 22;
		}
		panel.textY = line + 4;
		if (running) {
			widgets.add(new FlatButton(x + 6, y + height - 24, inside, 18, "Stop", () -> stop(mc, "Combining stopped.")));
		} else if (asking) {
			int buttonY = y + height - 68;
			widgets.add(new FlatButton(x + 6, buttonY, inside, 18, "Yes: " + total + " levels", () -> answer(mc, true)).accent(COLOR).enabled(enough));
			String no = lowTotal == Integer.MAX_VALUE ? "No: nothing to add" : "No: " + lowTotal + " levels";
			widgets.add(new FlatButton(x + 6, buttonY + 22, inside, 18, no, () -> answer(mc, false)).enabled(enoughLow));
			widgets.add(new FlatButton(x + 6, buttonY + 44, inside, 18, "Cancel", () -> {
				asking = false;
				dirty = true;
			}));
		} else if (!gear.isEmpty()) {
			boolean busy = Brewer.isRunning() || TradeFinder.isRunning();
			widgets.add(new FlatButton(x + 6, y + height - 24, inside, 18, "Combine", () -> press(mc)).accent(COLOR).enabled(plan != null && (enough || enoughLow) && !busy));
		}
		buttons.addAll(widgets);
	}

	private static void chooseSilkTouch(boolean want) {
		wantSilkTouch = want;
		dirty = true;
	}

	private static String names(List<Offer> list) {
		return String.join(", ", list.stream().map(Offer::label).toList());
	}

	private static void line(Minecraft mc, List<FormattedCharSequence> text, List<Integer> colors, int width, String words, int color) {
		for (FormattedCharSequence part : mc.font.split(Component.literal(words), width)) {
			text.add(part);
			colors.add(color);
		}
	}

	/** The panel's background and text. */
	private static class Panel extends AbstractWidget {
		private final List<FormattedCharSequence> text;
		private final List<Integer> colors;
		private int textY;
		private int outlineX = -1;
		private int outlineY;

		Panel(int x, int y, int width, int height, List<FormattedCharSequence> text, List<Integer> colors) {
			super(x, y, width, height, Component.literal("Auto anvil"));
			this.text = text;
			this.colors = colors;
			active = false;
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
			Font font = Minecraft.getInstance().font;
			graphics.fill(getX(), getY(), getX() + width, getY() + height, 0xF81B1C21);
			graphics.fill(getX(), getY(), getX() + width, getY() + 2, COLOR);
			graphics.text(font, "Auto anvil", getX() + 6, getY() + 7, 0xFFFFFFFF);
			if (outlineX >= 0) graphics.fill(outlineX - 1, outlineY - 1, outlineX + 21, outlineY + 21, COLOR);
			for (int i = 0; i < text.size(); i++) graphics.text(font, text.get(i), getX() + 6, textY + i * 10, colors.get(i));
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}
}
